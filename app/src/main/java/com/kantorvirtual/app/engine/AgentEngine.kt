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
 * Catatan: hanya agent penugasan (assignee) yang memanggil AI — satu
 * panggilan per perintah — supaya tidak boros kuota dan tidak lama.
 * Agent lain yang menimpali memakai balasan lokal singkat.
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

    /** v2 — balasan penugasan lewat AI kalau agent itu sudah terhubung. */
    suspend fun respondToAsync(command: String, agents: List<AgentEntity>): List<AgentReply> {
        val online = agents.filter { it.status == "ONLINE" }
        if (online.isEmpty()) return emptyList()
        val assignee = pickAssignee(command, online)
        val replies = mutableListOf<AgentReply>()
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
        replies += AgentReply(
            agent = assignee,
            text = assigneeText,
            taskTitle = command.trim().take(120)
        )
        replies += chatterReplies(assignee, online)
        return replies
    }

    /** Cari agent yang disebut namanya, atau yang perannya cocok. */
    private fun pickAssignee(command: String, online: List<AgentEntity>): AgentEntity {
        val lower = command.lowercase()
        return online.firstOrNull { lower.contains("@${it.name.lowercase()}") }
            ?: online.firstOrNull { lower.contains(it.name.lowercase()) }
            ?: online.firstOrNull { lower.contains(it.role.lowercase()) }
            ?: online.first()
    }

    /** Balasan lokal untuk agent penugasan, plus petunjuk mode Email. */
    private fun localAssigneeText(agent: AgentEntity, command: String): String {
        val base = "Siap, Bos. \"${command.trim()}\" sudah saya catat jadi tugas saya, " +
            "saya kerjakan sekarang."
        return if (agent.connectionType == "EMAIL" && agent.apiKey.isBlank()) {
            val who = agent.email.ifBlank { "email agent ini" }
            "$base (Mode Email: lengkapi API key yang dibuat pakai email $who " +
                "supaya agent ini jawab pakai AI.)"
        } else {
            base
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
