package com.kantorvirtual.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.kantorvirtual.app.data.AgentEntity
import com.kantorvirtual.app.data.AppDatabase
import com.kantorvirtual.app.data.MessageEntity
import com.kantorvirtual.app.data.TaskEntity
import com.kantorvirtual.app.engine.AgentEngine
import com.kantorvirtual.app.engine.LlmClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val db = Room.databaseBuilder(
        application, AppDatabase::class.java, "kantor-virtual.db"
    ).fallbackToDestructiveMigration() // v1 -> v2: skema Agent berubah, data lama boleh dihapus
        .build()

    val agents: StateFlow<List<AgentEntity>> =
        db.agentDao().observeAgents()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tasks: StateFlow<List<TaskEntity>> =
        db.taskDao().observeTasks()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val messages: StateFlow<List<MessageEntity>> =
        db.messageDao().observeMessages()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _lastSync = MutableStateFlow("Belum pernah disinkron")
    val lastSync: StateFlow<String> = _lastSync.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init {
        viewModelScope.launch {
            if (db.agentDao().count() == 0) {
                // Agent awal, supaya kantornya langsung terasa hidup.
                db.agentDao().insert(AgentEntity(name = "Rani", role = "Admin"))
                db.agentDao().insert(AgentEntity(name = "Budi", role = "Riset"))
                db.agentDao().insert(AgentEntity(name = "Sinta", role = "Desain"))
                db.messageDao().insert(
                    MessageEntity(
                        agentId = null, senderName = "Sistem",
                        text = "Selamat datang di Kantor Virtual, Bos. Ketik perintah di bawah, sebut @nama agent kalau mau menugaskan orang tertentu."
                    )
                )
            }
        }
    }

    /**
     * Refresh: baca ulang data lokal, catat waktu sinkron terakhir, lalu
     * tes koneksi tiap agent ONLINE yang punya apiKey — satu per satu,
     * supaya tidak membanjiri API. Statusnya tersimpan di agent.
     */
    fun refresh() {
        viewModelScope.launch {
            _busy.value = true
            delay(400) // jeda singkat supaya tombol refresh terasa bekerja
            _lastSync.value = "Terakhir disinkron: " +
                java.text.SimpleDateFormat("HH:mm, dd MMM yyyy", java.util.Locale("id"))
                    .format(java.util.Date())
            agents.value.filter { it.status == "ONLINE" && it.hasAiConnection() }
                .forEach { agent -> checkConnection(agent, announce = false) }
            _busy.value = false
        }
    }

    /** Tambah akun agent baru, lengkap dengan cara koneksi AI-nya (v2). */
    fun addAgent(
        name: String,
        role: String,
        connectionType: String = "LOKAL",
        provider: String = "GEMINI",
        email: String = "",
        apiKey: String = "",
        model: String = ""
    ) {
        viewModelScope.launch {
            db.agentDao().insert(
                AgentEntity(
                    name = name.trim(), role = role.trim(),
                    connectionType = connectionType, provider = provider,
                    email = email.trim(), apiKey = apiKey.trim(), model = model.trim()
                )
            )
        }
    }

    /** Edit agent, termasuk cara koneksi AI-nya (v2). */
    fun editAgent(
        agent: AgentEntity,
        name: String,
        role: String,
        connectionType: String = agent.connectionType,
        provider: String = agent.provider,
        email: String = agent.email,
        apiKey: String = agent.apiKey,
        model: String = agent.model
    ) {
        viewModelScope.launch {
            // Ganti cara koneksi = status lama tidak berlaku lagi.
            db.agentDao().update(
                agent.copy(
                    name = name.trim(), role = role.trim(),
                    connectionType = connectionType, provider = provider,
                    email = email.trim(), apiKey = apiKey.trim(), model = model.trim(),
                    connectionStatus = "BELUM_DICEK", lastError = ""
                )
            )
        }
    }

    /**
     * Tes koneksi AI satu agent (tombol Tes Koneksi / Refresh).
     * Hasilnya disimpan di agent dan diumumkan sebagai pesan Sistem.
     */
    fun testConnection(agent: AgentEntity) {
        viewModelScope.launch {
            _busy.value = true
            checkConnection(agent, announce = true)
            _busy.value = false
        }
    }

    /** Tes koneksi satu agent; kembalikan true kalau TERHUBUNG. */
    private suspend fun checkConnection(agent: AgentEntity, announce: Boolean): Boolean {
        val fresh = db.agentDao().getAgent(agent.id) ?: agent
        if (!fresh.hasAiConnection()) {
            val updated = fresh.copy(
                connectionStatus = "GAGAL",
                lastError = "API key belum diisi. Lengkapi di Edit Agent, Bos."
            )
            db.agentDao().update(updated)
            if (announce) {
                db.messageDao().insert(
                    MessageEntity(
                        agentId = fresh.id, senderName = "Sistem",
                        text = "Tes koneksi ${fresh.name} gagal: API key belum diisi."
                    )
                )
            }
            return false
        }
        val result = LlmClient.testConnection(fresh)
        val ok = result.isSuccess
        val updated = if (ok) {
            fresh.copy(connectionStatus = "TERHUBUNG", lastError = "")
        } else {
            fresh.copy(
                connectionStatus = "GAGAL",
                lastError = (result.exceptionOrNull()?.message ?: "Gagal").take(200)
            )
        }
        db.agentDao().update(updated)
        if (announce) {
            db.messageDao().insert(
                MessageEntity(
                    agentId = fresh.id, senderName = "Sistem",
                    text = if (ok) {
                        "Tes koneksi ${fresh.name} berhasil: TERHUBUNG (${fresh.provider})."
                    } else {
                        "Tes koneksi ${fresh.name} gagal: ${updated.lastError}"
                    }
                )
            )
        }
        return ok
    }

    /** Hapus agent beserta tugasnya (pesan chat tetap tersimpan). */
    fun deleteAgent(agent: AgentEntity) {
        viewModelScope.launch { db.agentDao().deleteById(agent.id) }
    }

    /** Keluar: agent jadi OFFLINE, tidak ikut membalas chat sampai diaktifkan lagi. */
    fun logoutAgent(agent: AgentEntity) {
        viewModelScope.launch {
            db.agentDao().update(agent.copy(status = "OFFLINE"))
            db.messageDao().insert(
                MessageEntity(
                    agentId = agent.id, senderName = "Sistem",
                    text = "${agent.name} sudah keluar (offline)."
                )
            )
        }
    }

    /** Aktifkan lagi agent yang sudah keluar. */
    fun loginAgent(agent: AgentEntity) {
        viewModelScope.launch {
            db.agentDao().update(agent.copy(status = "ONLINE"))
        }
    }

    fun setTaskDone(task: TaskEntity, done: Boolean) {
        viewModelScope.launch {
            db.taskDao().setStatus(task.id, if (done) "DONE" else "TODO")
        }
    }

    /** Perintah Bos di kolom chat: simpan, jadikan penugasan, lalu agent membalas. */
    fun sendCommand(text: String) {
        val command = text.trim()
        if (command.isEmpty()) return
        viewModelScope.launch {
            db.messageDao().insert(
                MessageEntity(agentId = null, senderName = "Bos", text = command)
            )
            // v2: balasan penugasan lewat AI kalau agent itu sudah terhubung,
            // kalau belum, tetap simulasi lokal seperti v1.
            val replies = AgentEngine.respondToAsync(command, agents.value)
            replies.forEach { reply ->
                reply.taskTitle?.let { title ->
                    db.taskDao().insert(TaskEntity(agentId = reply.agent.id, title = title))
                }
                delay(500) // jeda supaya balasan agent muncul bergiliran, seperti chat asli
                db.messageDao().insert(
                    MessageEntity(
                        agentId = reply.agent.id,
                        senderName = reply.agent.name,
                        text = reply.text
                    )
                )
            }
        }
    }
}
