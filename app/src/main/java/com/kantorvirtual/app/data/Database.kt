package com.kantorvirtual.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Satu akun agent di kantor virtual.
 *
 * v2 — koneksi ke AI eksternal (per agent):
 * - connectionType: "LOKAL" (simulasi v1), "EMAIL" (penautan akun email),
 *   atau "API" (pakai API key langsung).
 * - provider: "GEMINI" (default, gratis), "GROQ" (gratis),
 *   "OPENROUTER" (gratis, model ":free"), "OPENAI", "CLAUDE",
 *   atau "CUSTOM" (OpenAI-compatible). Muse tidak punya API publik,
 *   jadi tidak ada
 *   provider "MUSE" — agent yang "kayak Muse" memakai salah satu
 *   provider di atas.
 * - email: identitas akun email AI-nya (mode EMAIL). Password email
 *   TIDAK PERNAH diminta atau disimpan.
 * - apiKey: API key yang dibuat dengan email itu di situs provider
 *   (mis. Google AI Studio), tersimpan lokal di HP saja.
 * - model: nama model, kosong = default per provider. Untuk CUSTOM,
 *   kalau diawali "http" berarti base URL server OpenAI-compatible.
 * - connectionStatus: "BELUM_DICEK", "TERHUBUNG", atau "GAGAL".
 * - lastError: pesan error terakhir saat tes koneksi / chat.
 *
 * v3 — gateway MusangAPI/GemuseAPI (per agent):
 * - connectionType "MUSANG": agent memanggil akun Muse lewat gateway
 *   MusangAPI (pool akun, login satu per satu, rotasi + failover di
 *   gateway). Provider ikut "MUSANG".
 * - gatewayUrl: base URL gateway, kosong = default
 *   http://127.0.0.1:18610 (gateway jalan di HP/server sendiri).
 * - apiKey untuk MUSANG = API key gateway (awalan "m2a_"), dibuat di
 *   gateway sendiri — BUKAN password akun Muse, dan TIDAK PERNAH
 *   diminta password Muse. Login akun Muse dilakukan pemiliknya di
 *   muse.ai, lalu sesinya diimpor ke gateway (lihat README v3).
 */
@Entity(tableName = "agents")
data class AgentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val role: String,
    /** ONLINE, OFFLINE (keluar), atau BUSY */
    val status: String = "ONLINE",
    val connectionType: String = "LOKAL",
    val provider: String = "GEMINI",
    val email: String = "",
    val apiKey: String = "",
    val model: String = "",
    val connectionStatus: String = "BELUM_DICEK",
    val lastError: String = "",
    /** v3: base URL gateway MusangAPI (tipe MUSANG). Kosong = default. */
    val gatewayUrl: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    /** Agent ini punya kredensial AI dan siap dipanggil via LlmClient. */
    fun hasAiConnection(): Boolean =
        apiKey.isNotBlank() &&
            (connectionType == "API" || connectionType == "EMAIL" || connectionType == "MUSANG")

    /** Label satu baris untuk kartu agent, mis. "API • Gemini • TERHUBUNG". */
    fun connectionLabel(): String {
        val type = when (connectionType) {
            "EMAIL" -> "Email"
            "API" -> "API"
            "MUSANG" -> "MusangAPI"
            else -> "Lokal"
        }
        val who = when {
            connectionType == "EMAIL" && email.isNotBlank() -> email
            connectionType == "MUSANG" -> gatewayUrl.ifBlank { "http://127.0.0.1:18610" }
            else -> provider
        }
        return "Koneksi: $type • $who • $connectionStatus"
    }
}

/** Satu penugasan yang lahir dari perintah di kolom chat. */
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val agentId: Long,
    val title: String,
    /** TODO, DOING, DONE */
    val status: String = "TODO",
    val createdAt: Long = System.currentTimeMillis()
)

/** Satu baris di kolom chat — bisa dari Bos atau dari agent. */
@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** null = pesan dari Bos; kalau tidak null, id agent pengirim. */
    val agentId: Long?,
    val senderName: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface AgentDao {
    @Query("SELECT * FROM agents ORDER BY createdAt ASC")
    fun observeAgents(): Flow<List<AgentEntity>>

    @Query("SELECT * FROM agents WHERE id = :id")
    suspend fun getAgent(id: Long): AgentEntity?

    @Insert
    suspend fun insert(agent: AgentEntity): Long

    @Update
    suspend fun update(agent: AgentEntity)

    @Query("DELETE FROM agents WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM agents")
    suspend fun count(): Int
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY createdAt DESC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE agentId = :agentId ORDER BY createdAt DESC")
    fun observeTasksForAgent(agentId: Long): Flow<List<TaskEntity>>

    @Insert
    suspend fun insert(task: TaskEntity): Long

    @Query("UPDATE tasks SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages ORDER BY createdAt ASC")
    fun observeMessages(): Flow<List<MessageEntity>>

    @Insert
    suspend fun insert(message: MessageEntity)

    @Query("DELETE FROM messages")
    suspend fun clearAll()
}

/**
 * v4 — slot akun Muse (model MuseNatix): satu slot = satu profil WebView
 * terpisah yang membuka https://muse.ai/ di dalam aplikasi. Login
 * dilakukan pemilik akun langsung di halaman resmi muse.ai (OAuth/login
 * native), BUKAN API key manual, BUKAN tempel cookie. Cookie/sesi tiap
 * slot tersimpan di profil WebView-nya sendiri (profileName), tidak
 * dicampur antar akun dan tidak pernah diminta passwordnya.
 * terakhirDipakai = 0 berarti slot belum pernah dibuka/login.
 */
@Entity(tableName = "akun_slots")
data class AkunSlotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nama: String,
    /** Nama profil WebView (androidx.webkit ProfileStore) untuk slot ini. */
    val profileName: String,
    /** Terakhir slot dibuka (epoch ms); 0 = belum pernah dibuka. */
    val terakhirDipakai: Long = 0,
    val dibuat: Long = System.currentTimeMillis()
)

@Dao
interface AkunSlotDao {
    @Query("SELECT * FROM akun_slots ORDER BY dibuat ASC")
    fun observeSlots(): Flow<List<AkunSlotEntity>>

    @Insert
    suspend fun insert(slot: AkunSlotEntity): Long

    @Update
    suspend fun update(slot: AkunSlotEntity)

    @Query("DELETE FROM akun_slots WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM akun_slots")
    suspend fun count(): Int
}

@Database(
    entities = [
        AgentEntity::class, TaskEntity::class, MessageEntity::class,
        AkunSlotEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun agentDao(): AgentDao
    abstract fun taskDao(): TaskDao
    abstract fun messageDao(): MessageDao
    abstract fun akunSlotDao(): AkunSlotDao
}
