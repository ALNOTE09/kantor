package com.kantorvirtual.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.room.Room
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.kantorvirtual.app.data.AkunSlotDao
import com.kantorvirtual.app.data.AkunSlotEntity
import com.kantorvirtual.app.data.AppDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Kantor Virtual v4 — slot akun Muse native (model MuseNatix).
 *
 * Sistemnya BUKAN masukin API key manual, BUKAN tempel cookie, BUKAN
 * gateway. Ketuk "Tambahkan Akun" -> halaman login resmi https://muse.ai/
 * terbuka di dalam aplikasi -> pemilik akun login sendiri (OAuth/login
 * native Meta) -> slot langsung kesambung. Tiap slot memakai profil
 * WebView terpisah (androidx.webkit ProfileStore), jadi cookie/sesi
 * tiap akun sendiri-sendiri dan tidak tercampur. Password tidak pernah
 * diminta atau disimpan aplikasi.
 */

private const val MAKS_AKUN = 20
private const val URL_MUSE = "https://muse.ai/"

private val Navy = Color(0xFF1B1B3A)
private val Ungu = Color(0xFF6C5CE7)
private val Merah = Color(0xFFD64545)
private val AbuTeks = Color(0xFF5A5A72)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "kantor-virtual.db"
        ).fallbackToDestructiveMigration().build()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Navy,
                    secondary = Ungu,
                    background = Color(0xFFE6E1F5),
                    surface = Color.White
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Aplikasi(db.akunSlotDao())
                }
            }
        }
    }
}

private enum class Tab(val label: String) {
    AKUN("Akun"), MONITOR("Monitor"), SESI("Sesi"), PENGATURAN("Pengaturan")
}

@Composable
private fun Aplikasi(dao: AkunSlotDao) {
    val slots by dao.observeSlots().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(Tab.AKUN) }
    var slotTerbuka by remember { mutableStateOf<AkunSlotEntity?>(null) }
    var slotEdit by remember { mutableStateOf<AkunSlotEntity?>(null) }
    var slotReset by remember { mutableStateOf<AkunSlotEntity?>(null) }
    var tampilBroadcast by remember { mutableStateOf(false) }
    var tampilMuseTalk by remember { mutableStateOf(false) }
    var pesanInfo by remember { mutableStateOf<String?>(null) }
    val multiProfil = remember {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }

    fun bukaSlot(slot: AkunSlotEntity) {
        val sekarang = System.currentTimeMillis()
        scope.launch { dao.update(slot.copy(terakhirDipakai = sekarang)) }
        slotTerbuka = slot.copy(terakhirDipakai = sekarang)
    }

    fun tambahAkun() {
        if (slots.size >= MAKS_AKUN) {
            pesanInfo = "Maksimal $MAKS_AKUN akun dalam satu aplikasi, Bos."
            return
        }
        val nomorTerpakai = slots.mapNotNull {
            it.nama.removePrefix("Akun ").toIntOrNull()
        }.toSet()
        var nomor = 1
        while (nomor in nomorTerpakai) nomor++
        val slot = AkunSlotEntity(
            nama = "Akun $nomor",
            profileName = "akun_" + UUID.randomUUID().toString().take(8)
        )
        scope.launch {
            val id = dao.insert(slot)
            bukaSlot(slot.copy(id = id))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFB9B0E4), Color(0xFFDCD6F2), Color(0xFFF0EBFA))
                )
            )
    ) {
        val terbuka = slotTerbuka
        if (terbuka != null) {
            LayarWebAkun(
                slot = terbuka,
                multiProfil = multiProfil,
                onKembali = { slotTerbuka = null }
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    when (tab) {
                        Tab.AKUN -> LayarAkun(
                            slots = slots,
                            multiProfil = multiProfil,
                            onBuka = { bukaSlot(it) },
                            onEdit = { slotEdit = it },
                            onReset = { slotReset = it },
                            onTambah = { tambahAkun() },
                            onBroadcast = { tampilBroadcast = true },
                            onMuseTalk = { tampilMuseTalk = true }
                        )
                        Tab.MONITOR -> LayarMonitor(slots = slots, onBuka = { bukaSlot(it) })
                        Tab.SESI -> LayarSesi(slots = slots, onBuka = { bukaSlot(it) })
                        Tab.PENGATURAN -> LayarPengaturan(
                            jumlahAkun = slots.size,
                            multiProfil = multiProfil,
                            onResetSemua = {
                                scope.launch {
                                    slots.forEach { slot ->
                                        resetProfil(slot.profileName, multiProfil)
                                        dao.update(slot.copy(terakhirDipakai = 0))
                                    }
                                }
                                pesanInfo = "Semua slot sudah di-reset. " +
                                    "Ketuk akunnya untuk login lagi."
                            }
                        )
                    }
                }
                NavigasiBawah(tab = tab, onPilih = { tab = it })
            }
        }
    }

    slotEdit?.let { slot ->
        DialogEditAkun(
            slot = slot,
            onTutup = { slotEdit = null },
            onSimpan = { namaBaru ->
                scope.launch { dao.update(slot.copy(nama = namaBaru)) }
                slotEdit = null
            },
            onHapus = {
                resetProfil(slot.profileName, multiProfil)
                scope.launch { dao.deleteById(slot.id) }
                slotEdit = null
            }
        )
    }

    slotReset?.let { slot ->
        AlertDialog(
            onDismissRequest = { slotReset = null },
            title = { Text("Reset ${slot.nama}?") },
            text = {
                Text(
                    "Sesi login slot ini dihapus dari HP. Slotnya tetap ada, " +
                        "tapi Bos harus login lagi di muse.ai waktu membukanya."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    resetProfil(slot.profileName, multiProfil)
                    scope.launch { dao.update(slot.copy(terakhirDipakai = 0)) }
                    slotReset = null
                }) { Text("Reset", color = Merah) }
            },
            dismissButton = {
                TextButton(onClick = { slotReset = null }) { Text("Batal") }
            }
        )
    }

    if (tampilBroadcast) {
        DialogBroadcast(
            jumlahAkun = slots.count { it.terakhirDipakai > 0 },
            onTutup = { tampilBroadcast = false }
        )
    }

    if (tampilMuseTalk) {
        AlertDialog(
            onDismissRequest = { tampilMuseTalk = false },
            title = { Text("Muse Talk") },
            text = {
                Text(
                    "Ruang grup antar akun Muse lagi disiapkan, Bos. " +
                        "Sementara ini tiap akun dibuka dari tab Akun."
                )
            },
            confirmButton = {
                TextButton(onClick = { tampilMuseTalk = false }) { Text("Oke") }
            }
        )
    }

    pesanInfo?.let { pesan ->
        AlertDialog(
            onDismissRequest = { pesanInfo = null },
            title = { Text("Info") },
            text = { Text(pesan) },
            confirmButton = {
                TextButton(onClick = { pesanInfo = null }) { Text("Oke") }
            }
        )
    }
}

