package com.yourorg.aiagent

import android.app.Application
import com.yourorg.aiagent.api.AgentApiClient
import com.yourorg.aiagent.data.AgentDatabase
import com.yourorg.aiagent.tools.ToolExecutor

class AgentApp : Application() {
    lateinit var db: AgentDatabase; private set
    lateinit var apiClient: AgentApiClient; private set
    lateinit var toolExecutor: ToolExecutor; private set

    override fun onCreate() {
        super.onCreate()
        db = AgentDatabase.get(this)
        val prefs = getSharedPreferences("agent_config", MODE_PRIVATE)
        apiClient = AgentApiClient(
            baseUrl = prefs.getString("base_url", "https://integrate.api.nvidia.com/v1") ?: "",
            apiKey = prefs.getString("api_key", "") ?: ""
        )
        toolExecutor = ToolExecutor(this, db.noteDao())
    }
}
