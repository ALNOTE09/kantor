package com.kantorvirtual.app.engine

import com.kantorvirtual.app.data.AgentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Klien AI eksternal untuk Kantor Virtual v2.
 *
 * Hanya memakai HttpURLConnection + org.json (bawaan Android) — tidak ada
 * dependency Gradle baru, jadi build GitHub tetap aman.
 *
 * Provider yang didukung (pilih per agent di Edit Agent).
 * Gratis, tanpa kartu (default agent baru = GEMINI):
 * - GEMINI: Google AI Studio, model default gemini-3.8-flash.
 * - GROQ: OpenAI-compatible, base URL https://api.groq.com/openai/v1,
 *   model default openai/gpt-oss-120b (limit kasar: ~30 req/menit,
 *   1.000 req/hari — bisa berubah, cek halaman Groq).
 * - OPENROUTER: OpenAI-compatible, base URL https://openrouter.ai/api/v1,
 *   model default google/gemma-4-31b-it:free (model gratis ditandai
 *   ":free"; limit kasar: ~20 req/menit, 50 req/hari — bisa berubah,
 *   cek halaman OpenRouter). Kalau model :free itu tidak ada, isi
 *   model lain yang berakhiran ":free" di kolom Model agent.
 * Berbayar / butuh key berbayar:
 * - OPENAI: api.openai.com, model default gpt-4o-mini.
 * - CLAUDE: api.anthropic.com, model default claude-3-5-sonnet-20241022.
 * - CUSTOM: server OpenAI-compatible. Kalau field model agent diawali
 *   "http", itu dipakai sebagai base URL + "/chat/completions";
 *   kalau tidak, endpoint OpenAI yang dipakai.
 * - MUSANG (v3): gateway MusangAPI/GemuseAPI — pool akun Muse yang
 *   dipanggil lewat API OpenAI-compatible di gateway sendiri
 *   (default http://127.0.0.1:18610, bisa diubah per agent di kolom
 *   URL gateway). Model yang dipakai "muse-spark". API key di sini
 *   adalah key gateway (awalan "m2a_"), BUKAN password akun Muse.
 *   Login akun Muse dilakukan pemiliknya di muse.ai, sesinya diimpor
 *   ke gateway satu per satu (cookie import / `gemuse login <nama>`),
 *   lalu dicek lewat tombol Tes di /admin gateway. Rotasi pool dan
 *   failover (akun "Jatah Habis"/ditolak → pindah ke akun lain)
 *   diurus gateway; aplikasi hanya memanggil endpoint gateway dan
 *   menampilkan error gateway apa adanya (mis. HTTP 402 = jatah
 *   habis, bukan pura-pura berhasil).
 *
 * Catatan jujur:
 * - Muse tidak punya API publik, jadi tidak ada provider "MUSE".
 *   Agent yang "kayak Muse" memakai salah satu provider di atas,
 *   atau MUSANG (gateway tidak resmi — lihat README v3).
 * - Mode EMAIL di aplikasi ini adalah penautan akun: email disimpan
 *   sebagai identitas akun, lalu API key dibuat dengan email itu di
 *   situs provider (mis. Google AI Studio), dan key itulah yang
 *   dipakai untuk memanggil API. Tidak ada login email-password
 *   langsung dari aplikasi pihak ketiga, dan password email tidak
 *   pernah diminta atau disimpan.
 * - API key hanya tersimpan di database lokal HP (Room) dan hanya
 *   dikirim ke API provider yang dipilih agent itu.
 */
object LlmClient {

    private const val TIMEOUT_MS = 60_000

    /** Gateway MUSANG menggerakkan browser muse.ai, jadi jawaban bisa
     * jauh lebih lama dari API biasa (pertama 7–15 detik, tugas berat
     * bisa semenit lebih). Timeout baca khusus MUSANG dibuat longgar
     * supaya tugas yang sedang jalan tidak diputus di tengah. */
    private const val MUSANG_TIMEOUT_MS = 180_000

    /** Base URL default gateway MusangAPI (jalan di HP/server sendiri). */
    const val DEFAULT_GATEWAY_URL = "http://127.0.0.1:18610"

