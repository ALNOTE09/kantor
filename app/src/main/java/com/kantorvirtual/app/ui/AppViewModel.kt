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

/** Satu hal yang menunggu keputusan Bos (Antrean Keputusan, Majelis).
 * status: "MENUNGGU", "DISETUJUI", atau "DITOLAK". Disimpan di memori
 * selama aplikasi jalan; keputusan yang sudah diputuskan tercatat juga
 * sebagai pesan Sistem di chat (tersimpan di Room). */
data class DecisionItem(val id: Long, val title: String, val status: String)

/** Satu putaran kerja (batch). status: "JALAN" atau "SELESAI".
 * Laporan batch yang selesai juga masuk ke chat sebagai pesan. */
data class BatchInfo(val number: Int, val title: String, val status: String, val report: String)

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

    // v3 — Grup Chat Paralel: mode kerja grup.
    private val _workMode = MutableStateFlow("Paralel")
    val workMode: StateFlow<String> = _workMode.asStateFlow()

    fun setWorkMode(mode: String) {
        if (mode in listOf("Paralel", "Tinjauan", "Estafet A2A")) _workMode.value = mode
    }

    // v3 — Dashboard Majelis: mode Malam (tema gelap).
    private val _nightMode = MutableStateFlow(false)
    val nightMode: StateFlow<Boolean> = _nightMode.asStateFlow()

    fun toggleNightMode() {
        _nightMode.value = !_nightMode.value
    }

    // v3 — Majelis: antrean keputusan yang menunggu Bos.
    private val _decisions = MutableStateFlow<List<DecisionItem>>(emptyList())
    val decisions: StateFlow<List<DecisionItem>> = _decisions.asStateFlow()

    fun addDecision(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        _decisions.value = _decisions.value +
            DecisionItem(System.currentTimeMillis(), clean, "MENUNGGU")
        viewModelScope.launch {
            db.messageDao().insert(
                MessageEntity(
                    agentId = null, senderName = "Sistem",
                    text = "Menunggu keputusan Bos: \"$clean\"."
                )
            )
        }
    }

    fun resolveDecision(id: Long, approved: Boolean) {
        val item = _decisions.value.firstOrNull { it.id == id } ?: return
        val status = if (approved) "DISETUJUI" else "DITOLAK"
        _decisions.value = _decisions.value.map {
            if (it.id == id) it.copy(status = status) else it
        }
        viewModelScope.launch {
            db.messageDao().insert(
                MessageEntity(
                    agentId = null, senderName = "Sistem",
                    text = "Keputusan Bos: \"${item.title}\" — $status."
                )
            )
        }
    }

    // v3 — Grup Chat Paralel: daftar batch (maks 3 agent per batch).
    private val _batches = MutableStateFlow<List<BatchInfo>>(emptyList())
    val batches: StateFlow<List<BatchInfo>> = _batches.asStateFlow()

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
     *
     * Agent MUSANG yang gateway + key-nya sama cukup dites SEKALI:
     * tes koneksi itu panggilan chat sungguhan lewat akun Muse di pool
     * gateway, jadi mengetes tiap agent satu-satu cuma membakar kuota
     * dan waktu (7–15 detik per tes) untuk hasil yang pasti sama.
     * Hasil tes pertama disalin ke agent MUSANG lain di gateway itu.
     */
    fun refresh() {
        viewModelScope.launch {
            _busy.value = true
            delay(400) // jeda singkat supaya tombol refresh terasa bekerja
            _lastSync.value = "Terakhir disinkron: " +
                java.text.SimpleDateFormat("HH:mm, dd MMM yyyy", java.util.Locale("id"))
                    .format(java.util.Date())
            val musangResults = mutableMapOf<String, Pair<Boolean, String>>()
            agents.value.filter { it.status == "ONLINE" && it.hasAiConnection() }
                .forEach { agent ->
                    if (agent.connectionType == "MUSANG") {
                        val key = LlmClient.gatewayBaseUrl(agent) + "|" + agent.apiKey.trim()
                        val cached = musangResults[key]
                        if (cached != null) {
                            applyConnectionResult(agent, cached.first, cached.second)
                            return@forEach
                        }
                        musangResults[key] = checkConnection(agent, announce = false)
                    } else {
                        checkConnection(agent, announce = false)
                    }
                }
            _busy.value = false
        }
    }

    /** Tambah akun agent baru, lengkap dengan cara koneksi AI-nya (v2/v3).
     * v3: gatewayUrl = base URL gateway MusangAPI (tipe MUSANG),
     * kosong = default http://127.0.0.1:18610. */
    fun addAgent(
        name: String,
        role: String,
        connectionType: String = "LOKAL",
        provider: String = "GEMINI",
        email: String = "",
        apiKey: String = "",
        model: String = "",
        gatewayUrl: String = ""
    ) {
        viewModelScope.launch {
            db.agentDao().insert(
                AgentEntity(
                    name = name.trim(), role = role.trim(),
                    connectionType = connectionType, provider = provider,
                    email = email.trim(), apiKey = apiKey.trim(), model = model.trim(),
                    gatewayUrl = gatewayUrl.trim()
                )
            )
        }
    }

    /** Edit agent, termasuk cara koneksi AI-nya (v2/v3). */
    fun editAgent(
        agent: AgentEntity,
        name: String,
        role: String,
        connectionType: String = agent.connectionType,
        provider: String = agent.provider,
        email: String = agent.email,
        apiKey: String = agent.apiKey,
        model: String = agent.model,
        gatewayUrl: String = agent.gatewayUrl
    ) {
        viewModelScope.launch {
            // Ganti cara koneksi = status lama tidak berlaku lagi.
            db.agentDao().update(
                agent.copy(
                    name = name.trim(), role = role.trim(),
                    connectionType = connectionType, provider = provider,
                    email = email.trim(), apiKey = apiKey.trim(), model = model.trim(),
                    gatewayUrl = gatewayUrl.trim(),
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

    /** Simpan hasil tes koneksi ke satu agent (tanpa mengetes ulang). */
    private suspend fun applyConnectionResult(agent: AgentEntity, ok: Boolean, error: String) {
        val fresh = db.agentDao().getAgent(agent.id) ?: agent
        db.agentDao().update(
            if (ok) {
                fresh.copy(connectionStatus = "TERHUBUNG", lastError = "")
            } else {
                fresh.copy(connectionStatus = "GAGAL", lastError = error.take(200))
            }
        )
    }

    /** Tes koneksi satu agent; kembalikan (TERHUBUNG?, pesan error). */
    private suspend fun checkConnection(
        agent: AgentEntity,
        announce: Boolean
    ): Pair<Boolean, String> {
        val fresh = db.agentDao().getAgent(agent.id) ?: agent
        if (!fresh.hasAiConnection()) {
            val error = "API key belum diisi. Lengkapi di Edit Agent, Bos."
            applyConnectionResult(fresh, ok = false, error = error)
            if (announce) {
                db.messageDao().insert(
                    MessageEntity(
                        agentId = fresh.id, senderName = "Sistem",
                        text = "Tes koneksi ${fresh.name} gagal: API key belum diisi."
                    )
                )
            }
            return false to error
        }
        val result = LlmClient.testConnection(fresh)
        val ok = result.isSuccess
        val error = if (ok) "" else (result.exceptionOrNull()?.message ?: "Gagal")
        applyConnectionResult(fresh, ok, error)
        if (announce) {
            db.messageDao().insert(
                MessageEntity(
                    agentId = fresh.id, senderName = "Sistem",
                    text = if (ok) {
                        "Tes koneksi ${fresh.name} berhasil: TERHUBUNG (${fresh.provider})."
                    } else {
                        "Tes koneksi ${fresh.name} gagal: ${error.take(200)}"
                    }
                )
            )
        }
        return ok to error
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

    /** CEO grup: agent bernama "Muse" kalau ada dan online, kalau tidak
     * agent online pertama. Dipakai untuk menjawab "aman?" dan laporan batch. */
    private fun ceoAgent(): AgentEntity? =
        agents.value.firstOrNull { it.name.equals("Muse", ignoreCase = true) && it.status == "ONLINE" }
            ?: agents.value.firstOrNull { it.status == "ONLINE" }

    /** Ringkasan status dari DATA terakhir (ledger): agent online, tugas,
     * batch terakhir, dan agent yang koneksinya GAGAL. Kalau tidak ada
     * data, bilang begitu — jangan dikarang (prinsip section 11 konsep). */
    private fun amanSummary(): String {
        val online = agents.value.filter { it.status == "ONLINE" }
        val todo = tasks.value.count { it.status == "TODO" }
        val done = tasks.value.count { it.status == "DONE" }
        val gagal = online.filter { it.connectionStatus == "GAGAL" }
        val lastBatch = batches.value.lastOrNull()
        val sb = StringBuilder()
        sb.append("Aman, Bos. ${online.size} dari ${agents.value.size} agent online, ")
        sb.append("$todo tugas menunggu, $done tugas selesai.")
        if (lastBatch != null) {
            sb.append(" ${lastBatch.report}")
        } else {
            sb.append(" Belum ada batch yang jalan.")
        }
        if (gagal.isNotEmpty()) {
            sb.append(" Perhatian: ${gagal.joinToString(", ") { it.name }} koneksinya GAGAL")
            gagal.firstOrNull()?.lastError?.takeIf { it.isNotBlank() }?.let { sb.append(" ($it)") }
            sb.append(".")
        }
        return sb.toString()
    }

    /** Perintah Bos di kolom chat: simpan, jadikan penugasan, lalu agent membalas.
     * v3: "aman?" dijawab CEO dari data terakhir; perintah biasa memakai
     * mode kerja grup yang sedang aktif (Paralel/Tinjauan/Estafet A2A). */
    fun sendCommand(text: String) {
        val command = text.trim()
        if (command.isEmpty()) return
        viewModelScope.launch {
            db.messageDao().insert(
                MessageEntity(agentId = null, senderName = "Bos", text = command)
            )
            if (command.lowercase().startsWith("aman?")) {
                val ceo = ceoAgent()
                db.messageDao().insert(
                    MessageEntity(
                        agentId = ceo?.id,
                        senderName = ceo?.name ?: "Sistem",
                        text = amanSummary()
                    )
                )
                return@launch
            }
            // v2: balasan penugasan lewat AI kalau agent itu sudah terhubung,
            // kalau belum, tetap simulasi lokal seperti v1.
            // v3: balasan mengikuti mode kerja grup.
            val replies = AgentEngine.respondToAsync(command, agents.value, workMode.value)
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

    /** Mulai satu batch: max 3 agent online bekerja paralel (sama seperti
     * batch template MusangAPI), lalu laporannya masuk ke chat. */
    fun startBatch(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val online = agents.value.filter { it.status == "ONLINE" }.take(3)
            val number = (batches.value.maxOfOrNull { it.number } ?: 0) + 1
            if (online.isEmpty()) {
                db.messageDao().insert(
                    MessageEntity(
                        agentId = null, senderName = "Sistem",
                        text = "Batch $number \"$clean\" tidak bisa jalan: tidak ada agent online, Bos."
                    )
                )
                return@launch
            }
            _batches.value = _batches.value + BatchInfo(number, clean, "JALAN", "")
            db.messageDao().insert(
                MessageEntity(
                    agentId = null, senderName = "Bos",
                    text = "Batch $number \"$clean\" mulai jalan (${online.size} agent: ${online.joinToString(", ") { it.name }})."
                )
            )
            val replies = AgentEngine.respondToAsync(clean, online, workMode.value)
            replies.forEach { reply ->
                reply.taskTitle?.let { t ->
                    db.taskDao().insert(TaskEntity(agentId = reply.agent.id, title = t))
                }
                delay(500)
                db.messageDao().insert(
                    MessageEntity(
                        agentId = reply.agent.id,
                        senderName = reply.agent.name,
                        text = reply.text
                    )
                )
            }
            val report = "Laporan Batch $number — \"$clean\": ${replies.size} balasan dari " +
                "${online.joinToString(", ") { it.name }}."
            _batches.value = _batches.value.map {
                if (it.number == number) it.copy(status = "SELESAI", report = report) else it
            }
            val ceo = ceoAgent()
            db.messageDao().insert(
                MessageEntity(
                    agentId = ceo?.id,
                    senderName = ceo?.name ?: "Sistem",
                    text = report
                )
            )
        }
    }
}