@Composable
private fun LayarAkun(
    slots: List<AkunSlotEntity>,
    multiProfil: Boolean,
    onBuka: (AkunSlotEntity) -> Unit,
    onEdit: (AkunSlotEntity) -> Unit,
    onReset: (AkunSlotEntity) -> Unit,
    onTambah: () -> Unit,
    onBroadcast: () -> Unit,
    onMuseTalk: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 36.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.75f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("M", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ungu)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "KANTOR VIRTUAL",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp,
                    color = Navy
                )
                Text(
                    "SEMUA AKUNMU, SATU TEMPAT",
                    fontSize = 11.sp,
                    letterSpacing = 3.sp,
                    color = AbuTeks
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onBroadcast,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Navy)
                ) {
                    Icon(Icons.Filled.Campaign, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Broadcast", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onMuseTalk,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = AbuTeks)
                    Spacer(Modifier.width(8.dp))
                    Text("Muse Talk", color = AbuTeks, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (!multiProfil) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFFFF3CD).copy(alpha = 0.95f)
                    )
                ) {
                    Text(
                        "WebView di HP ini belum mendukung profil terpisah, " +
                            "jadi semua slot akan berbagi sesi login yang sama. " +
                            "Perbarui Android System WebView / Chrome supaya " +
                            "tiap akun punya sesinya sendiri.",
                        modifier = Modifier.padding(14.dp),
                        fontSize = 13.sp,
                        color = Navy
                    )
                }
            }
        }
        items(slots, key = { it.id }) { slot ->
            KartuAkun(
                slot = slot,
                onBuka = { onBuka(slot) },
                onEdit = { onEdit(slot) },
                onReset = { onReset(slot) }
            )
        }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onTambah() },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.White.copy(alpha = 0.85f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, Ungu, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = Ungu)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            "Tambahkan Akun",
                            fontWeight = FontWeight.SemiBold,
                            color = Navy,
                            fontSize = 16.sp
                        )
                        Text(
                            "Ketuk untuk masuk akun baru",
                            color = AbuTeks,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun KartuAkun(
    slot: AkunSlotEntity,
    onBuka: () -> Unit,
    onEdit: () -> Unit,
    onReset: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onBuka() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.9f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, Ungu, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (slot.terakhirDipakai > 0) {
                    Text(
                        slot.nama.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        color = Ungu,
                        fontSize = 18.sp
                    )
                } else {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = Ungu)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    slot.nama,
                    fontWeight = FontWeight.SemiBold,
                    color = Navy,
                    fontSize = 16.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (slot.terakhirDipakai > 0) Color(0xFF9E9EB8)
                                else Color(0xFFC9C9D6)
                            )
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(statusSlot(slot), color = AbuTeks, fontSize = 13.sp)
                }
            }
            Text(
                "Edit",
                color = Navy,
                fontSize = 14.sp,
                modifier = Modifier
                    .clickable { onEdit() }
                    .padding(6.dp)
            )
            Text("·", color = AbuTeks)
            Text(
                "Reset",
                color = Merah,
                fontSize = 14.sp,
                modifier = Modifier
                    .clickable { onReset() }
                    .padding(6.dp)
            )
        }
    }
}

