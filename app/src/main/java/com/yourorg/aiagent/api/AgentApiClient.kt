package com.yourorg.aiagent.api

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.*
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit

/**
 * Talks to ANY OpenAI-compatible /v1/chat/completions endpoint
 * (NVIDIA NIM, Ollama, LM Studio, vLLM, OpenAI itself...).
 *
 * IMPORTANT: this client never executes anything. It only ever emits
 * StreamEvent.ProposedTool — execution is a separate, user-gated step
 * handled in ToolExecutor + the confirmation dialog in the UI layer.
 */
class AgentApiClient(
    private var baseUrl: String,
    private var apiKey: String
) {
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // streaming: no read timeout
        .build()

    fun updateConfig(url: String, key: String) { baseUrl = url; apiKey = key }

    fun streamChat(
        model: String,
        messages: List<ChatMessage>,
        tools: List<ToolDef>,
        temperature: Double = 0.6
    ): Flow<StreamEvent> = callbackFlow {

        val payload = JsonObject().apply {
            addProperty("model", model)
            addProperty("stream", true)
            addProperty("temperature", temperature)
            add("messages", gson.toJsonTree(messages.map {
                JsonObject().apply {
                    addProperty("role", it.role)
                    addProperty("content", it.content)
                    it.name?.let { n -> addProperty("name", n) }
                    it.toolCallId?.let { id -> addProperty("tool_call_id", id) }
                }
            }))
            if (tools.isNotEmpty()) {
                add("tools", gson.toJsonTree(tools.map { t ->
                    JsonObject().apply {
                        addProperty("type", "function")
                        add("function", JsonObject().apply {
                            addProperty("name", t.name)
                            addProperty("description", t.description)
                            add("parameters", gson.toJsonTree(t.parameters))
                        })
                    }
                }))
                addProperty("tool_choice", "auto")
            }
        }

        val request = Request.Builder()
            .url("$baseUrl/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(RequestBody.create("application/json".toMediaType(), payload.toString()))
            .build()

        // Accumulates partial tool-call fragments across SSE chunks, keyed by index.
        val toolCallBuffers = HashMap<Int, ToolCallBuffer>()
        var insideThink = false
        val thinkTagBuffer = StringBuilder() // handles <think> split across chunks

        val listener = object : EventSourceListener() {
            override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                if (data == "[DONE]") {
                    flushToolCalls(toolCallBuffers, this@callbackFlow)
                    trySend(StreamEvent.Done)
                    return
                }
                try {
                    val root = JsonParser.parseString(data).asJsonObject
                    val choice = root.getAsJsonArray("choices")?.get(0)?.asJsonObject ?: return
                    val delta = choice.getAsJsonObject("delta") ?: return

                    delta.get("content")?.takeIf { !it.isJsonNull }?.asString?.let { raw ->
                        thinkTagBuffer.append(raw)
                        insideThink = emitThinkAware(thinkTagBuffer, insideThink, this@callbackFlow)
                    }

                    delta.getAsJsonArray("tool_calls")?.forEach { tcElem ->
                        val tc = tcElem.asJsonObject
                        val idx = tc.get("index")?.asInt ?: 0
                        val buf = toolCallBuffers.getOrPut(idx) { ToolCallBuffer() }
                        tc.get("id")?.takeIf { !it.isJsonNull }?.asString?.let { buf.id = it }
                        tc.getAsJsonObject("function")?.let { fn ->
                            fn.get("name")?.takeIf { !it.isJsonNull }?.asString?.let { buf.name = it }
                            fn.get("arguments")?.takeIf { !it.isJsonNull }?.asString?.let { buf.args.append(it) }
                        }
                    }
                } catch (e: Exception) {
                    trySend(StreamEvent.Error("parse_error: ${e.message}"))
                }
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                trySend(StreamEvent.Error(t?.message ?: "stream_failed (${response?.code})"))
                close()
            }
        }

        val es = EventSources.createFactory(client).newEventSource(request, listener)
        awaitClose { es.cancel() }
    }

    private class ToolCallBuffer {
        var id: String = ""
        var name: String = ""
        val args = StringBuilder()
    }

    private fun flushToolCalls(
        buffers: HashMap<Int, ToolCallBuffer>,
        scope: kotlinx.coroutines.channels.ProducerScope<StreamEvent>
    ) {
        buffers.values.filter { it.name.isNotBlank() }.forEach { b ->
            scope.trySend(
                StreamEvent.ProposedTool(
                    ToolCall(id = b.id.ifBlank { "call_${System.nanoTime()}" }, name = b.name, argumentsJson = b.args.toString())
                )
            )
        }
    }

    /** Splits raw token text around <think>...</think> and emits the right event type. */
    private fun emitThinkAware(
        buf: StringBuilder,
        wasInsideThink: Boolean,
        scope: kotlinx.coroutines.channels.ProducerScope<StreamEvent>
    ): Boolean {
        var insideThink = wasInsideThink
        var text = buf.toString()
        buf.clear()
        while (true) {
            if (!insideThink) {
                val openIdx = text.indexOf("<think>")
                if (openIdx == -1) { if (text.isNotEmpty()) scope.trySend(StreamEvent.Delta(text)); return false }
                if (openIdx > 0) scope.trySend(StreamEvent.Delta(text.substring(0, openIdx)))
                text = text.substring(openIdx + 7)
                insideThink = true
            } else {
                val closeIdx = text.indexOf("</think>")
                if (closeIdx == -1) { if (text.isNotEmpty()) scope.trySend(StreamEvent.ThinkDelta(text)); return true }
                if (closeIdx > 0) scope.trySend(StreamEvent.ThinkDelta(text.substring(0, closeIdx)))
                text = text.substring(closeIdx + 8)
                insideThink = false
            }
        }
    }
}
