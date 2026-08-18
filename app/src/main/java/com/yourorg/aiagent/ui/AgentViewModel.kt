package com.yourorg.aiagent.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yourorg.aiagent.AgentApp
import com.yourorg.aiagent.api.*
import com.yourorg.aiagent.data.MessageEntity
import com.yourorg.aiagent.data.ToolLogEntity
import com.yourorg.aiagent.tools.ToolRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class UiMessage(
    val role: String,
    var content: String = "",
    var thinking: String = "",
    var isStreaming: Boolean = false
)

/** A tool call awaiting an explicit user decision. Nothing runs until resolved. */
data class PendingConfirmation(
    val call: ToolCall,
    val onDecision: (approved: Boolean) -> Unit
)

class AgentViewModel(private val app: AgentApp) : ViewModel() {

    private val _messages = MutableStateFlow<List<UiMessage>>(emptyList())
    val messages: StateFlow<List<UiMessage>> = _messages.asStateFlow()

    private val _pending = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pending.asStateFlow()

    private val history = mutableListOf<ChatMessage>()

    init {
        history += ChatMessage("system", SystemPrompt.compose(userCustomInstructions = null))
    }

    fun sendUserMessage(text: String, model: String = "meta/llama-3.1-70b-instruct") {
        if (text.isBlank()) return
        _messages.value = _messages.value + UiMessage("user", text)
        history += ChatMessage("user", text)
        viewModelScope.launch { app.db.messageDao().insert(MessageEntity("user", text)) }
        streamAssistantTurn(model)
    }

    private fun streamAssistantTurn(model: String) {
        val assistantMsg = UiMessage("assistant", isStreaming = true)
        _messages.value = _messages.value + assistantMsg

        viewModelScope.launch {
            app.apiClient.streamChat(model, history, ToolRegistry.ALL).collect { event ->
                when (event) {
                    is StreamEvent.Delta -> updateLast { it.content += event.text }
                    is StreamEvent.ThinkDelta -> updateLast { it.thinking += event.text }
                    is StreamEvent.ProposedTool -> awaitUserConfirmation(event.call, model)
                    is StreamEvent.Error -> updateLast { it.content += "\n\n[stream error: ${event.message}]" }
                    StreamEvent.Done -> {
                        updateLast { it.isStreaming = false }
                        val finalMsg = _messages.value.last()
                        if (finalMsg.content.isNotBlank()) {
                            history += ChatMessage("assistant", finalMsg.content)
                            app.db.messageDao().insert(MessageEntity("assistant", finalMsg.content))
                        }
                    }
                }
            }
        }
    }

    /** Surfaces the proposed call to the UI and suspends further action until the user taps a button. */
    private fun awaitUserConfirmation(call: ToolCall, model: String) {
        _pending.value = PendingConfirmation(call) { approved ->
            _pending.value = null
            viewModelScope.launch {
                val result = if (approved) {
                    app.toolExecutor.execute(call.name, call.argumentsJson)
                } else {
                    "denied_by_user"
                }
                app.db.toolLogDao().insert(
                    ToolLogEntity(toolName = call.name, argsJson = call.argumentsJson, approved = approved, result = result)
                )
                history += ChatMessage("assistant", "[proposed tool_call: ${call.name}(${call.argumentsJson})]")
                history += ChatMessage("tool", result, toolCallId = call.id, name = call.name)
                // Let the model see the outcome and produce a follow-up reply.
                streamAssistantTurn(model)
            }
        }
    }

    private fun updateLast(mutate: (UiMessage) -> Unit) {
        val list = _messages.value.toMutableList()
        if (list.isEmpty()) return
        val last = list.last().copy()
        mutate(last)
        list[list.lastIndex] = last
        _messages.value = list
    }
}