@Composable
private fun LayarMonitor(slots: List<AkunSlotEntity>, onBuka: (AkunSlotEntity) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 28.dp)
    ) {
        Text("Monitor", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Navy)
        Spacer(Modifier.height(6.dp))
        Text(
            "Status tiap slot akun. Pemakaian kuota per akun menyusul.",
            color = AbuTeks,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(16.dp))
        if (slots.isEmpty()) {
            Text("Belum ada akun. Tambahkan dari tab Akun.", color = AbuTeks)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(slots, key = { it.id }) { slot ->
                KartuAkun(slot = slot, onBuka = { onBuka(slot) }, onEdit = {}, onReset = {})
            }
        }
    }
}

@Composable
private fun LayarSesi(slots: List<AkunSlotEntity>, onBuka: (AkunSlotEntity) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 28.dp)
    ) {
        Text("Sesi", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Navy)
        Spacer(Modifier.height(6.dp))
        Text(
            "Ketuk akun untuk membuka sesi muse.ai-nya.",
            color = AbuTeks,
            fontSize = 13.sp
        )
        Spacer(Modifier.height(16.dp))
        if (slots.isEmpty()) {
            Text("Belum ada akun. Tambahkan dari tab Akun.", color = AbuTeks)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(slots, key = { it.id }) { slot ->
                KartuAkun(slot = slot, onBuka = { onBuka(slot) }, onEdit = {}, onReset = {})
            }
        }
    }
}

