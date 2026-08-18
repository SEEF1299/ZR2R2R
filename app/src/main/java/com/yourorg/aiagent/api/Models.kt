package com.yourorg.aiagent.api

/** One turn in the conversation sent to the OpenAI-compatible endpoint. */
data class ChatMessage(
    val role: String,          // "system" | "user" | "assistant" | "tool"
    val content: String,
    val toolCallId: String? = null,
    val name: String? = null
)

/** Declares one callable tool. `parameters` is a JSON-schema object as a Map. */
data class ToolDef(
    val name: String,
    val description: String,
    val parameters: Map<String, Any?>
)

/** A tool call the model *wants* to make. Nothing executes until the user approves it. */
data class ToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String
)

sealed class StreamEvent {
    data class Delta(val text: String) : StreamEvent()          // normal answer tokens
    data class ThinkDelta(val text: String) : StreamEvent()     // tokens inside <think>...</think>
    data class ProposedTool(val call: ToolCall) : StreamEvent() // needs user confirmation
    data object Done : StreamEvent()
    data class Error(val message: String) : StreamEvent()
}

/** Result of a user decision on a proposed tool call. */
data class ToolExecutionResult(
    val callId: String,
    val approved: Boolean,
    val output: String
)
