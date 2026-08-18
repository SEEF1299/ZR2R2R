package com.yourorg.aiagent.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val BgDark = Color(0xFF0B0E11)
private val NeonGreen = Color(0xFF76B900)   // NVIDIA green
private val NeonPurple = Color(0xFF9B5CFF)  // synthwave purple
private val CardDark = Color(0xFF15191E)

@Composable
fun AgentScreen(vm: AgentViewModel) {
    val messages by vm.messages.collectAsState()
    val pending by vm.pendingConfirmation.collectAsState()
    var input by remember { mutableStateOf("") }

    Scaffold(
        containerColor = BgDark,
        bottomBar = {
            InputBar(input, onChange = { input = it }, onSend = {
                if (input.isNotBlank()) { vm.sendUserMessage(input); input = "" }
            })
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            items(messages) { msg -> MessageBubble(msg) }
        }
    }

    // Mandatory confirmation gate — this is the ONLY path to tool execution.
    pending?.let { p ->
        ConfirmationDialog(
            toolName = p.call.name,
            argsJson = p.call.argumentsJson,
            onApprove = { p.onDecision(true) },
            onDeny = { p.onDecision(false) }
        )
    }
}

@Composable
private fun MessageBubble(msg: UiMessage) {
    val isUser = msg.role == "user"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        if (!isUser && msg.thinking.isNotBlank()) ThinkBlock(msg.thinking, msg.isStreaming)

        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    if (isUser) NeonPurple.copy(alpha = 0.25f) else CardDark,
                    RoundedCornerShape(16.dp)
                )
                .padding(12.dp)
        ) {
            Text(
                msg.content.ifBlank { if (msg.isStreaming) "…" else "" },
                color = Color(0xFFE6E6E6)
            )
        }
    }
}

@Composable
private fun ThinkBlock(thinking: String, streaming: Boolean) {
    var expanded by remember { mutableStateOf(streaming) }
    Surface(
        color = Color(0xFF10141A),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.4f)),
        modifier = Modifier.widthIn(max = 300.dp).padding(bottom = 4.dp)
    ) {
        Column(Modifier.padding(10.dp).clickable { expanded = !expanded }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Psychology, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (expanded) "Reasoning" else "Reasoning (tap to expand)",
                    color = NeonGreen, style = MaterialTheme.typography.labelMedium
                )
            }
            AnimatedVisibility(visible = expanded) {
                Text(
                    thinking, color = Color(0xFFAAB2BD),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

/**
 * This dialog is the single choke point for ALL tool execution in the app.
 * It shows the exact tool name and raw argument JSON — nothing is summarized
 * or hidden — so the user always knows precisely what they're approving.
 */
@Composable
private fun ConfirmationDialog(
    toolName: String,
    argsJson: String,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDeny,
        containerColor = CardDark,
        title = { Text("Confirm action", color = Color.White) },
        text = {
            Column {
                Text("The AI wants to run:", color = Color(0xFFAAB2BD))
                Spacer(Modifier.height(6.dp))
                Text(toolName, color = NeonGreen, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Surface(color = Color(0xFF0B0E11), shape = RoundedCornerShape(8.dp)) {
                    Text(argsJson, color = Color(0xFFE6E6E6), modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(8.dp))
                Text("Nothing runs until you tap Approve.", color = NeonPurple, style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = { TextButton(onClick = onApprove) { Text("Approve", color = NeonGreen) } },
        dismissButton = { TextButton(onClick = onDeny) { Text("Deny", color = Color(0xFFFF5C5C)) } }
    )
}

@Composable
private fun InputBar(value: String, onChange: (String) -> Unit, onSend: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(CardDark).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value, onValueChange = onChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Message the agent…") },
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonGreen)
        )
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onSend) { Icon(Icons.Filled.Send, contentDescription = "Send", tint = NeonGreen) }
    }
}