@Composable
private fun LayarPengaturan(
    jumlahAkun: Int,
    multiProfil: Boolean,
    onResetSemua: () -> Unit
) {
    var konfirmasiReset by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 28.dp)
    ) {
        Text("Pengaturan", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Navy)
        Spacer(Modifier.height(16.dp))
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White.copy(alpha = 0.9f)
            )
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Kantor Virtual 1.0", fontWeight = FontWeight.SemiBold, color = Navy)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Slot akun native: ketuk Tambahkan Akun, login langsung " +
                        "di halaman resmi muse.ai di dalam aplikasi. Tanpa API " +
                        "key manual, tanpa tempel cookie. Sesi tiap akun " +
                        "tersimpan terpisah di HP ini.",
                    color = AbuTeks,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(10.dp))
                Text("Akun terdaftar: $jumlahAkun dari $MAKS_AKUN", color = Navy, fontSize = 14.sp)
                Text(
                    "Profil WebView terpisah: " +
                        if (multiProfil) "didukung HP ini" else "tidak didukung HP ini",
                    color = Navy,
                    fontSize = 14.sp
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = { konfirmasiReset = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Reset semua akun", color = Merah)
        }
    }
    if (konfirmasiReset) {
        AlertDialog(
            onDismissRequest = { konfirmasiReset = false },
            title = { Text("Reset semua akun?") },
            text = {
                Text(
                    "Semua sesi login slot dihapus dari HP. Slotnya tetap ada, " +
                        "tapi tiap akun harus login lagi waktu dibuka."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    konfirmasiReset = false
                    onResetSemua()
                }) { Text("Reset semua", color = Merah) }
            },
            dismissButton = {
                TextButton(onClick = { konfirmasiReset = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun NavigasiBawah(tab: Tab, onPilih: (Tab) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(32.dp))
                .background(Color.White.copy(alpha = 0.92f))
                .padding(6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Tab.entries.forEach { t ->
                val aktif = t == tab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(26.dp))
                        .background(if (aktif) Navy else Color.Transparent)
                        .clickable { onPilih(t) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = when (t) {
                            Tab.AKUN -> Icons.Filled.Person
                            Tab.MONITOR -> Icons.Filled.ShowChart
                            Tab.SESI -> Icons.Filled.GridView
                            Tab.PENGATURAN -> Icons.Filled.Settings
                        },
                        contentDescription = t.label,
                        tint = if (aktif) Color.White else AbuTeks,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        t.label,
                        fontSize = 11.sp,
                        color = if (aktif) Color.White else AbuTeks,
                        fontWeight = if (aktif) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogEditAkun(
    slot: AkunSlotEntity,
    onTutup: () -> Unit,
    onSimpan: (String) -> Unit,
    onHapus: () -> Unit
) {
    var nama by remember(slot.id) { mutableStateOf(slot.nama) }
    var konfirmasiHapus by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onTutup,
        title = { Text("Edit akun") },
        text = {
            Column {
                OutlinedTextField(
                    value = nama,
                    onValueChange = { nama = it },
                    label = { Text("Nama akun") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { konfirmasiHapus = true }) {
                    Text("Hapus akun ini", color = Merah)
                }
                if (konfirmasiHapus) {
                    Text(
                        "Slot dan sesi loginnya dihapus permanen dari HP.",
                        color = AbuTeks,
                        fontSize = 13.sp
                    )
                }
            }
        },
        confirmButton = {
            if (konfirmasiHapus) {
                TextButton(onClick = onHapus) { Text("Hapus", color = Merah) }
            } else {
                TextButton(
                    onClick = { onSimpan(nama.ifBlank { slot.nama }) }
                ) { Text("Simpan") }
            }
        },
        dismissButton = {
            TextButton(onClick = onTutup) { Text("Batal") }
        }
    )
}

@Composable
private fun DialogBroadcast(jumlahAkun: Int, onTutup: () -> Unit) {
    var pesan by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onTutup,
        title = { Text("Broadcast") },
        text = {
            Column {
                Text(
                    "Kirim satu pesan ke semua akun ($jumlahAkun akun pernah dibuka). " +
                        "Pengiriman otomatis lagi disiapkan; sementara ini salin " +
                        "pesannya lalu tempel di tiap akun.",
                    color = AbuTeks,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pesan,
                    onValueChange = { pesan = it },
                    label = { Text("Isi pesan") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    clipboard.setText(AnnotatedString(pesan))
                    onTutup()
                },
                enabled = pesan.isNotBlank()
            ) { Text("Salin pesan") }
        },
        dismissButton = {
            TextButton(onClick = onTutup) { Text("Tutup") }
        }
    )
}

/**
 * Layar sesi satu akun: WebView dengan profil terpisah membuka muse.ai.
 * Login dilakukan pemilik akun di halaman resmi Meta/Muse di sini.
 */
@Composable
private fun LayarWebAkun(
    slot: AkunSlotEntity,
    multiProfil: Boolean,
    onKembali: () -> Unit
) {
    var webView by remember(slot.id) { mutableStateOf<WebView?>(null) }
    var progres by remember(slot.id) { mutableIntStateOf(0) }
    var tampilSinkron by remember(slot.id) { mutableStateOf(true) }
    var callbackFile by remember {
        mutableStateOf<ValueCallback<Array<Uri>>?>(null)
    }

    // Layar sinkron seperti di video: tampil selama halaman muse.ai
    // dimuat, hilang sendiri saat selesai, atau dilewati manual.
    LaunchedEffect(progres) {
        if (progres >= 100) tampilSinkron = false
    }
    LaunchedEffect(slot.id) {
        delay(12_000)
        tampilSinkron = false
    }
    val peluncurFile = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { hasil ->
        val cb = callbackFile
        callbackFile = null
        cb?.onReceiveValue(
            WebChromeClient.FileChooserParams.parseResult(
                hasil.resultCode,
                hasil.data
            )
        )
    }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onKembali()
    }

    DisposableEffect(slot.id) {
        onDispose {
            webView?.destroy()
            webView = null
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color.White)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Navy)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onKembali) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Kembali",
                    tint = Color.White
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    slot.nama,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
                Text("muse.ai", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            }
            IconButton(onClick = { webView?.reload() }) {
                Icon(
                    Icons.Filled.Refresh,
                    contentDescription = "Muat ulang",
                    tint = Color.White
                )
            }
        }
        if (progres in 1..99) {
            LinearProgressIndicator(
                progress = { progres / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = Ungu
            )
        }
        Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    if (multiProfil) {
                        // Profil harus dipasang sebelum halaman pertama dimuat,
                        // supaya cookie/sesi slot ini terpisah dari slot lain.
                        WebViewCompat.setProfile(this, slot.profileName)
                    }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.setSupportMultipleWindows(false)
                    val cookieManager = if (multiProfil) {
                        ProfileStore.getInstance()
                            .getOrCreateProfile(slot.profileName)
                            .cookieManager
                    } else {
                        CookieManager.getInstance()
                    }
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            // Halaman muse.ai dan login Meta tetap di dalam
                            // aplikasi supaya sesi slot tidak bocor ke browser.
                            return false
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progres = newProgress
                        }

                        override fun onShowFileChooser(
                            webView: WebView?,
                            filePathCallback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?
                        ): Boolean {
                            callbackFile?.onReceiveValue(null)
                            callbackFile = filePathCallback
                            return try {
                                val intent = fileChooserParams?.createIntent()
                                if (intent != null) {
                                    peluncurFile.launch(intent)
                                    true
                                } else {
                                    callbackFile = null
                                    filePathCallback?.onReceiveValue(null)
                                    false
                                }
                            } catch (e: Exception) {
                                callbackFile = null
                                filePathCallback?.onReceiveValue(null)
                                false
                            }
                        }
                    }
                    setDownloadListener { url, _, _, _, _ ->
                        try {
                            ctx.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            )
                        } catch (e: Exception) {
                            // Tidak ada aplikasi untuk membuka unduhan; abaikan.
                        }
                    }
                    webView = this
                    loadUrl(URL_MUSE)
                }
            }
        )
        if (tampilSinkron) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFFB9B0E4),
                                Color(0xFFDCD6F2),
                                Color(0xFFF0EBFA)
                            )
                        )
                    )
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(color = Ungu)
                Spacer(Modifier.height(20.dp))
                Text(
                    "Menyinkronkan pemakaian…",
                    color = Navy,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(slot.nama, color = AbuTeks, fontSize = 14.sp)
                Spacer(Modifier.height(24.dp))
                OutlinedButton(onClick = { tampilSinkron = false }) {
                    Text("Lewati", color = Navy)
                }
            }
        }
        }
    }
}

