package com.kantorvirtual.app.engine

import com.kantorvirtual.app.data.AgentEntity

/**
 * Mesin interaksi antar agent (v1: lokal, tanpa server / tanpa API AI).
 *
 * Cara kerjanya: perintah Bos di kolom chat dibaca di sini.
 * - Kalau menyebut nama agent ("@Rani ...") atau kata kunci peran
 *   ("desain", "riset", "admin"), perintah itu jadi penugasan untuk
 *   agent tersebut, dan agent itu membalas di chat.
 * - Agent lain yang sedang ONLINE ikut menimpali secara bergiliran,
 *   supaya chat terlihat seperti kantor yang sedang bekerja.
 * - Kalau tidak ada agent yang cocok, semua agent ONLINE membalas
 *   singkat dan tugasnya masuk ke agent pertama yang ONLINE.
 *
 * v2 nanti: ganti isi fungsi ini dengan panggilan ke backend / LLM,
 * tanpa mengubah layar atau database.
 */
object AgentEngine {

    data class AgentReply(
        val agent: AgentEntity,
        val text: String,
        /** Judul penugasan yang dibuat dari perintah ini, kalau ada. */
        val taskTitle: String?
    )

    fun respondTo(command: String, agents: List<AgentEntity>): List<AgentReply> {
        val online = agents.filter { it.status == "ONLINE" }
        if (online.isEmpty()) return emptyList()
        val lower = command.lowercase()

        // Cari agent yang disebut namanya, atau yang perannya cocok.
        val mentioned = online.firstOrNull { lower.contains("@${it.name.lowercase()}") }
            ?: online.firstOrNull { lower.contains(it.name.lowercase()) }
            ?: online.firstOrNull { lower.contains(it.role.lowercase()) }

        val assignee = mentioned ?: online.first()
        val replies = mutableListOf<AgentReply>()

        replies += AgentReply(
            agent = assignee,
            text = "Siap, Bos. \"${command.trim()}\" sudah saya catat jadi tugas saya, saya kerjakan sekarang.",
            taskTitle = command.trim().take(120)
        )

        // Agent ONLINE lain ikut menimpali, maksimal 2 orang, bergiliran.
        online.filter { it.id != assignee.id }.take(2).forEach { other ->
            replies += AgentReply(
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
        return replies
    }
}
