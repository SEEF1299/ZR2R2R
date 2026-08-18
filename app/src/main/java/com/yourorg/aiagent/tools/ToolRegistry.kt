package com.yourorg.aiagent.tools

import com.yourorg.aiagent.api.ToolDef

/**
 * The full set of tools the model is allowed to *propose*. Every one of these,
 * without exception, goes through ToolExecutor's confirmation dialog before
 * anything runs. There is no "trusted" tool that skips the dialog.
 */
object ToolRegistry {

    val ALL: List<ToolDef> = listOf(
        ToolDef(
            name = "get_battery_status",
            description = "Read current battery percentage and charging state. Read-only, no side effects.",
            parameters = mapOf("type" to "object", "properties" to emptyMap<String, Any>())
        ),
        ToolDef(
            name = "set_alarm",
            description = "Ask the system Clock app to schedule an alarm. Opens the system alarm UI for the user to finish, does not silently create it.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "hour" to mapOf("type" to "integer", "description" to "0-23"),
                    "minute" to mapOf("type" to "integer", "description" to "0-59"),
                    "label" to mapOf("type" to "string")
                ),
                "required" to listOf("hour", "minute")
            )
        ),
        ToolDef(
            name = "search_local_notes",
            description = "Search notes the user has explicitly saved inside this app. Cannot access files outside this app's own storage.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf("query" to mapOf("type" to "string")),
                "required" to listOf("query")
            )
        ),
        ToolDef(
            name = "run_shell_command",
            description = "Propose a shell command to run via Shizuku (user-approved privileged execution). " +
                "HIGH RISK — the user sees the literal command text before it can run.",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf(
                    "command" to mapOf("type" to "string"),
                    "reason" to mapOf("type" to "string", "description" to "Why this command is needed, shown to the user")
                ),
                "required" to listOf("command", "reason")
            )
        ),
        ToolDef(
            name = "open_app",
            description = "Open another app by package name via a normal launch Intent (equivalent to the user tapping its icon).",
            parameters = mapOf(
                "type" to "object",
                "properties" to mapOf("package_name" to mapOf("type" to "string")),
                "required" to listOf("package_name")
            )
        )
    )
}
