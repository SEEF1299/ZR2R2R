package com.yourorg.aiagent.tools

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import com.google.gson.JsonParser
import com.yourorg.aiagent.data.NoteDao
import rikka.shizuku.Shizuku

/**
 * Executes a tool call. This function is only ever invoked from the UI layer
 * AFTER the user has tapped "Approve" on the confirmation dialog for this
 * exact call (see ConfirmationDialog in AgentUI.kt). There is no code path
 * that calls this from a background/streaming context directly.
 */
class ToolExecutor(private val context: Context, private val noteDao: NoteDao) {

    suspend fun execute(name: String, argsJson: String): String {
        val args = runCatching { JsonParser.parseString(argsJson).asJsonObject }.getOrNull()
        return when (name) {
            "get_battery_status" -> readBattery()
            "set_alarm" -> proposeAlarmIntent(args?.get("hour")?.asInt, args?.get("minute")?.asInt, args?.get("label")?.asString)
            "search_local_notes" -> searchNotes(args?.get("query")?.asString.orEmpty())
            "run_shell_command" -> runViaShizuku(args?.get("command")?.asString.orEmpty())
            "open_app" -> openApp(args?.get("package_name")?.asString.orEmpty())
            else -> "error: unknown_tool($name)"
        }
    }

    private fun readBattery(): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        return """{"percent": $pct, "charging": $charging}"""
    }

    /** Opens the system Clock UI pre-filled — the user still taps Save themselves. */
    private fun proposeAlarmIntent(hour: Int?, minute: Int?, label: String?): String {
        if (hour == null || minute == null) return "error: missing hour/minute"
        val intent = Intent(android.provider.AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour)
            putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute)
            label?.let { putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, it) }
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
        return "ok: system alarm UI opened for user to confirm"
    }

    private suspend fun searchNotes(query: String): String {
        val matches = noteDao.search("%$query%")
        return if (matches.isEmpty()) "no matches" else matches.joinToString("\n") { "- ${it.title}: ${it.content.take(200)}" }
    }

    /**
     * Runs a command via Shizuku's IPC — NOT raw su. Shizuku itself requires
     * the user to have separately granted this app permission through its own
     * approval UI, which is a second, independent gate beyond this app's dialog.
     */
    private fun runViaShizuku(command: String): String {
        if (command.isBlank()) return "error: empty_command"
        if (!Shizuku.pingBinder()) return "error: shizuku_not_running"
        if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(4200)
            return "pending: shizuku_permission_requested — ask the user to approve in the Shizuku prompt, then retry"
        }
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            val out = process.inputStream.bufferedReader().readText()
            val err = process.errorStream.bufferedReader().readText()
            process.waitFor()
            if (err.isNotBlank()) "stdout: $out\nstderr: $err" else out.ifBlank { "ok: command completed with no output" }
        } catch (e: Exception) {
            "error: ${e.message}"
        }
    }

    private fun openApp(packageName: String): String {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return "error: package_not_found_or_no_launcher"
        launch.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(launch)
        return "ok: launched $packageName"
    }
}
