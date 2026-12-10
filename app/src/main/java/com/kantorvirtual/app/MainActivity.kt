package com.kantorvirtual.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Login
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kantorvirtual.app.data.AgentEntity
import com.kantorvirtual.app.data.TaskEntity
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KantorVirtualApp(viewModel: AppViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: "dashboard"
    val agents by viewModel.agents.collectAsState()
    val busy by viewModel.busy.collectAsState()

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
                    selected = route == "chat",
                    onClick = { navController.navigate("chat") },
                    icon = { Icon(Icons.Default.Chat, contentDescription = null) },
                    label = { Text("Chat") }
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
            composable("chat") {
                ChatScreen(viewModel = viewModel)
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
            onSave = { name, role, connectionType, provider, email, apiKey, model ->
                viewModel.addAgent(name, role, connectionType, provider, email, apiKey, model)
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
            onDismiss = { editing = null },
            onSave = { name, role, connectionType, provider, email, apiKey, model ->
                viewModel.editAgent(agent, name, role, connectionType, provider, email, apiKey, model)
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
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var role by remember { mutableStateOf(initialRole) }
    var connectionType by remember { mutableStateOf(initialConnectionType) }
    var provider by remember { mutableStateOf(initialProvider) }
    var email by remember { mutableStateOf(initialEmail) }
    var apiKey by remember { mutableStateOf(initialApiKey) }
    var model by remember { mutableStateOf(initialModel) }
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
                    listOf("LOKAL" to "Lokal", "EMAIL" to "Email", "API" to "API").forEach { (value, label) ->
                        FilterChip(
                            selected = connectionType == value,
                            onClick = { connectionType = value },
                            label = { Text(label) }
                        )
                    }
                }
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
                onClick = { onSave(name, role, connectionType, provider, email, apiKey, model) }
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
