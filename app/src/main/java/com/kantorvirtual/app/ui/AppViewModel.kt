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
    ).build()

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

    /** Refresh: baca ulang data lokal + catat waktu sinkron terakhir. */
    fun refresh() {
        viewModelScope.launch {
            _busy.value = true
            delay(400) // jeda singkat supaya tombol refresh terasa bekerja
            _lastSync.value = "Terakhir disinkron: " +
                java.text.SimpleDateFormat("HH:mm, dd MMM yyyy", java.util.Locale("id"))
                    .format(java.util.Date())
            _busy.value = false
        }
    }

    /** Tambah akun agent baru. */
    fun addAgent(name: String, role: String) {
        viewModelScope.launch {
            db.agentDao().insert(AgentEntity(name = name.trim(), role = role.trim()))
        }
    }

    /** Edit nama / peran agent. */
    fun editAgent(agent: AgentEntity, name: String, role: String) {
        viewModelScope.launch {
            db.agentDao().update(agent.copy(name = name.trim(), role = role.trim()))
        }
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
            val replies = AgentEngine.respondTo(command, agents.value)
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
