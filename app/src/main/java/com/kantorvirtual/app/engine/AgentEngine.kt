package com.kantorvirtual.app.engine

import com.kantorvirtual.app.data.AgentEntity

/**
 * Mesin interaksi antar agent.
 *
 * v1: lokal, tanpa server / tanpa API AI. v2: agent yang sudah dihubungkan
 * ke AI eksternal (connectionType "API" atau "EMAIL" + apiKey terisi)
 * menjawab lewat [LlmClient]; agent tanpa apiKey tetap memakai balasan
 * simulasi lokal seperti v1, supaya kantor tetap jalan walau belum ada
 * agent yang terhubung.
 * v3: mode kerja grup (Paralel / Tinjauan / Estafet A2A) + tipe koneksi
 * "MUSANG" (gateway MusangAPI — panggilan AI-nya sama lewat LlmClient,
 * pool/failover diurus gateway).
 *
 * Logika penugasan sama di v1 dan v2: perintah Bos dibaca di sini.
 * - Kalau menyebut nama agent ("@Rani ...") atau kata kunci peran
 *   ("desain", "riset", "admin"), perintah itu jadi penugasan untuk
 *   agent tersebut, dan agent itu membalas di chat.
 * - Agent lain yang sedang ONLINE ikut menimpali secara bergiliran,
 *   supaya chat terlihat seperti kantor yang sedang bekerja.
 * - Kalau tidak ada agent yang cocok, semua agent ONLINE membalas
 *   singkat dan tugasnya masuk ke agent pertama yang ONLINE.
 *
 * Mode kerja v3 (parameter `mode` di [respondToAsync]):
 * - Paralel: assignee + max 2 agent lain menimpali (perilaku v1/v2).
 * - Tinjauan: assignee bekerja, 1 agent lain meninjau/mengoreksi
 *   sebelum hasil ke Bos. Peninjau ikut tercatat di tugas yang sama
 *   (judul sama) supaya layar Ruangan bisa menampilkan "sidang".
 * - Estafet A2A: tugas dioper berantai lewat max 3 agent (assignee +
 *   2 berikutnya); tiap penerima ikut tercatat di tugas yang sama.
 *
 * Catatan: hanya agent penugasan (assignee) yang memanggil AI — satu
 * panggilan per perintah — supaya tidak boros kuota dan tidak lama.
 * Agent lain yang menimpali/meninjau/meneruskan memakai balasan lokal
 * singkat.
 */
object AgentEngine {

    data class AgentReply(
        val agent: AgentEntity,
        val text: String,
        /** Judul penugasan yang dibuat dari perintah ini, kalau ada. */
        val taskTitle: String?
    )

    /** v1 — balasan simulasi lokal saja, tanpa memanggil AI. */
    fun respondTo(command: String, agents: List<AgentEntity>): List<AgentReply> {
        val online = agents.filter { it.status == "ONLINE" }
        if (online.isEmpty()) return emptyList()
        val assignee = pickAssignee(command, online)
        val replies = mutableListOf<AgentReply>()
        replies += AgentReply(
            agent = assignee,
            text = localAssigneeText(assignee, command),
            taskTitle = command.trim().take(120)
        )
        replies += chatterReplies(assignee, online)
        return replies
    }

