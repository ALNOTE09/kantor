// Kantor Virtual — versi browser (PC) v3.
// Logika sama dengan aplikasi Android: tambah/edit/hapus/keluar agent,
// refresh, dan chat antar agent yang mengubah perintah menjadi penugasan.
// v3: Grup Chat Paralel (mode Paralel/Tinjauan/Estafet A2A, batch,
// cek "aman?"), Dashboard Majelis (antrean keputusan, pohon agent,
// AI eksternal, statistik, feed aktivitas, mode Malam), dan Ruangan
// 2.5D dengan avatar + sidang + POV. Data tersimpan di localStorage.
// Semua status dihitung dari data (tasks/messages/batches), bukan dikarang.
const KEY = "kantor-virtual-v3";
const OLD_KEY = "kantor-virtual-v1";
const GATEWAY_DEFAULT = "http://127.0.0.1:18610";

function withDefaults(s) {
  if (!Array.isArray(s.agents)) s.agents = [];
  if (!Array.isArray(s.tasks)) s.tasks = [];
  if (!Array.isArray(s.messages)) s.messages = [];
  if (!Array.isArray(s.groupMessages)) s.groupMessages = [{ sender: "Sistem", text: "Grup chat v3, Bos. Pilih mode kerja di atas, sebut @nama agent, atau ketik aman? buat cek status." }];
  if (typeof s.nextId !== "number") s.nextId = 4;
  if (typeof s.workMode !== "string") s.workMode = "Paralel";
  if (typeof s.nightMode !== "boolean") s.nightMode = false;
  if (!Array.isArray(s.decisions)) s.decisions = [];
  if (!Array.isArray(s.batches)) s.batches = [];
  if (typeof s.groupMember !== "string") s.groupMember = "SEMUA";
  if (typeof s.gatewayUrl !== "string" || !s.gatewayUrl) s.gatewayUrl = GATEWAY_DEFAULT;
  if (typeof s.povId !== "number" && s.povId !== null) s.povId = null;
  return s;
}

function loadState() {
  const raw = localStorage.getItem(KEY);
  if (raw) return withDefaults(JSON.parse(raw));
  const old = localStorage.getItem(OLD_KEY);
  if (old) {
    // Migrasi v1 -> v3: bawa agents/tasks/messages, tambah field baru.
    const migrated = withDefaults(JSON.parse(old));
    localStorage.setItem(KEY, JSON.stringify(migrated));
    return migrated;
  }
  return withDefaults({
    agents: [
      { id: 1, name: "Rani", role: "Admin", status: "ONLINE", connectionType: "LOKAL", provider: "GEMINI", email: "" },
      { id: 2, name: "Budi", role: "Riset", status: "ONLINE", connectionType: "LOKAL", provider: "GEMINI", email: "" },
      { id: 3, name: "Sinta", role: "Desain", status: "ONLINE", connectionType: "LOKAL", provider: "GEMINI", email: "" },
    ],
    tasks: [],
    messages: [{ sender: "Sistem", text: "Selamat datang di Kantor Virtual, Bos. Ketik perintah di bawah, sebut @nama agent kalau mau menugaskan orang tertentu." }],
    nextId: 4,
  });
}

