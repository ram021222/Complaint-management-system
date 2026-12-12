const API = "";
const state = { token: localStorage.getItem("cms_token"), user: JSON.parse(localStorage.getItem("cms_user") || "null") };

const $ = (id) => document.getElementById(id);

async function api(path, options = {}) {
  const headers = { "Content-Type": "application/json", ...(options.headers || {}) };
  if (state.token) headers.Authorization = `Bearer ${state.token}`;
  const response = await fetch(API + path, { ...options, headers });
  const text = await response.text();
  const data = text ? JSON.parse(text) : null;
  if (!response.ok) throw new Error(data?.message || data?.detail || `Request failed (${response.status})`);
  return data;
}

function showAuth() {
  $("auth-view").classList.remove("hidden");
  $("dashboard-view").classList.add("hidden");
  $("auth-buttons").classList.remove("hidden");
  $("user-actions").classList.add("hidden");
}

function showDashboard() {
  $("auth-view").classList.add("hidden");
  $("dashboard-view").classList.remove("hidden");
  $("auth-buttons").classList.add("hidden");
  $("user-actions").classList.remove("hidden");
  $("welcome").textContent = `${state.user.name} (${state.user.role})`;
  if (state.user.role === "SUPPORT") loadSupport(); else loadUser();
}

function setTab(tab) {
  $("login-form").classList.toggle("hidden", tab !== "login");
  $("register-form").classList.toggle("hidden", tab !== "register");
  $("login-tab").classList.toggle("active", tab === "login");
  $("register-tab").classList.toggle("active", tab === "register");
  $("auth-error").textContent = "";
}

async function authenticate(path, body) {
  try {
    const result = await api(path, { method: "POST", body: JSON.stringify(body) });
    state.token = result.token;
    state.user = result;
    localStorage.setItem("cms_token", result.token);
    localStorage.setItem("cms_user", JSON.stringify(result));
    showDashboard();
  } catch (error) {
    $("auth-error").textContent = error.message;
  }
}

function logout() {
  state.token = null;
  state.user = null;
  localStorage.removeItem("cms_token");
  localStorage.removeItem("cms_user");
  showAuth();
}

async function loadUser() {
  $("complaint-form-card").classList.remove("hidden");
  try {
    const complaints = await api("/api/complaints/my");
    renderUserComplaints(complaints);
  } catch (error) { $("user-list").innerHTML = `<p class="error">${error.message}</p>`; }
}

async function loadSupport() {
  $("complaint-form-card").classList.add("hidden");
  try {
    const complaints = await api("/api/complaints");
    renderSupportComplaints(complaints);
  } catch (error) { $("support-list").innerHTML = `<p class="error">${error.message}</p>`; }
}

function complaintCard(c, support) {
  const date = c.createdAt ? new Date(c.createdAt).toLocaleString() : "";
  let action = "";
  if (support) {
    action = `<div class="actions">
      <select id="status-${c.id}">
        ${["OPEN","IN_PROGRESS","RESOLVED","CLOSED","REOPENED"].map(s => `<option ${c.status === s ? "selected" : ""}>${s}</option>`).join("")}
      </select>
      <button class="secondary" onclick="updateStatus('${c.id}')">Update</button>
    </div>`;
  } else if (c.status === "CLOSED") {
    action = `<div class="actions"><button class="secondary" onclick="openFeedback('${c.id}')">Submit feedback</button></div>`;
  }
  return `<article class="complaint">
    <div class="complaint-head"><strong>${escapeHtml(c.title)}</strong><span class="status ${c.status}">${c.status}</span></div>
    <p>${escapeHtml(c.description)}</p>
    <small>${escapeHtml(c.category || "")} · ${date}${support ? ` · ${escapeHtml(c.userEmail || "")}` : ""}</small>
    ${c.supportNote ? `<p><strong>Support:</strong> ${escapeHtml(c.supportNote)}</p>` : ""}
    ${action}
  </article>`;
}

function renderUserComplaints(list) {
  $("user-list").innerHTML = list.length ? list.map(c => complaintCard(c, false)).join("") : "<p>No complaints submitted yet.</p>";
  $("support-section").classList.add("hidden");
  $("user-section").classList.remove("hidden");
}

function renderSupportComplaints(list) {
  $("support-list").innerHTML = list.length ? list.map(c => complaintCard(c, true)).join("") : "<p>No complaints found.</p>";
  $("user-section").classList.add("hidden");
  $("support-section").classList.remove("hidden");
}

async function createComplaint(event) {
  event.preventDefault();
  try {
    await api("/api/complaints", { method:"POST", body:JSON.stringify({
      title:$("title").value, category:$("category").value, description:$("description").value
    })});
    event.target.reset();
    loadUser();
  } catch (error) { alert(error.message); }
}

async function updateStatus(id) {
  const status = $(`status-${id}`).value;
  const supportNote = prompt("Support note (optional)") || "";
  try {
    await api(`/api/complaints/${id}/status`, { method:"PUT", body:JSON.stringify({status, supportNote}) });
    loadSupport();
  } catch (error) { alert(error.message); }
}

function openFeedback(id) {
  const rating = prompt("Rating (1-5)");
  const comment = prompt("Feedback comment");
  if (!rating || !comment) return;
  submitFeedback(id, Number(rating), comment);
}

async function submitFeedback(id, rating, comment) {
  try {
    await api(`/api/feedback/${id}`, { method:"POST", body:JSON.stringify({rating, comment}) });
    alert("Feedback submitted");
    loadUser();
  } catch (error) { alert(error.message); }
}

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, c => ({ "&":"&amp;", "<":"&lt;", ">":"&gt;", '"':"&quot;", "'":"&#039;" }[c]));
}

$("login-tab").onclick = () => setTab("login");
$("register-tab").onclick = () => setTab("register");
$("logout").onclick = logout;
$("login-form").onsubmit = (e) => { e.preventDefault(); authenticate("/api/auth/login", {email:$("login-email").value,password:$("login-password").value}); };
$("register-form").onsubmit = (e) => { e.preventDefault(); authenticate("/api/auth/register", {name:$("register-name").value,email:$("register-email").value,password:$("register-password").value}); };
$("complaint-form").onsubmit = createComplaint;
state.token && state.user ? showDashboard() : showAuth();