    /** v2 — balasan penugasan lewat AI kalau agent itu sudah terhubung.
     * v3 — mode kerja grup: "Paralel" (default), "Tinjauan", "Estafet A2A". */
    suspend fun respondToAsync(
        command: String,
        agents: List<AgentEntity>,
        mode: String = "Paralel"
    ): List<AgentReply> {
        val online = agents.filter { it.status == "ONLINE" }
        if (online.isEmpty()) return emptyList()
        val assignee = pickAssignee(command, online)
        val replies = mutableListOf<AgentReply>()
        val title = command.trim().take(120)
        val assigneeText = if (assignee.hasAiConnection()) {
            try {
                LlmClient.chat(assignee, command.trim())
            } catch (e: Exception) {
                "Koneksi AI gagal: ${e.message ?: "tidak diketahui"}. " +
                    "Cek API key / koneksi, Bos."
            }
        } else {
            localAssigneeText(assignee, command)
        }
        replies += AgentReply(agent = assignee, text = assigneeText, taskTitle = title)
        when (mode) {
            "Tinjauan" -> {
                // Satu agent lain meninjau hasil assignee; ikut tercatat
                // di tugas yang sama (judul sama) → tampil sebagai sidang.
                online.firstOrNull { it.id != assignee.id }?.let { reviewer ->
                    replies += AgentReply(
                        agent = reviewer,
                        text = reviewText(reviewer, assignee),
                        taskTitle = title
                    )
                }
            }
            "Estafet A2A" -> {
                // Tugas dioper berantai: assignee → agent berikut → berikut.
                // Max 3 agent dalam satu estafet (sama seperti batch
                // template MusangAPI: max 3 berjalan bersamaan).
                val chain = online.filter { it.id != assignee.id }.take(2)
                chain.forEachIndexed { i, next ->
                    val from = if (i == 0) assignee else chain[i - 1]
                    replies += AgentReply(
                        agent = next,
                        text = handoffText(next, from),
                        taskTitle = title
                    )
                }
            }
            else -> replies += chatterReplies(assignee, online)
        }
        return replies
    }

    /** Balasan peninjau (mode Tinjauan): setuju arahnya, koreksi kalau perlu. */
    private fun reviewText(reviewer: AgentEntity, assignee: AgentEntity): String =
        "Tinjauan dari ${reviewer.name}: hasil ${assignee.name} sudah saya cek, " +
            "arahnya setuju — kalau ada yang kurang, saya koreksi sebelum dikirim ke Bos."

    /** Balasan serah-terima (mode Estafet A2A). */
    private fun handoffText(next: AgentEntity, from: AgentEntity): String =
        "Estafet dari ${from.name}: tugasnya saya lanjutkan di bagian saya, Bos."

    /** Cari agent yang disebut namanya, atau yang perannya cocok. */
    private fun pickAssignee(command: String, online: List<AgentEntity>): AgentEntity {
        val lower = command.lowercase()
        return online.firstOrNull { lower.contains("@${it.name.lowercase()}") }
            ?: online.firstOrNull { lower.contains(it.name.lowercase()) }
            ?: online.firstOrNull { lower.contains(it.role.lowercase()) }
            ?: online.first()
    }

    /** Balasan lokal untuk agent penugasan, plus petunjuk mode Email/Musang. */
    private fun localAssigneeText(agent: AgentEntity, command: String): String {
        val base = "Siap, Bos. \"${command.trim()}\" sudah saya catat jadi tugas saya, " +
            "saya kerjakan sekarang."
        return when {
            agent.connectionType == "EMAIL" && agent.apiKey.isBlank() -> {
                val who = agent.email.ifBlank { "email agent ini" }
                "$base (Mode Email: lengkapi API key yang dibuat pakai email $who " +
                    "supaya agent ini jawab pakai AI.)"
            }
            agent.connectionType == "MUSANG" && agent.apiKey.isBlank() -> {
                "$base (Mode MusangAPI: isi API key gateway (m2a_...) di Edit Agent, " +
                    "dan pastikan akun Muse sudah login satu per satu ke gateway.)"
            }
            else -> base
        }
    }

    /** Agent ONLINE lain ikut menimpali, maksimal 2 orang, bergiliran. */
    private fun chatterReplies(
        assignee: AgentEntity,
        online: List<AgentEntity>
    ): List<AgentReply> =
        online.filter { it.id != assignee.id }.take(2).map { other ->
            AgentReply(
                agent = other,
                text = when (other.role.lowercase()) {
                    "riset" -> "Saya bantu cari datanya dulu ya, Bos, nanti saya kirim ke ${assignee.name}."
                    "desain" -> "Noted, Bos. Kalau butuh tampilan, saya siapkan drafnya."
                    "admin" -> "Saya yang urus berkas dan jadwalnya, Bos."
                    else -> "Siap bantu, Bos. Saya standby kalau ${assignee.name} butuh tangan tambahan."
                },
                taskTitle = null
            )
        }
}