/** Hapus cookie + penyimpanan web satu profil slot (logout slot). */
private fun resetProfil(profileName: String, multiProfil: Boolean) {
    try {
        if (multiProfil) {
            val profile = ProfileStore.getInstance().getOrCreateProfile(profileName)
            profile.cookieManager.removeAllCookies(null)
            profile.cookieManager.flush()
            profile.webStorage.deleteAllData()
        } else {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
    } catch (e: Exception) {
        // Reset gagal sebagian tidak boleh membuat aplikasi crash.
    }
}

private fun statusSlot(slot: AkunSlotEntity): String {
    if (slot.terakhirDipakai <= 0) return "Belum login — ketuk untuk masuk"
    return "Diam, terakhir ${waktuRelatif(slot.terakhirDipakai)}"
}

private fun waktuRelatif(epochMs: Long): String {
    val selisih = System.currentTimeMillis() - epochMs
    val menit = selisih / 60_000
    val jam = menit / 60
    val hari = jam / 24
    return when {
        menit < 1 -> "baru saja"
        menit < 60 -> "$menit menit lalu"
        jam < 24 -> "$jam jam lalu"
        hari == 1L -> "kemarin"
        hari < 7 -> "$hari hari lalu"
        else -> SimpleDateFormat("d MMM yyyy", Locale("id", "ID"))
            .format(Date(epochMs))
    }
}
