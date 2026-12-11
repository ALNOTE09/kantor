package com.kantorvirtual.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kantorvirtual.app.data.AgentEntity
import com.kantorvirtual.app.data.TaskEntity
import com.kantorvirtual.app.engine.LlmClient
import com.kantorvirtual.app.ui.AppViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                KantorVirtualApp(viewModel)
            }
        }
    }
}

/** Judul tugas yang sedang "disidangkan": dikerjakan 2+ agent berbeda
 * dan belum DONE. Dipakai Majelis (statistik) dan Ruangan (zona Meeting Kaca). */
private fun sidangTitles(tasks: List<TaskEntity>): List<String> =
    tasks.filter { it.status != "DONE" }
        .groupBy { it.title }
        .filter { (_, list) -> list.map { it.agentId }.distinct().size >= 2 }
        .keys.toList()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KantorVirtualApp(viewModel: AppViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "dashboard"
    val agents by viewModel.agents.collectAsState()
    val busy by viewModel.busy.collectAsState()
    // v3 — Mode Malam: tema gelap kalau nightMode nyala.
    val nightMode by viewModel.nightMode.collectAsState()

    MaterialTheme(colorScheme = if (nightMode) darkColorScheme() else lightColorScheme()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Kantor Virtual") },
                    actions = {
                        if (busy) {
                            CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp))
                        } else {
                            IconButton(onClick = { viewModel.refresh() }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                            }
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = route == "dashboard",
                        onClick = { navController.navigate("dashboard") },
                        icon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
                        label = { Text("Dashboard") }
                    )
                    NavigationBarItem(
                        selected = route == "agents",
                        onClick = { navController.navigate("agents") },
                        icon = { Icon(Icons.Default.Group, contentDescription = null) },
                        label = { Text("Agent") }
                    )
                    NavigationBarItem(
                        selected = route == "grup",
                        onClick = { navController.navigate("grup") },
                        icon = { Icon(Icons.Default.Groups, contentDescription = null) },
                        label = { Text("Grup") }
                    )
                    NavigationBarItem(
                        selected = route == "majelis",
                        onClick = { navController.navigate("majelis") },
                        icon = { Icon(Icons.Default.AccountBalance, contentDescription = null) },
                        label = { Text("Majelis") }
                    )
                    NavigationBarItem(
                        selected = route == "ruangan",
                        onClick = { navController.navigate("ruangan") },
                        icon = { Icon(Icons.Default.Map, contentDescription = null) },
                        label = { Text("Ruangan") }
                    )
                }
            }
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = "dashboard",
                modifier = Modifier.padding(padding)
            ) {
                composable("dashboard") {
                    DashboardScreen(
                        agentCount = agents.size,
                        onlineCount = agents.count { it.status == "ONLINE" },
                        onOpenAgents = { navController.navigate("agents") },
                        onOpenChat = { navController.navigate("chat") },
                        tasks = viewModel.tasks.collectAsState().value,
                        onToggleTask = { task, done -> viewModel.setTaskDone(task, done) }
                    )
                }
                composable("agents") {
                    AgentsScreen(
                        viewModel = viewModel,
                        onOpenChat = { navController.navigate("chat") }
                    )
                }
                // Route chat tetap ada, tapi tanpa item nav — dibuka dari tombol "Buka" di AgentsScreen.
                composable("chat") {
                    ChatScreen(viewModel = viewModel)
                }
                composable("grup") {
                    GrupChatScreen(viewModel = viewModel)
                }
                composable("majelis") {
                    MajelisScreen(viewModel = viewModel)
                }
                composable("ruangan") {
                    RuanganScreen(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun DashboardScreen(
    agentCount: Int,
    onlineCount: Int,
    onOpenAgents: () -> Unit,
    onOpenChat: () -> Unit,
    tasks: List<TaskEntity>,
    onToggleTask: (TaskEntity, Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Selamat datang, Bos.", style = MaterialTheme.typography.headlineSmall)
            Text(
                "$onlineCount dari $agentCount agent sedang online. " +
                    "Beri perintah di menu Chat, agent akan membalas dan tugasnya tercatat di sini.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onOpenAgents, modifier = Modifier.weight(1f)) {
                    Text("Menu Agent")
                }
                Button(onClick = onOpenChat, modifier = Modifier.weight(1f)) {
                    Text("Menu Chat")
                }
            }
        }
        item { Text("Penugasan", style = MaterialTheme.typography.titleMedium) }
        if (tasks.isEmpty()) {
            item { Text("Belum ada tugas. Kirim perintah di Chat untuk membuat penugasan pertama.") }
        } else {
            items(tasks) { task ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = task.status == "DONE",
                        onCheckedChange = { done -> onToggleTask(task, done) }
                    )
                    Text(task.title, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun AgentsScreen(viewModel: AppViewModel, onOpenChat: () -> Unit) {
    val agents by viewModel.agents.collectAsState()
    val lastSync by viewModel.lastSync.collectAsState()
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AgentEntity?>(null) }
    var toDelete by remember { mutableStateOf<AgentEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(lastSync, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(agents) { agent ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(agent.name, style = MaterialTheme.typography.titleMedium)
                                Text("${agent.role} • ${agent.status}")
                                // v2: jenis koneksi AI agent ini + status terakhirnya.
                                Text(agent.connectionLabel(), style = MaterialTheme.typography.bodySmall)
                                if (agent.connectionStatus == "GAGAL" && agent.lastError.isNotBlank()) {
                                    Text(agent.lastError, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (agent.connectionType != "LOKAL") {
                                IconButton(onClick = { viewModel.testConnection(agent) }) {
                                    Icon(Icons.Default.Check, contentDescription = "Tes Koneksi")
                                }
                            }
                            IconButton(onClick = { onOpenChat() }) {
                                Icon(Icons.Default.OpenInNew, contentDescription = "Buka")
                            }
                            IconButton(onClick = { editing = agent }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit")
                            }
                            IconButton(onClick = { toDelete = agent }) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus")
                            }
                            if (agent.status == "ONLINE") {
                                IconButton(onClick = { viewModel.logoutAgent(agent) }) {
                                    Icon(Icons.Default.ExitToApp, contentDescription = "Keluar")
                                }
                            } else {
                                IconButton(onClick = { viewModel.loginAgent(agent) }) {
                                    Icon(Icons.Default.Login, contentDescription = "Masuk lagi")
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Tambah Akun Agent")
        }
    }

    if (showAdd) {
        AgentFormDialog(
            title = "Tambah Agent",
            onDismiss = { showAdd = false },
            onSave = { name, role, connectionType, provider, email, apiKey, model, gatewayUrl ->
                viewModel.addAgent(name, role, connectionType, provider, email, apiKey, model, gatewayUrl)
                showAdd = false
            }
        )
    }
    editing?.let { agent ->
        AgentFormDialog(
            title = "Edit Agent",
            initialName = agent.name,
            initialRole = agent.role,
            initialConnectionType = agent.connectionType,
            initialProvider = agent.provider,
            initialEmail = agent.email,
            initialApiKey = agent.apiKey,
            initialModel = agent.model,
            initialGatewayUrl = agent.gatewayUrl,
            onDismiss = { editing = null },
            onSave = { name, role, connectionType, provider, email, apiKey, model, gatewayUrl ->
                viewModel.editAgent(agent, name, role, connectionType, provider, email, apiKey, model, gatewayUrl)
                editing = null
            }
        )
    }
    toDelete?.let { agent ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Hapus ${agent.name}?") },
            text = { Text("Agent ini akan dihapus dari kantor virtual. Pesan chat lama tetap tersimpan.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAgent(agent)
                    toDelete = null
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
fun AgentFormDialog(
    title: String,
    initialName: String = "",
    initialRole: String = "",
    initialConnectionType: String = "LOKAL",
    initialProvider: String = "GEMINI",
    initialEmail: String = "",
    initialApiKey: String = "",
    initialModel: String = "",
    initialGatewayUrl: String = "",
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var role by remember { mutableStateOf(initialRole) }
    var connectionType by remember { mutableStateOf(initialConnectionType) }
    var provider by remember { mutableStateOf(initialProvider) }
    var email by remember { mutableStateOf(initialEmail) }
    var apiKey by remember { mutableStateOf(initialApiKey) }
    var model by remember { mutableStateOf(initialModel) }
    var gatewayUrl by remember { mutableStateOf(initialGatewayUrl) }
    val isMusang = connectionType == "MUSANG"
    // v3: kalau MUSANG dan URL masih kosong, tampilkan default gateway.
    val gatewayFieldValue = if (isMusang && gatewayUrl.isBlank()) {
        LlmClient.DEFAULT_GATEWAY_URL
    } else {
        gatewayUrl
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nama agent") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = role, onValueChange = { role = it },
                    label = { Text("Peran (mis. Admin, Riset, Desain)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                // v2: cara agent terhubung ke AI — bisa dipilih per agent.
                Text("Cara koneksi ke AI", style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf(
                        "LOKAL" to "Lokal",
                        "EMAIL" to "Email",
                        "API" to "API",
                        "MUSANG" to "Musang"
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = connectionType == value,
                            onClick = { connectionType = value },
                            label = { Text(label) }
                        )
                    }
                }
                if (!isMusang) {
                    Text("Provider AI", style = MaterialTheme.typography.labelMedium)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        listOf(
                            "GEMINI" to "Gemini (Gratis)",
                            "GROQ" to "Groq (Gratis)",
                            "OPENROUTER" to "OpenRouter (Gratis)",
                            "OPENAI" to "OpenAI",
                            "CLAUDE" to "Claude",
                            "CUSTOM" to "Custom"
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = provider == value,
                                onClick = { provider = value },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                if (connectionType == "EMAIL") {
                    OutlinedTextField(
                        value = email, onValueChange = { email = it },
                        label = { Text("Email akun AI") }, singleLine = true,
                        placeholder = { Text("mis. agrotech092@gmail.com") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Buat API key pakai email ini di situs provider " +
                            "(Gemini: Google AI Studio), lalu tempel key-nya di bawah. " +
                            "Password email tidak pernah diminta.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (connectionType == "API" || connectionType == "EMAIL") {
                    OutlinedTextField(
                        value = apiKey, onValueChange = { apiKey = it },
                        label = { Text("API key — disimpan di HP saja") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (isMusang) {
                    OutlinedTextField(
                        value = gatewayFieldValue, onValueChange = { gatewayUrl = it },
                        label = { Text("URL gateway MusangAPI") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiKey, onValueChange = { apiKey = it },
                        label = { Text("API key gateway (m2a_...) — disimpan di HP saja") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Login satu per satu: pemilik akun login di muse.ai, " +
                            "impor sesi ke gateway (/admin), klik Tes. " +
                            "Password Muse tidak pernah diminta.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedTextField(
                    value = model, onValueChange = { model = it },
                    label = { Text("Model (opsional, kosong = default)") },
                    placeholder = {
                        Text(
                            if (provider == "CUSTOM") "nama model, atau base URL http://..."
                            else "kosong = default"
                        )
                    },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                if (connectionType == "LOKAL") {
                    Text(
                        "Mode Lokal: agent menjawab pakai simulasi di HP, belum pakai AI.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && role.isNotBlank(),
                onClick = {
                    val finalProvider = if (isMusang) "MUSANG" else provider
                    val finalGateway = if (isMusang) {
                        gatewayUrl.ifBlank { LlmClient.DEFAULT_GATEWAY_URL }
                    } else {
                        gatewayUrl
                    }
                    onSave(name, role, connectionType, finalProvider, email, apiKey, model, finalGateway)
                }
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun ChatScreen(viewModel: AppViewModel) {
    val messages by viewModel.messages.collectAsState()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            "Kolom chat antar agent — ketik perintah, sebut @nama agent untuk menugaskan orang tertentu.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { message ->
                val isBoss = message.agentId == null && message.senderName == "Bos"
                Card(
                    modifier = Modifier.fillMaxWidth(if (isBoss) 0.85f else 1f),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isBoss) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(message.senderName, style = MaterialTheme.typography.labelMedium)
                        Text(message.text)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Perintah untuk agent...") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            FloatingActionButton(onClick = {
                viewModel.sendCommand(input)
                input = ""
            }) {
                Icon(Icons.Default.Send, contentDescription = "Kirim")
            }
        }
    }
}

// ---------------------------------------------------------------------------
// v3 — Grup Chat Paralel (route "grup")
// ---------------------------------------------------------------------------

@Composable
fun GrupChatScreen(viewModel: AppViewModel) {
    val agents by viewModel.agents.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val workMode by viewModel.workMode.collectAsState()
    val batches by viewModel.batches.collectAsState()
    val onlineAgents = agents.filter { it.status == "ONLINE" }
    var input by remember { mutableStateOf("") }
    var selectedMember by remember { mutableStateOf("Semua anggota") }
    var batchTitle by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Grup chat 2 pr social", style = MaterialTheme.typography.headlineSmall)
        Text(
            "${agents.size}/20 anggota • ${onlineAgents.size} online",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        // Mode kerja grup.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            listOf("Paralel", "Tinjauan", "Estafet A2A").forEach { mode ->
                FilterChip(
                    selected = workMode == mode,
                    onClick = { viewModel.setWorkMode(mode) },
                    label = { Text(mode) }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        // Pemilih anggota.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            FilterChip(
                selected = selectedMember == "Semua anggota",
                onClick = { selectedMember = "Semua anggota" },
                label = { Text("Semua anggota") }
            )
            FilterChip(
                selected = selectedMember == "Otomatis",
                onClick = { selectedMember = "Otomatis" },
                label = { Text("Otomatis") }
            )
            onlineAgents.forEach { agent ->
                FilterChip(
                    selected = selectedMember == "@${agent.name}",
                    onClick = {
                        selectedMember = "@${agent.name}"
                        val rest = if (input.trimStart().startsWith("@")) {
                            input.trimStart().substringAfter(" ", "")
                        } else {
                            input.trim()
                        }
                        input = "@${agent.name} $rest"
                    },
                    label = { Text("@${agent.name}") }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        // Daftar pesan grup.
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { message ->
                val isBoss = message.agentId == null && message.senderName == "Bos"
                Card(
                    modifier = Modifier.fillMaxWidth(if (isBoss) 0.85f else 1f),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isBoss) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(message.senderName, style = MaterialTheme.typography.labelMedium)
                        Text(message.text)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        // Input perintah grup.
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Pesan grup. Gunakan @ untuk manggil agent...") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            FloatingActionButton(onClick = {
                viewModel.sendCommand(input)
                input = ""
                selectedMember = "Semua anggota"
            }) {
                Icon(Icons.Default.Send, contentDescription = "Kirim")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        // Baris batch.
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = batchTitle,
                onValueChange = { batchTitle = it },
                label = { Text("Judul batch (mis. Batch IG)") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = {
                viewModel.startBatch(batchTitle)
                batchTitle = ""
            }) {
                Text("Mulai Batch")
            }
        }
        if (batches.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Batch", style = MaterialTheme.typography.titleMedium)
            batches.forEach { batch ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            "Batch ${batch.number} — ${batch.title} • ${batch.status}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (batch.report.isNotBlank()) {
                            Text(batch.report, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// v3 — Dashboard Majelis (route "majelis")
// ---------------------------------------------------------------------------

@Composable
fun MajelisScreen(viewModel: AppViewModel) {
    val agents by viewModel.agents.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val decisions by viewModel.decisions.collectAsState()
    val nightMode by viewModel.nightMode.collectAsState()

    val onlineCount = agents.count { it.status == "ONLINE" }
    val waiting = decisions.count { it.status == "MENUNGGU" }
    val lastDecision = decisions.lastOrNull { it.status != "MENUNGGU" }
    // CEO: agent bernama "Muse" kalau ada, kalau tidak agent pertama.
    val ceo = agents.firstOrNull { it.name.equals("Muse", ignoreCase = true) } ?: agents.firstOrNull()
    val ceoMessageCount = if (ceo == null) 0 else messages.count { it.agentId == ceo.id }
    val sidangCount = sidangTitles(tasks).size
    val externalAgents = agents.filter { it.connectionType != "LOKAL" }
    var newDecision by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            // Bar Pemilik.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("PEMILIK • Bos", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Keputusan Terakhir: " +
                            (lastDecision?.let { "${it.title} — ${it.status}" } ?: "—"),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "MENUNGGU KEPUTUSAN $waiting",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        item {
            Button(onClick = { viewModel.toggleNightMode() }, modifier = Modifier.fillMaxWidth()) {
                Text("Mode Malam: " + if (nightMode) "Nyala" else "Mati")
            }
        }
        // Kartu CEO.
        if (ceo != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("${ceo.name} — CEO • ADMIN", style = MaterialTheme.typography.titleMedium)
                        Text("${ceo.role} • ${ceo.status}")
                        Text("$ceoMessageCount pesan")
                    }
                }
            }
        }
        item { Text("Pohon Agent", style = MaterialTheme.typography.titleMedium) }
        items(agents) { agent ->
            val agentTasks = tasks.filter { it.agentId == agent.id }
            val done = agentTasks.count { it.status == "DONE" }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(agent.name, style = MaterialTheme.typography.titleMedium)
                    Text("${agent.role} • ${agent.status}")
                    Text("Tugas: $done/${agentTasks.size} selesai")
                }
            }
        }
        // AI Eksternal.
        if (externalAgents.isNotEmpty()) {
            item { Text("AI Eksternal", style = MaterialTheme.typography.titleMedium) }
            items(externalAgents) { agent ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(agent.name, style = MaterialTheme.typography.titleMedium)
                        Text(agent.connectionLabel(), style = MaterialTheme.typography.bodySmall)
                        if (agent.connectionStatus == "GAGAL" && agent.lastError.isNotBlank()) {
                            Text(agent.lastError, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item {
            // Statistik.
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Statistik", style = MaterialTheme.typography.titleMedium)
                    Text("Anggota aktif $onlineCount/${agents.size}")
                    Text("Sidang hari ini $sidangCount")
                    Text("Total pesan ${messages.size}")
                }
            }
        }
        item { Text("Aktivitas", style = MaterialTheme.typography.titleMedium) }
        val recent = messages.takeLast(10).reversed()
        if (recent.isEmpty()) {
            item { Text("Belum ada aktivitas, Bos.") }
        } else {
            items(recent) { message ->
                Text(
                    "${message.senderName} → ${message.text}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        item { Text("Antrean Keputusan", style = MaterialTheme.typography.titleMedium) }
        if (decisions.isEmpty()) {
            item { Text("Belum ada keputusan yang menunggu, Bos.") }
        } else {
            items(decisions) { decision ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(decision.title, style = MaterialTheme.typography.titleSmall)
                        if (decision.status == "MENUNGGU") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { viewModel.resolveDecision(decision.id, true) }) {
                                    Text("Setuju")
                                }
                                Button(onClick = { viewModel.resolveDecision(decision.id, false) }) {
                                    Text("Tolak")
                                }
                            }
                        } else {
                            Text("Status: ${decision.status}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newDecision,
                    onValueChange = { newDecision = it },
                    label = { Text("Keputusan baru...") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = {
                    viewModel.addDecision(newDecision)
                    newDecision = ""
                }) {
                    Text("Tambah")
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// v3 — Ruangan 2.5D (route "ruangan")
// ---------------------------------------------------------------------------

private val agentCircleColors = listOf(
    Color(0xFF5B8DEF),
    Color(0xFF43A047),
    Color(0xFFFB8C00),
    Color(0xFF8E24AA),
    Color(0xFF00897B),
    Color(0xFFE53935),
    Color(0xFF3949AB),
    Color(0xFF6D4C41)
)

@Composable
fun RuanganScreen(viewModel: AppViewModel) {
    val agents by viewModel.agents.collectAsState()
    val tasks by viewModel.tasks.collectAsState()
    val onlineAgents = agents.filter { it.status == "ONLINE" }
    val sidang = sidangTitles(tasks)
    val sidangAgentIds = tasks
        .filter { it.status != "DONE" && it.title in sidang }
        .map { it.agentId }.toSet()
    val sidangAgents = onlineAgents.filter { it.id in sidangAgentIds }
    val biasaAgents = onlineAgents.filter { it.id !in sidangAgentIds }

    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var povAgentId by remember { mutableStateOf<Long?>(null) }
    var selectedAgent by remember { mutableStateOf<AgentEntity?>(null) }
    val povAgent = agents.firstOrNull { it.id == povAgentId }
    val textMeasurer = rememberTextMeasurer()
    val zoneFill = MaterialTheme.colorScheme.surfaceVariant
    val zoneBorder = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Ruangan Kantor", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Seret: geser · cubit: zoom · ketuk agent: profil. Ketuk banner POV buat keluar.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (povAgent != null) {
            Card(
                modifier = Modifier.fillMaxWidth().clickable { povAgentId = null },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Text(
                    "POV: ${povAgent.name} — ketuk banner untuk keluar",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                scale = 1f
                offset = Offset.Zero
            }) {
                Text("Reset view")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            // 5 zona denah (koordinat kanvas, px).
            val zones = listOf(
                "Meja Kerja" to Rect(w * 0.04f, h * 0.04f, w * 0.48f, h * 0.38f),
                "Meeting Kaca" to Rect(w * 0.52f, h * 0.04f, w * 0.96f, h * 0.38f),
                "Lounge" to Rect(w * 0.04f, h * 0.42f, w * 0.48f, h * 0.72f),
                "Game" to Rect(w * 0.52f, h * 0.42f, w * 0.96f, h * 0.72f),
                "Pantry Galon" to Rect(w * 0.30f, h * 0.76f, w * 0.70f, h * 0.96f)
            )
            val meetingRect = zones[1].second
            // Zona biasa (selain Meeting Kaca) buat agent yang tidak sidang.
            val biasaZones = listOf(zones[0], zones[2], zones[3], zones[4])
            // Posisi agent: (agent, titik tengah lingkaran, warna).
            val positions = buildList {
                // Agent sidang berkumpul di Meeting Kaca.
                sidangAgents.forEachIndexed { index, agent ->
                    val count = sidangAgents.size.coerceAtLeast(1)
                    val x = meetingRect.left + (index + 1) * meetingRect.width / (count + 1)
                    val y = meetingRect.center.y
                    add(Triple(agent, Offset(x, y), agentCircleColors[index % agentCircleColors.size]))
                }
                // Agent biasa dibagi rata ke 4 zona lain berdasarkan index.
                val grouped = biasaAgents.withIndex().groupBy { it.index % biasaZones.size }
                grouped.forEach { (zoneIndex, entries) ->
                    val rect = biasaZones[zoneIndex].second
                    entries.forEachIndexed { k, (globalIndex, agent) ->
                        val count = entries.size.coerceAtLeast(1)
                        val x = rect.left + (k + 1) * rect.width / (count + 1)
                        val y = rect.center.y
                        add(
                            Triple(
                                agent,
                                Offset(x, y),
                                agentCircleColors[globalIndex % agentCircleColors.size]
                            )
                        )
                    }
                }
            }
            Box(
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(0.5f, 2.5f)
                            offset += pan
                        }
                    }
                    .pointerInput(positions) {
                        detectTapGestures { tap ->
                            val inCanvas = (tap - offset) / scale
                            val hit = positions.minByOrNull { (_, center, _) ->
                                (center - inCanvas).getDistance()
                            }
                            if (hit != null && (hit.second - inCanvas).getDistance() < 70f) {
                                selectedAgent = hit.first
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Gambar zona.
                    zones.forEach { (label, rect) ->
                        drawRect(color = zoneFill, topLeft = rect.topLeft, size = rect.size)
                        drawRect(
                            color = zoneBorder, topLeft = rect.topLeft, size = rect.size,
                            style = Stroke(width = 2f)
                        )
                        val labelLayout = textMeasurer.measure(
                            text = label,
                            style = TextStyle(color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        )
                        drawText(
                            labelLayout,
                            topLeft = Offset(rect.left + 8f, rect.top + 8f)
                        )
                    }
                    // Balon sidang di Meeting Kaca.
                    if (sidang.isNotEmpty()) {
                        val sidangLayout = textMeasurer.measure(
                            text = "Sidang: ${sidang.first()}",
                            style = TextStyle(color = onSurface, fontSize = 13.sp)
                        )
                        drawText(
                            sidangLayout,
                            topLeft = Offset(meetingRect.left + 8f, meetingRect.top + 30f)
                        )
                    }
                    // Gambar agent: lingkaran + inisial + nama.
                    positions.forEach { (agent, center, color) ->
                        drawCircle(color = color, radius = 28f, center = center)
                        val initials = agent.name.take(2).uppercase()
                        val initialsLayout = textMeasurer.measure(
                            text = initials,
                            style = TextStyle(color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        )
                        drawText(
                            initialsLayout,
                            topLeft = Offset(
                                center.x - initialsLayout.size.width / 2f,
                                center.y - initialsLayout.size.height / 2f
                            )
                        )
                        val nameLayout = textMeasurer.measure(
                            text = agent.name,
                            style = TextStyle(color = onSurface, fontSize = 12.sp)
                        )
                        drawText(
                            nameLayout,
                            topLeft = Offset(
                                center.x - nameLayout.size.width / 2f,
                                center.y + 32f
                            )
                        )
                    }
                }
            }
        }
    }

    // Dialog profil agent yang diketuk di ruangan.
    selectedAgent?.let { agent ->
        AlertDialog(
            onDismissRequest = { selectedAgent = null },
            title = { Text(agent.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Peran: ${agent.role}")
                    Text("Status: ${agent.status}")
                    Text(agent.connectionLabel())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    povAgentId = agent.id
                    selectedAgent = null
                }) { Text("Lihat dari POV") }
            },
            dismissButton = {
                TextButton(onClick = { selectedAgent = null }) { Text("Tutup") }
            }
        )
    }
}
