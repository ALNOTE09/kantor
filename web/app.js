// Kantor Virtual — versi browser (PC). Logika sama dengan aplikasi Android:
// tambah/edit/hapus/keluar agent, refresh, dan chat antar agent yang
// mengubah perintah menjadi penugasan. Data tersimpan di localStorage.
const KEY = "kantor-virtual-v1";
let state = JSON.parse(localStorage.getItem(KEY) || "null") || {
  agents: [
    { id: 1, name: "Rani", role: "Admin", status: "ONLINE", connectionType: "LOKAL", provider: "GEMINI", email: "" },
    { id: 2, name: "Budi", role: "Riset", status: "ONLINE", connectionType: "LOKAL", provider: "GEMINI", email: "" },
    { id: 3, name: "Sinta", role: "Desain", status: "ONLINE", connectionType: "LOKAL", provider: "GEMINI", email: "" },
  ],
  tasks: [],
  messages: [{ sender: "Sistem", text: "Selamat datang di Kantor Virtual, Bos. Ketik perintah di bawah, sebut @nama agent kalau mau menugaskan orang tertentu." }],
  nextId: 4,
};
const save = () => localStorage.setItem(KEY, JSON.stringify(state));
const $ = (id) => document.getElementById(id);

function show(view) {
  ["dashboard", "agents", "chat"].forEach((v) => {
    $("view-" + v).hidden = v !== view;
    $("tab-" + v).classList.toggle("active", v === view);
  });
}
["dashboard", "agents", "chat"].forEach((v) =>
  $("tab-" + v).addEventListener("click", () => show(v)));

$("refresh").addEventListener("click", () => {
  $("sync").textContent = "Terakhir disinkron: " + new Date().toLocaleString("id-ID");
  render();
});

function render() {
  const online = state.agents.filter((a) => a.status === "ONLINE");
  $("summary").textContent = `${online.length} dari ${state.agents.length} agent sedang online.`;
  $("tasks").innerHTML = state.tasks.length
    ? state.tasks.map((t) => {
        const a = state.agents.find((x) => x.id === t.agentId);
        return `<li><label><input type="checkbox" data-task="${t.id}" ${t.done ? "checked" : ""}>
          <span class="${t.done ? "done" : ""}">${t.title} — ${a ? a.name : "?"}</span></label></li>`;
      }).join("")
    : "<li>Belum ada tugas. Kirim perintah di Chat.</li>";
  $("tasks").querySelectorAll("[data-task]").forEach((cb) =>
    cb.addEventListener("change", () => {
      state.tasks.find((t) => t.id === +cb.dataset.task).done = cb.checked;
      save(); render();
    }));
  $("agents").innerHTML = state.agents.map((a) => `<li>
    <strong>${a.name}</strong> — ${a.role} • ${a.status}<br>
    <small>Koneksi: ${a.connectionType || "LOKAL"} • ${a.connectionType === "EMAIL" && a.email ? a.email : (a.provider || "GEMINI")} • ${a.connectionStatus || "BELUM_DICEK"}</small><br>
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
      const conn = prompt("Cara koneksi ke AI (LOKAL / EMAIL / API):", a.connectionType || "LOKAL");
      if (conn !== null && ["LOKAL", "EMAIL", "API"].includes(conn.trim().toUpperCase())) a.connectionType = conn.trim().toUpperCase();
      const email = prompt("Email akun AI (khusus mode Email):", a.email || "");
      if (email !== null) a.email = email.trim();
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
    `<div class="${m.sender === "Bos" ? "boss" : ""}"><strong>${m.sender}:</strong> ${m.text}</div>`).join("");
  $("messages").scrollTop = $("messages").scrollHeight;
}

$("add-agent").addEventListener("submit", (e) => {
  e.preventDefault();
  state.agents.push({
    id: state.nextId++, name: $("agent-name").value.trim(), role: $("agent-role").value.trim(),
    status: "ONLINE", connectionType: $("agent-conn").value, provider: $("agent-provider").value,
    email: $("agent-email").value.trim(), connectionStatus: "BELUM_DICEK",
  });
  $("agent-name").value = ""; $("agent-role").value = ""; $("agent-email").value = "";
  save(); render();
});

$("chat-form").addEventListener("submit", (e) => {
  e.preventDefault();
  const text = $("chat-input").value.trim();
  if (!text) return;
  $("chat-input").value = "";
  state.messages.push({ sender: "Bos", text });
  const online = state.agents.filter((a) => a.status === "ONLINE");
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

render();