let state = loadState();
const save = () => localStorage.setItem(KEY, JSON.stringify(state));
const $ = (id) => document.getElementById(id);
const esc = (s) => String(s == null ? "" : s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const onlineAgents = () => state.agents.filter((a) => a.status === "ONLINE");
// CEO = agent bernama "Muse" kalau ada, kalau tidak agent pertama.
const ceoAgent = () => state.agents.find((a) => a.name.toLowerCase() === "muse") || state.agents[0] || null;
// Pengirim ringkasan "aman?": Muse kalau ada, kalau tidak agent online pertama, kalau tidak ada yang online: "Sistem".
const statusReporter = () => {
  const muse = state.agents.find((a) => a.name.toLowerCase() === "muse" && a.status === "ONLINE");
  if (muse) return muse.name;
  const first = onlineAgents()[0];
  return first ? first.name : "Sistem";
};

const VIEWS = ["dashboard", "agents", "chat", "group", "majelis", "ruangan"];
function show(view) {
  VIEWS.forEach((v) => {
    $("view-" + v).hidden = v !== view;
    $("tab-" + v).classList.toggle("active", v === view);
  });
}
VIEWS.forEach((v) =>
  $("tab-" + v).addEventListener("click", () => show(v)));

$("refresh").addEventListener("click", () => {
  $("sync").textContent = "Terakhir disinkron: " + new Date().toLocaleString("id-ID");
  render();
});

// ---------- Grup Chat ----------

function resolveAssignee(text) {
  const online = onlineAgents();
  if (!online.length) return null;
  const lower = text.toLowerCase();
  const mentioned = online.find((a) => lower.includes("@" + a.name.toLowerCase()));
  if (mentioned) return mentioned;
  if (state.groupMember && state.groupMember.startsWith("@")) {
    const picked = online.find((a) => a.name === state.groupMember.slice(1));
    if (picked) return picked;
  }
  // Otomatis / Semua anggota: agent pertama yang cocok/online pertama.
  return online.find((a) => lower.includes(a.name.toLowerCase()))
    || online.find((a) => lower.includes(a.role.toLowerCase()))
    || online[0];
}

function amanSummary() {
  const online = onlineAgents();
  const todo = state.tasks.filter((t) => !t.done).length;
  const done = state.tasks.filter((t) => t.done).length;
  const lastBatch = state.batches[state.batches.length - 1];
  const failed = state.agents.filter((a) => a.connectionStatus === "GAGAL");
  const lines = [
    `Status kantor, Bos: ${online.length} dari ${state.agents.length} agent online.`,
    `Tugas: ${todo} TODO, ${done} DONE.`,
    lastBatch
      ? `Batch terakhir: Batch ${lastBatch.number} — ${lastBatch.title} (${lastBatch.status})${lastBatch.report ? " — " + lastBatch.report : ""}`
      : "Belum ada batch.",
  ];
  if (failed.length) {
    lines.push("Koneksi GAGAL: " + failed.map((a) => `${a.name}${a.connectionError ? " (" + a.connectionError + ")" : ""}`).join(", ") + ".");
  } else {
    lines.push("Tidak ada agent yang koneksinya gagal.");
  }
  if (!state.agents.length) lines.push("Belum ada agent sama sekali.");
  if (!state.tasks.length && !state.batches.length) lines.push("Belum ada data tugas/batch — jadi ini yang bisa saya laporkan dari data yang ada.");
  return lines.join("<br>");
}

function groupSend(text) {
  state.groupMessages.push({ sender: "Bos", text });
  const online = onlineAgents();
  if (text.trim() === "aman?") {
    state.groupMessages.push({ sender: statusReporter(), text: amanSummary() });
    return;
  }
  if (!online.length) {
    state.groupMessages.push({ sender: "Sistem", text: "Tidak ada agent yang online, Bos. Tidak ada yang bisa mengerjakan perintah ini." });
    return;
  }
  const assignee = resolveAssignee(text);
  const others = online.filter((a) => a.id !== assignee.id);
  const mode = state.workMode;
  if (mode === "Tinjauan") {
    state.tasks.push({ id: state.nextId++, agentId: assignee.id, title: text.slice(0, 120), done: false });
    state.groupMessages.push({ sender: assignee.name, text: `Siap, Bos. "${text}" sudah saya catat jadi tugas saya, saya kerjakan sekarang.` });
    if (others.length) {
      state.groupMessages.push({ sender: others[0].name, text: `Saya tinjau hasil ${assignee.name}: arahnya sudah benar, saya koreksi sedikit di bagian teknis sebelum dikirim ke Bos.` });
    }
  } else if (mode === "Estafet A2A") {
    const chain = [assignee, ...others].slice(0, 3);
    state.tasks.push({ id: state.nextId++, agentId: assignee.id, title: text.slice(0, 120), done: false });
    chain.forEach((a, i) => {
      if (i === 0) {
        state.groupMessages.push({ sender: a.name, text: `Saya terima tugas "${text}", saya kerjakan bagian pertama lalu saya oper ke ${chain[1] ? chain[1].name : "Bos"}.` });
      } else if (i < chain.length - 1) {
        state.groupMessages.push({ sender: a.name, text: `Terima estafet dari ${chain[i - 1].name}, saya lanjutkan bagian berikutnya lalu saya oper ke ${chain[i + 1].name}.` });
      } else {
        state.groupMessages.push({ sender: a.name, text: `Terima estafet dari ${chain[i - 1].name}, saya selesaikan bagian terakhir. Hasilnya saya serahkan ke Bos.` });
      }
    });
  } else {
    // Paralel (default): assignee + max 2 agent lain menimpali.
    state.tasks.push({ id: state.nextId++, agentId: assignee.id, title: text.slice(0, 120), done: false });
    state.groupMessages.push({ sender: assignee.name, text: `Siap, Bos. "${text}" sudah saya catat jadi tugas saya, saya kerjakan sekarang.` });
    others.slice(0, 2).forEach((a) =>
      state.groupMessages.push({ sender: a.name, text: `Siap bantu, Bos. Saya standby kalau ${assignee.name} butuh tangan tambahan.` }));
  }
}

function startBatch(title) {
  const number = state.batches.length + 1;
  const workers = onlineAgents().slice(0, 3);
  const batch = { number, title, status: "JALAN", report: "" };
  state.batches.push(batch);
  state.groupMessages.push({ sender: "Sistem", text: `Batch ${number} — "${title}" mulai jalan dengan ${workers.length} agent (${workers.map((a) => a.name).join(", ") || "tidak ada agent online"}).` });
  if (!workers.length) {
    batch.status = "SELESAI";
    batch.report = `Laporan Batch ${number} — ${title}: tidak ada agent online, batch tidak jalan.`;
    state.groupMessages.push({ sender: "Sistem", text: batch.report });
    return;
  }
  workers.forEach((a) => {
    state.tasks.push({ id: state.nextId++, agentId: a.id, title, done: true });
  });
  batch.status = "SELESAI";
  batch.report = `Laporan Batch ${number} — ${title}: ${workers.length}/${workers.length} tugas selesai (simulasi lokal) oleh ${workers.map((a) => a.name).join(", ")}.`;
  state.groupMessages.push({ sender: "Sistem", text: batch.report });
}

// ---------- Sidang (dari ledger tugas) ----------

// Judul tugas yang dikerjakan 2+ agent dan belum selesai.
function sidangGroups() {
  const byTitle = {};
  state.tasks.filter((t) => !t.done).forEach((t) => {
    (byTitle[t.title] = byTitle[t.title] || new Set()).add(t.agentId);
  });
  const out = {};
  Object.keys(byTitle).forEach((title) => {
    if (byTitle[title].size >= 2) {
      byTitle[title].forEach((id) => { out[id] = title; });
    }
  });
  return out;
}

// ---------- Render ----------

function render() {
  document.body.classList.toggle("night", !!state.nightMode);
  const online = onlineAgents();
  $("summary").textContent = `${online.length} dari ${state.agents.length} agent sedang online.`;
  $("tasks").innerHTML = state.tasks.length
    ? state.tasks.map((t) => {
        const a = state.agents.find((x) => x.id === t.agentId);
        return `<li><label><input type="checkbox" data-task="${t.id}" ${t.done ? "checked" : ""}>
          <span class="${t.done ? "done" : ""}">${esc(t.title)} — ${a ? esc(a.name) : "?"}</span></label></li>`;
      }).join("")
    : "<li>Belum ada tugas. Kirim perintah di Chat.</li>";
  $("tasks").querySelectorAll("[data-task]").forEach((cb) =>
    cb.addEventListener("change", () => {
      state.tasks.find((t) => t.id === +cb.dataset.task).done = cb.checked;
      save(); render();
    }));

  // Daftar agent + tautan Admin Gateway.
  $("gateway-url").value = state.gatewayUrl;
  $("gateway-admin").href = state.gatewayUrl.replace(/\/$/, "") + "/admin";
  $("agents").innerHTML = state.agents.map((a) => `<li>
    <strong>${esc(a.name)}</strong> — ${esc(a.role)} • ${a.status}<br>
    <small>Koneksi: ${a.connectionType || "LOKAL"} • ${a.connectionType === "EMAIL" && a.email ? esc(a.email) : (a.provider || "GEMINI")}${a.connectionType === "MUSANG" && a.gatewayUrl ? " • " + esc(a.gatewayUrl) : ""} • ${a.connectionStatus || "BELUM_DICEK"}${a.connectionStatus === "GAGAL" && a.connectionError ? " — " + esc(a.connectionError) : ""}</small><br>
    <button data-open="${a.id}">Buka</button>
    <button data-edit="${a.id}">Edit</button>
    <button data-del="${a.id}">Hapus</button>
    <button data-out="${a.id}">${a.status === "ONLINE" ? "Keluar" : "Masuk lagi"}</button>
  </li>`).join("");
  $("agents").querySelectorAll("[data-open]").forEach((b) =>
    b.addEventListener("click", () => show("chat")));
  $("agents").querySelectorAll("[data-edit]").forEach((b) =>
    b.addEventListener("click", () => {
      const a = state.agents.find((x) => x.id === +b.dataset.edit);
      const name = prompt("Nama agent:", a.name); if (name === null) return;
      const role = prompt("Peran agent:", a.role); if (role === null) return;
      const conn = prompt("Cara koneksi ke AI (LOKAL / EMAIL / API / MUSANG):", a.connectionType || "LOKAL");
      if (conn !== null && ["LOKAL", "EMAIL", "API", "MUSANG"].includes(conn.trim().toUpperCase())) a.connectionType = conn.trim().toUpperCase();
      const email = prompt("Email akun AI (khusus mode Email):", a.email || "");
      if (email !== null) a.email = email.trim();
      if (a.connectionType === "MUSANG") {
        const gw = prompt("URL gateway MusangAPI:", a.gatewayUrl || state.gatewayUrl);
        if (gw !== null && gw.trim()) a.gatewayUrl = gw.trim();
      }
      a.name = name.trim() || a.name; a.role = role.trim() || a.role;
      save(); render();
    }));
  $("agents").querySelectorAll("[data-del]").forEach((b) =>
    b.addEventListener("click", () => {
      if (!confirm("Hapus agent ini?")) return;
      state.agents = state.agents.filter((x) => x.id !== +b.dataset.del);
      save(); render();
    }));
  $("agents").querySelectorAll("[data-out]").forEach((b) =>
    b.addEventListener("click", () => {
      const a = state.agents.find((x) => x.id === +b.dataset.out);
      a.status = a.status === "ONLINE" ? "OFFLINE" : "ONLINE";
      state.messages.push({ sender: "Sistem", text: `${a.name} ${a.status === "ONLINE" ? "masuk lagi (online)" : "sudah keluar (offline)"}.` });
      save(); render();
    }));
  $("messages").innerHTML = state.messages.map((m) =>
    `<div class="${m.sender === "Bos" ? "boss" : ""}"><strong>${esc(m.sender)}:</strong> ${m.text}</div>`).join("");
  $("messages").scrollTop = $("messages").scrollHeight;

  renderGroup();
  renderMajelis();
  renderRoom();
}

function renderGroup() {
  // Chip mode kerja.
  document.querySelectorAll("#mode-chips .mode-chip").forEach((chip) => {
    chip.classList.toggle("active", chip.dataset.mode === state.workMode);
  });
  // Pemilih anggota: Semua / Otomatis / @nama.
  const sel = $("group-member");
  const current = state.groupMember;
  sel.innerHTML = `<option value="SEMUA">Semua anggota</option><option value="OTOMATIS">Otomatis</option>`
    + state.agents.map((a) => `<option value="@${esc(a.name)}">@${esc(a.name)}</option>`).join("");
  sel.value = state.agents.some((a) => "@" + a.name === current) || current === "SEMUA" || current === "OTOMATIS" ? current : "SEMUA";
  $("group-messages").innerHTML = state.groupMessages.map((m) =>
    `<div class="${m.sender === "Bos" ? "boss" : ""}"><strong>${esc(m.sender)}:</strong> ${m.text}</div>`).join("");
  $("group-messages").scrollTop = $("group-messages").scrollHeight;
  $("batches").innerHTML = state.batches.length
    ? state.batches.map((b) => `<li><strong>Batch ${b.number} — ${esc(b.title)}</strong> • ${b.status}<br><small>${esc(b.report || "Belum ada laporan.")}</small></li>`).join("")
    : "<li>Belum ada batch. Mulai batch pertama di atas, Bos.</li>";
}

function renderMajelis() {
  const online = onlineAgents();
  const pending = state.decisions.filter((d) => d.status === "MENUNGGU");
  const lastDecided = [...state.decisions].reverse().find((d) => d.status !== "MENUNGGU");
  $("owner-bar").innerHTML = `<strong>PEMILIK · Bos</strong> &nbsp; KEPUTUSAN TERAKHIR: ${lastDecided ? esc(lastDecided.title) + " — " + lastDecided.status : "Belum ada keputusan"} &nbsp; <span class="waiting">MENUNGGU KEPUTUSAN ${pending.length}</span>`;
  const ceo = ceoAgent();
  if (ceo) {
    const ceoMsgs = state.messages.filter((m) => m.sender === ceo.name).length
      + state.groupMessages.filter((m) => m.sender === ceo.name).length;
    $("ceo-card").innerHTML = `<strong>${esc(ceo.name)} — CEO · ADMIN</strong><br><small>${esc(ceo.role)} • ${ceo.status} • ${ceoMsgs} pesan</small>`;
  } else {
    $("ceo-card").innerHTML = "Belum ada agent — belum ada CEO.";
  }
  $("decisions").innerHTML = state.decisions.length
    ? state.decisions.map((d) => `<li><strong>${esc(d.title)}</strong> • ${d.status}
        ${d.status === "MENUNGGU" ? `<br><button data-approve="${d.id}">Setuju</button> <button data-reject="${d.id}">Tolak</button>` : ""}</li>`).join("")
    : "<li>Belum ada keputusan yang diajukan.</li>";
  $("decisions").querySelectorAll("[data-approve]").forEach((b) =>
    b.addEventListener("click", () => decide(+b.dataset.approve, "DISETUJUI")));
  $("decisions").querySelectorAll("[data-reject]").forEach((b) =>
    b.addEventListener("click", () => decide(+b.dataset.reject, "DITOLAK")));

  // Pohon agent: nama, peran, status, counter tugas done/total dari data.
  $("tree").innerHTML = state.agents.map((a) => {
    const mine = state.tasks.filter((t) => t.agentId === a.id);
    const done = mine.filter((t) => t.done).length;
    return `<li><strong>${esc(a.name)}</strong> — ${esc(a.role)} • ${a.status} • tugas ${done}/${mine.length}</li>`;
  }).join("") || "<li>Belum ada agent.</li>";

  // AI eksternal: agent non-LOKAL — status koneksi + jatah apa adanya.
  const external = state.agents.filter((a) => (a.connectionType || "LOKAL") !== "LOKAL");
  $("external").innerHTML = external.length
    ? external.map((a) => `<li><strong>${esc(a.name)}</strong> — ${esc(a.provider || "")} • ${a.connectionStatus || "BELUM_DICEK"}${a.connectionStatus === "GAGAL" && a.connectionError ? " — " + esc(a.connectionError) : ""}<br><small>Jatah: ${esc(a.quota || "tidak ada data jatah")}${a.connectionType === "MUSANG" && a.gatewayUrl ? " • Gateway: " + esc(a.gatewayUrl) : ""}</small></li>`).join("")
    : "<li>Belum ada agent AI eksternal.</li>";

  // Statistik — semuanya dari data.
  const sidangCount = Object.keys(sidangGroups()).length
    ? new Set(Object.values(sidangGroups())).size : 0;
  const totalMsgs = state.messages.length + state.groupMessages.length;
  $("stats").textContent = `ANGGOTA AKTIF ${online.length}/${state.agents.length} • SIDANG HARI INI ${sidangCount} • TOTAL PESAN ${totalMsgs} • KONTES TERPANTAU —`;

  // Feed aktivitas: pesan-pesan terakhir (chat + grup).
  const all = [
    ...state.messages.map((m) => ({ ...m, from: "Chat" })),
    ...state.groupMessages.map((m) => ({ ...m, from: "Grup" })),
  ].slice(-10).reverse();
  $("activity").innerHTML = all.length
    ? all.map((m) => `<li><strong>${esc(m.sender)}</strong> (${m.from}): ${m.text.length > 90 ? esc(m.text.slice(0, 90)) + "…" : esc(m.text)}</li>`).join("")
    : "<li>Belum ada aktivitas.</li>";
  $("night-toggle").textContent = state.nightMode ? "☀️ Mode Siang" : "🌙 Mode Malam";
}

function decide(id, status) {
  const d = state.decisions.find((x) => x.id === id);
  if (!d) return;
  d.status = status;
  state.messages.push({ sender: "Sistem", text: `Keputusan "${d.title}" ${status === "DISETUJUI" ? "DISETUJUI" : "DITOLAK"} oleh Bos.` });
  save(); render();
}

const ZONES = {
  "Meja Kerja": { x: 4, y: 6 },
  "Meeting Kaca": { x: 52, y: 6 },
  "Lounge": { x: 4, y: 50 },
  "Game": { x: 36, y: 50 },
  "Pantry Galon": { x: 68, y: 50 },
};
const WORK_ZONES = ["Meja Kerja", "Lounge", "Game", "Pantry Galon"];

function renderRoom() {
  const online = onlineAgents();
  const sidang = sidangGroups();
  const pov = state.agents.find((a) => a.id === state.povId);
  const banner = $("pov-banner");
  if (pov) {
    banner.hidden = false;
    banner.innerHTML = `POV: ${esc(pov.name)} &nbsp;<button id="pov-exit" type="button">Keluar dari POV</button>`;
    $("pov-exit").addEventListener("click", () => { state.povId = null; save(); render(); });
  } else {
    banner.hidden = true;
    banner.innerHTML = "";
  }
  // Penempatan: agent yang sidang ke Meeting Kaca, sisanya disebar ke zona lain.
  const placed = {};
  const zoneCount = {};
  online.forEach((a, i) => {
    const zone = sidang[a.id] ? "Meeting Kaca" : WORK_ZONES[i % WORK_ZONES.length];
    zoneCount[zone] = (zoneCount[zone] || 0);
    const k = zoneCount[zone]++;
    const z = ZONES[zone];
    placed[a.id] = {
      zone,
      left: z.x + 6 + (k % 3) * 22,
      top: z.y + 34 + Math.floor(k / 3) * 20,
    };
  });
  $("avatars").innerHTML = online.map((a) => {
    const p = placed[a.id];
    const initials = a.name.slice(0, 2).toUpperCase();
    const bubble = sidang[a.id] ? `<span class="bubble">Sedang sidang: ${esc(sidang[a.id])}</span>` : "";
    return `<button type="button" class="avatar${state.povId === a.id ? " pov" : ""}" data-avatar="${a.id}" style="left:${p.left}%;top:${p.top}%">${esc(initials)}<span class="avatar-name">${esc(a.name)}</span>${bubble}</button>`;
  }).join("");
  $("avatars").querySelectorAll("[data-avatar]").forEach((b) =>
    b.addEventListener("click", () => showProfile(+b.dataset.avatar)));
}

function showProfile(id) {
  const a = state.agents.find((x) => x.id === id);
  if (!a) return;
  const mine = state.tasks.filter((t) => t.agentId === a.id);
  const done = mine.filter((t) => t.done).length;
  const prof = $("profile");
  prof.hidden = false;
  prof.innerHTML = `<strong>${esc(a.name)}</strong> — ${esc(a.role)} • ${a.status}<br>
    <small>Koneksi: ${a.connectionType || "LOKAL"} • ${esc(a.provider || "")}${a.connectionType === "MUSANG" && a.gatewayUrl ? " • " + esc(a.gatewayUrl) : ""} • ${a.connectionStatus || "BELUM_DICEK"}</small><br>
    <small>Tugas: ${done}/${mine.length} selesai.</small><br>
    <button id="pov-btn" type="button">Lihat dari POV</button>
    <button id="profile-close" type="button">Tutup</button>`;
  $("pov-btn").addEventListener("click", () => { state.povId = a.id; save(); render(); });
  $("profile-close").addEventListener("click", () => { prof.hidden = true; });
}

// ---------- Form ----------

$("add-agent").addEventListener("submit", (e) => {
  e.preventDefault();
  const conn = $("agent-conn").value;
  const gwUrl = $("agent-gateway-url").value.trim() || GATEWAY_DEFAULT;
  if (conn === "MUSANG") state.gatewayUrl = gwUrl;
  state.agents.push({
    id: state.nextId++, name: $("agent-name").value.trim(), role: $("agent-role").value.trim(),
    status: "ONLINE", connectionType: conn, provider: $("agent-provider").value,
    email: $("agent-email").value.trim(), connectionStatus: "BELUM_DICEK",
    gatewayUrl: conn === "MUSANG" ? gwUrl : "",
    gatewayKey: conn === "MUSANG" ? $("agent-gateway-key").value.trim() : "",
  });
  $("agent-name").value = ""; $("agent-role").value = ""; $("agent-email").value = ""; $("agent-gateway-key").value = "";
  save(); render();
});

$("gateway-url").addEventListener("change", () => {
  state.gatewayUrl = $("gateway-url").value.trim() || GATEWAY_DEFAULT;
  save(); render();
});

$("chat-form").addEventListener("submit", (e) => {
  e.preventDefault();
  const text = $("chat-input").value.trim();
  if (!text) return;
  $("chat-input").value = "";
  state.messages.push({ sender: "Bos", text });
  const online = onlineAgents();
  if (online.length) {
    const lower = text.toLowerCase();
    const assignee = online.find((a) => lower.includes("@" + a.name.toLowerCase()))
      || online.find((a) => lower.includes(a.name.toLowerCase()))
      || online.find((a) => lower.includes(a.role.toLowerCase()))
      || online[0];
    state.tasks.push({ id: state.nextId++, agentId: assignee.id, title: text.slice(0, 120), done: false });
    state.messages.push({ sender: assignee.name, text: `Siap, Bos. "${text}" sudah saya catat jadi tugas saya, saya kerjakan sekarang.` });
    online.filter((a) => a.id !== assignee.id).slice(0, 2).forEach((a) =>
      state.messages.push({ sender: a.name, text: `Siap bantu, Bos. Saya standby kalau ${assignee.name} butuh tangan tambahan.` }));
  }
  save(); render();
});

$("group-form").addEventListener("submit", (e) => {
  e.preventDefault();
  const text = $("group-input").value.trim();
  if (!text) return;
  $("group-input").value = "";
  groupSend(text);
  save(); render();
});

document.querySelectorAll("#mode-chips .mode-chip").forEach((chip) =>
  chip.addEventListener("click", () => {
    state.workMode = chip.dataset.mode;
    save(); render();
  }));

$("group-member").addEventListener("change", () => {
  state.groupMember = $("group-member").value;
  save(); render();
});

$("batch-form").addEventListener("submit", (e) => {
  e.preventDefault();
  const title = $("batch-title").value.trim();
  if (!title) return;
  $("batch-title").value = "";
  startBatch(title);
  save(); render();
});

$("decision-form").addEventListener("submit", (e) => {
  e.preventDefault();
  const title = $("decision-title").value.trim();
  if (!title) return;
  $("decision-title").value = "";
  state.decisions.push({ id: state.nextId++, title, status: "MENUNGGU" });
  save(); render();
});

$("night-toggle").addEventListener("click", () => {
  state.nightMode = !state.nightMode;
  save(); render();
});

render();