    /**
     * Base URL gateway agent ini (kolom URL gateway, kosong = default).
     * Dinormalkan supaya tempelan yang wajar tetap jalan: tanpa skema
     * ("127.0.0.1:18610") ditambah "http://", dan akhiran halaman
     * gateway yang sering ditempel dari panduan ("/chat", "/admin",
     * "/v1", "/v1/chat/completions") dibuang — endpoint API-nya
     * ditambahkan sendiri di [chat].
     */
    fun gatewayBaseUrl(agent: AgentEntity): String {
        var url = agent.gatewayUrl.trim().ifBlank { DEFAULT_GATEWAY_URL }.trimEnd('/')
        if (!url.contains("://")) url = "http://$url"
        val suffixes = listOf(
            "/v1/chat/completions", "/chat/completions", "/v1", "/chat", "/admin"
        )
        var stripped = true
        while (stripped) {
            stripped = false
            for (suffix in suffixes) {
                if (url.endsWith(suffix)) {
                    url = url.dropLast(suffix.length).trimEnd('/')
                    stripped = true
                }
            }
        }
        return url
    }

    fun systemPrompt(agent: AgentEntity): String =
        "Kamu adalah ${agent.name}, ${agent.role} di Kantor Virtual. " +
            "Jawab singkat, bahasa Indonesia santai, panggil user 'Bos'."

    private fun defaultModel(agent: AgentEntity): String = when (agent.provider) {
        "GROQ" -> "openai/gpt-oss-120b"
        "OPENROUTER" -> "google/gemma-4-31b-it:free"
        "OPENAI" -> "gpt-4o-mini"
        "CLAUDE" -> "claude-3-5-sonnet-20241022"
        "CUSTOM" -> "gpt-4o-mini"
        "MUSANG" -> "muse-spark"
        else -> "gemini-3.8-flash"
    }

    private fun modelOrDefault(agent: AgentEntity): String =
        agent.model.trim().ifBlank { defaultModel(agent) }

    /** Kirim satu perintah ke AI agent ini, kembalikan jawaban teksnya. */
    suspend fun chat(agent: AgentEntity, userPrompt: String): String =
        withContext(Dispatchers.IO) {
            if (agent.apiKey.isBlank()) {
                throw IllegalStateException(
                    "API key ${agent.name} belum diisi, Bos. Lengkapi di Edit Agent."
                )
            }
            val system = systemPrompt(agent)
            when (agent.provider) {
                "GEMINI" -> chatGemini(agent, system, userPrompt)
                // GROQ dan OPENROUTER: jalur OpenAI-compatible yang sama
                // seperti OPENAI, hanya base URL + model default yang beda.
                "GROQ" -> chatOpenAiCompatible(
                    "https://api.groq.com/openai/v1/chat/completions",
                    agent.apiKey, modelOrDefault(agent), system, userPrompt
                )
                "OPENROUTER" -> chatOpenAiCompatible(
                    "https://openrouter.ai/api/v1/chat/completions",
                    agent.apiKey, modelOrDefault(agent), system, userPrompt,
                    extraHeaders = mapOf(
                        "HTTP-Referer" to "https://github.com/ALNOTE09/kantor",
                        "X-Title" to "Kantor Virtual"
                    )
                )
                "OPENAI" -> chatOpenAiCompatible(
                    "https://api.openai.com/v1/chat/completions",
                    agent.apiKey, modelOrDefault(agent), system, userPrompt
                )
                "CLAUDE" -> chatClaude(agent, system, userPrompt)
                // MUSANG (v3): gateway MusangAPI/GemuseAPI, endpoint
                // OpenAI-compatible. Model muse-spark; apiKey = key
                // gateway (m2a_...). Pool/failover diurus gateway.
                "MUSANG" -> chatOpenAiCompatible(
                    gatewayBaseUrl(agent) + "/v1/chat/completions",
                    agent.apiKey, "muse-spark", system, userPrompt,
                    timeoutMs = MUSANG_TIMEOUT_MS
                )
                "CUSTOM" -> {
                    val modelField = agent.model.trim()
                    if (modelField.startsWith("http")) {
                        // Model berisi base URL server OpenAI-compatible.
                        chatOpenAiCompatible(
                            modelField.trimEnd('/') + "/chat/completions",
                            agent.apiKey, "custom", system, userPrompt
                        )
                    } else {
                        chatOpenAiCompatible(
                            "https://api.openai.com/v1/chat/completions",
                            agent.apiKey, modelOrDefault(agent), system, userPrompt
                        )
                    }
                }
                else -> throw IllegalStateException(
                    "Provider ${agent.provider} tidak dikenal, Bos."
                )
            }
        }

    /** Tes koneksi: kirim prompt pendek, kembalikan jawaban atau error. */
    suspend fun testConnection(agent: AgentEntity): Result<String> =
        runCatching { chat(agent, "Balas dengan kata: OK") }

    private fun chatGemini(agent: AgentEntity, system: String, userPrompt: String): String {
        val model = modelOrDefault(agent)
        val key = URLEncoder.encode(agent.apiKey.trim(), "UTF-8")
        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"
        val body = JSONObject().apply {
            put(
                "contents", JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put(
                                "parts", JSONArray().apply {
                                    put(
                                        JSONObject().put(
                                            "text",
                                            "$system\n\nPerintah Bos: $userPrompt"
                                        )
                                    )
                                }
                            )
                        }
                    )
                }
            )
        }
        val response = postJson(url, emptyMap(), body.toString())
        val text = response.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            .orEmpty()
        if (text.isBlank()) throw IllegalStateException("Gemini mengembalikan jawaban kosong, Bos.")
        return text.trim()
    }

    private fun chatOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        system: String,
        userPrompt: String,
        extraHeaders: Map<String, String> = emptyMap(),
        timeoutMs: Int = TIMEOUT_MS
    ): String {
        val body = JSONObject().apply {
            put("model", model)
            put(
                "messages", JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "system")
                            put("content", system)
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", userPrompt)
                        }
                    )
                }
            )
        }
        val response = postJson(
            endpoint,
            mapOf("Authorization" to "Bearer ${apiKey.trim()}") + extraHeaders,
            body.toString(),
            timeoutMs
        )
        val text = response.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
        if (text.isBlank()) throw IllegalStateException("AI mengembalikan jawaban kosong, Bos.")
        return text.trim()
    }

    private fun chatClaude(agent: AgentEntity, system: String, userPrompt: String): String {
        val body = JSONObject().apply {
            put("model", modelOrDefault(agent))
            put("max_tokens", 1024)
            put("system", system)
            put(
                "messages", JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put("content", userPrompt)
                        }
                    )
                }
            )
        }
        val response = postJson(
            "https://api.anthropic.com/v1/messages",
            mapOf(
                "x-api-key" to agent.apiKey.trim(),
                "anthropic-version" to "2023-06-01"
            ),
            body.toString()
        )
        val text = response.optJSONArray("content")
            ?.optJSONObject(0)
            ?.optString("text")
            .orEmpty()
        if (text.isBlank()) throw IllegalStateException("Claude mengembalikan jawaban kosong, Bos.")
        return text.trim()
    }

    /** POST JSON, kembalikan JSONObject jawaban. Error HTTP dilempar sebagai Exception singkat. */
    private fun postJson(
        urlString: String,
        headers: Map<String, String>,
        body: String,
        timeoutMs: Int = TIMEOUT_MS
    ): JSONObject {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            // Sambungnya harus cepat gagal; yang boleh lama itu nunggu
            // jawaban (gateway MUSANG menggerakkan browser).
            connectTimeout = minOf(timeoutMs, 15_000)
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            headers.forEach { (key, value) -> setRequestProperty(key, value) }
        }
        try {
            OutputStreamWriter(connection.outputStream, "UTF-8").use { it.write(body) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.let {
                BufferedReader(InputStreamReader(it, "UTF-8")).use { reader -> reader.readText() }
            }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: ${shortError(raw)}")
            }
            return JSONObject(raw)
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            // Gateway lokal yang mati bukan masalah internet — arahkan
            // Bos ke Termux, bukan ke Wi-Fi.
            val local = urlString.contains("127.0.0.1") || urlString.contains("localhost")
            val hint = if (local) {
                "Gateway lokal tidak menjawab, Bos — pastikan Termux jalan " +
                    "dan gateway nyala (gemuse start), lalu coba lagi."
            } else {
                "Cek internet, Bos."
            }
            throw IllegalStateException(
                "Tidak bisa menghubungi AI (${e.message ?: "koneksi gagal"}). $hint",
                e
            )
        } finally {
            connection.disconnect()
        }
    }

    /** Ambil pesan error yang singkat dari body error JSON, kalau ada. */
    private fun shortError(raw: String): String {
        if (raw.isBlank()) return "tidak ada keterangan dari server"
        return try {
            val json = JSONObject(raw)
            json.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: raw.take(200)
        } catch (e: Exception) {
            raw.take(200)
        }
    }
}
