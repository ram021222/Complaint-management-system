import { useCallback, useEffect, useState } from "react";
import api from "./services/api.js";
import { buildHistoryParams, formatComplaintDateTime } from "./services/complaintHistory.js";
import { countAwaitingAction } from "./services/dashboardSummary.js";
import {
  authenticationErrorMessage,
  buildComplaintPayload,
  COMPLAINT_CATEGORIES,
  isBcryptCompatiblePassword,
  isStrongPassword
} from "./services/complaintForm.js";

const STATUSES = ["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED", "REOPENED", "INCOMPLETE"];
function storedUser() {
  try {
    return JSON.parse(localStorage.getItem("cms_user") || "null");
  } catch {
    return null;
  }
}

function App() {
  const [session, setSession] = useState(() => ({
    token: localStorage.getItem("cms_token"),
    user: storedUser()
  }));

  function signIn(result) {
    const { token, ...user } = result;
    localStorage.setItem("cms_token", token);
    localStorage.setItem("cms_user", JSON.stringify(user));
    setSession({ token, user });
  }

  function signOut() {
    localStorage.removeItem("cms_token");
    localStorage.removeItem("cms_user");
    setSession({ token: null, user: null });
  }

  useEffect(() => {
    window.addEventListener("cms-session-expired", signOut);
    return () => window.removeEventListener("cms-session-expired", signOut);
  }, []);

  return (
    <>
      <header className="topbar">
        <div className="brand">
          <span className="brand-mark">C</span>
          Complaint Management
        </div>
        {session.user && (
          <div className="user-actions">
            <strong>{session.user.name} ({session.user.role})</strong>
            <button className="secondary" onClick={signOut}>Logout</button>
          </div>
        )}
      </header>
      <main className="container">
        {session.token && session.user
          ? <Dashboard session={session} />
          : <Auth onAuthenticated={signIn} />}
      </main>
    </>
  );
}

function Auth({ onAuthenticated }) {
  const [tab, setTab] = useState("login");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setError("");
    setBusy(true);
    const form = new FormData(event.currentTarget);
    const body = Object.fromEntries(form.entries());
    if (!isBcryptCompatiblePassword(body.password)) {
      setError("Password must be no more than 72 UTF-8 bytes.");
      setBusy(false);
      return;
    }
    if (tab === "register" && !isStrongPassword(body.password)) {
      setError("Use at least 8 characters with a letter, number, and special character.");
      setBusy(false);
      return;
    }
    try {
      const { data: result } = await api.post(`/api/auth/${tab === "login" ? "login" : "register"}`, body);
      onAuthenticated(result);
    } catch (requestError) {
      setError(authenticationErrorMessage(requestError));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="auth-wrap">
      <div className="card">
        <h1>Welcome</h1>
        <p className="auth-intro">Submit campus concerns, follow progress, and get clear updates from the support team.</p>
        <div className="tabs">
          <button type="button" className={tab === "login" ? "active" : ""} onClick={() => { setTab("login"); setError(""); }}>Login</button>
          <button type="button" className={tab === "register" ? "active" : ""} onClick={() => { setTab("register"); setError(""); }}>Register</button>
        </div>
        <form onSubmit={submit}>
          {tab === "register" && (
            <Field label="Name" name="name" autoComplete="name" maxLength={80} required />
          )}
          <Field label="Email" name="email" type="email" autoComplete="email" required />
          <Field
            label="Password"
            name="password"
            type="password"
            autoComplete={tab === "login" ? "current-password" : "new-password"}
            minLength={tab === "register" ? 8 : undefined}
            maxLength={72}
            pattern={tab === "register" ? "(?=.*[A-Za-z])(?=.*[0-9])(?=.*[^A-Za-z0-9\\s]).{8,72}" : undefined}
            title={tab === "register" ? "Use at least 8 characters with a letter, number, and special character." : undefined}
            required
          />
          <button className="primary" type="submit" disabled={busy}>{busy ? "Please wait..." : tab === "login" ? "Login" : "Create account"}</button>
        </form>
        {error && <p className="error" role="alert">{error}</p>}
      </div>
    </section>
  );
}

function Field({ label, name, ...props }) {
  return (
    <label className="field">
      {label}
      <input name={name} {...props} />
    </label>
  );
}

function Dashboard({ session }) {
  const support = session.user.role === "SUPPORT";
  const [supportView, setSupportView] = useState("active");
  const [userView, setUserView] = useState("dashboard");
  const [selectedComplaintId, setSelectedComplaintId] = useState("");
  const [complaints, setComplaints] = useState([]);
  const [notifications, setNotifications] = useState([]);
  const [unreadNotifications, setUnreadNotifications] = useState(0);
  const [selectedComplaint, setSelectedComplaint] = useState(null);
  const [historyFilters, setHistoryFilters] = useState({
    search: "",
    category: "",
    submitter: "",
    closureRange: "ALL",
    from: "",
    to: "",
    sort: "CLOSED_DESC",
    page: 0,
    size: 10
  });
  const [historyMeta, setHistoryMeta] = useState({ totalElements: 0, totalPages: 0 });
  const [activePage, setActivePage] = useState(0);
  const [activeMeta, setActiveMeta] = useState({ totalElements: 0, totalPages: 0 });
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const refresh = useCallback(async () => {
    setError("");
    setRefreshing(true);
    try {
      if (support) {
        const { data: count } = await api.get("/api/support/notifications/unread-count");
        setUnreadNotifications(count.count);
        if (supportView === "notifications") {
          const listResponse = await api.get("/api/support/notifications");
          setNotifications(listResponse.data);
          setComplaints([]);
        } else if (supportView === "detail") {
          const { data } = await api.get(`/api/complaints/${selectedComplaintId}/support`);
          setSelectedComplaint(data);
          setComplaints([]);
        } else if (supportView === "active") {
          const { data: page } = await api.get("/api/complaints/support/active", {
            params: { page: activePage, size: 25 }
          });
          setComplaints(page.content);
          setActiveMeta({ totalElements: page.totalElements, totalPages: page.totalPages });
        } else {
          const { data: page } = await api.get("/api/complaints/history/closed", {
            params: buildHistoryParams(historyFilters)
          });
          setComplaints(page.content);
          setHistoryMeta({ totalElements: page.totalElements, totalPages: page.totalPages });
        }
      } else {
        const { data: list } = await api.get("/api/complaints/my");
        setComplaints(list);
        setHistoryMeta({ totalElements: list.length, totalPages: 1 });
      }
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [session.token, support, supportView, selectedComplaintId, activePage, historyFilters]);

  useEffect(() => { refresh(); }, [refresh]);

  async function handleComplaintCreated() {
    setSuccess("");
    await refresh();
    setSuccess("Complaint submitted successfully.");
  }

  async function openNotification(notification) {
    try {
      if (!notification.readAt) {
        await api.put(`/api/support/notifications/${notification.id}/read`);
        setUnreadNotifications(count => Math.max(0, count - 1));
      }
      setSelectedComplaintId(notification.complaintId);
      setSupportView("detail");
    } catch (requestError) {
      setError(requestError.message);
    }
  }

  return support ? (
    <section>
      <nav className="dashboard-nav" aria-label="Support pages">
        <button className={supportView === "active" ? "active" : ""} type="button" onClick={() => setSupportView("active")}>Active complaints</button>
        <button className={supportView === "history" ? "active" : ""} type="button" onClick={() => setSupportView("history")}>Closed history</button>
        <button className={supportView === "notifications" ? "active" : ""} type="button" onClick={() => setSupportView("notifications")}>
          Notifications {unreadNotifications > 0 && <span className="notification-count">{unreadNotifications}</span>}
        </button>
      </nav>
      <div className="page-heading">
        <div>
          <p className="eyebrow">SUPPORT WORKSPACE</p>
          <h1>{supportView === "active" ? "Active complaints"
            : supportView === "history" ? "Closed complaint history"
              : supportView === "notifications" ? "Notifications" : "Complaint details"}</h1>
        </div>
        <div className="heading-meta">
          {refreshing && <span className="refreshing" role="status">Refreshing...</span>}
          {supportView === "active" && <span className="count">{activeMeta.totalElements} active</span>}
          {supportView === "history" && <span className="count">{historyMeta.totalElements} results</span>}
          {supportView === "notifications" && <span className="count">{unreadNotifications} unread</span>}
        </div>
      </div>
      {supportView === "history" && (
        <SupportHistoryFilters
          filters={historyFilters}
          onChange={next => setHistoryFilters({ ...next, page: 0 })}
          onClear={() => setHistoryFilters({
            search: "", category: "", submitter: "", closureRange: "ALL",
            from: "", to: "", sort: "CLOSED_DESC", page: 0, size: 10
          })}
        />
      )}
      {error && <p className="error" role="alert">{error}</p>}
      {loading ? <p>Loading...</p> : supportView === "notifications" ? (
        notifications.length ? (
          <div className="notification-list">
            {notifications.map(notification => (
              <button
                className={`notification-item${notification.readAt ? "" : " unread"}`}
                key={notification.id}
                type="button"
                onClick={() => openNotification(notification)}
              >
                <span><strong>New complaint</strong>: {notification.complaintTitle}</span>
                <small>{formatDateTime(notification.createdAt)}</small>
                <span className="notification-link">{notification.readAt ? "View complaint" : "Mark read and view"}</span>
              </button>
            ))}
          </div>
        ) : <EmptyState message="No support notifications yet." />
      ) : supportView === "detail" && selectedComplaint ? (
        <SupportComplaintDetails
          complaint={selectedComplaint}
          onBack={() => setSupportView("notifications")}
          onChanged={refresh}
        />
      ) : complaints.length
        ? <div className="list">{complaints.map(complaint => (
          <ComplaintCard key={complaint.id} complaint={complaint} support onChanged={refresh} />
        ))}</div>
        : <EmptyState message={supportView === "history"
          ? "No closed complaints match the selected filters."
          : "No active complaints."} />}
      {supportView === "active" && activeMeta.totalPages > 1 && (
        <Pagination page={activePage} totalPages={activeMeta.totalPages} onChange={setActivePage} disabled={refreshing} />
      )}
      {supportView === "history" && historyMeta.totalPages > 0 && (
        <div className="pagination" aria-label="Complaint history pagination">
          <button
            className="secondary"
            type="button"
            disabled={historyFilters.page === 0 || refreshing}
            onClick={() => setHistoryFilters({ ...historyFilters, page: historyFilters.page - 1 })}
          >
            Previous
          </button>
          <span>Page {historyFilters.page + 1} of {historyMeta.totalPages}</span>
          <button
            className="secondary"
            type="button"
            disabled={historyFilters.page + 1 >= historyMeta.totalPages || refreshing}
            onClick={() => setHistoryFilters({ ...historyFilters, page: historyFilters.page + 1 })}
          >
            Next
          </button>
        </div>
      )}
    </section>
  ) : (
    <section>
      <nav className="dashboard-nav" aria-label="User pages">
        <button className={userView === "dashboard" ? "active" : ""} type="button" onClick={() => setUserView("dashboard")}>Dashboard</button>
        <button className={userView === "my" ? "active" : ""} type="button" onClick={() => setUserView("my")}>My complaints</button>
        <button className={userView === "history" ? "active" : ""} type="button" onClick={() => setUserView("history")}>Closed history</button>
      </nav>
      {error && <p className="error" role="alert">{error}</p>}
      {success && <p className="success" role="status">{success}</p>}
      {userView === "dashboard" ? (
        <div className="grid">
          <div className="home-hero">
            <p className="eyebrow">YOUR CAMPUS, YOUR VOICE</p>
            <h1>How can we help?</h1>
            <p>Raise a concern and follow its progress from one place.</p>
            <div className="summary-cards">
              <div><strong>{complaints.length}</strong><span>Total complaints</span></div>
              <div><strong>{complaints.filter(item => item.status === "CLOSED").length}</strong><span>Resolved history</span></div>
              <div><strong>{countAwaitingAction(complaints)}</strong><span>Awaiting action</span></div>
            </div>
          </div>
          <aside className="card">
            <h2>Raise a complaint</h2>
            <ComplaintForm onCreated={handleComplaintCreated} />
          </aside>
        </div>
      ) : userView === "details" && selectedComplaintId ? (
        <ComplaintDetailsPage
          complaintId={selectedComplaintId}
          onBack={() => setUserView("my")}
          onChanged={refresh}
        />
      ) : (
        <div>
          <div className="page-heading">
            <div><p className="eyebrow">YOUR ACCOUNT</p><h1>{userView === "my" ? "My complaints" : "Closed complaint history"}</h1></div>
            <div className="heading-meta">
              {refreshing && <span className="refreshing" role="status">Refreshing...</span>}
              <span className="count">{(userView === "my" ? complaints : complaints.filter(item => item.status === "CLOSED")).length} total</span>
            </div>
          </div>
          {loading ? <p>Loading complaints...</p> : (userView === "my" ? complaints : complaints.filter(item => item.status === "CLOSED")).length
            ? <div className="list">{(userView === "my" ? complaints : complaints.filter(item => item.status === "CLOSED")).map(complaint => (
              <ComplaintCard
                key={complaint.id}
                complaint={complaint}
                onChanged={refresh}
                onViewDetails={() => {
                  setSelectedComplaintId(complaint.id);
                  setUserView("details");
                }}
              />
            ))}</div>
            : <EmptyState message={userView === "my" ? "No complaints submitted yet." : "No closed complaints yet."} />}
        </div>
      )}
    </section>
  );
}

function ComplaintForm({ onCreated }) {
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [category, setCategory] = useState("");
  const [customCategory, setCustomCategory] = useState("");

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    try {
      const body = buildComplaintPayload(Object.fromEntries(form.entries()), category, customCategory);
      await api.post("/api/complaints", body);
      formElement.reset();
      setCategory("");
      setCustomCategory("");
      await onCreated();
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit}>
      <Field label="Title" name="title" maxLength={150} required />
      <label className="field">Category
        <select value={category} onChange={event => setCategory(event.target.value)} required>
          <option value="">Select a category</option>
          {COMPLAINT_CATEGORIES.map(option => <option key={option} value={option}>{option}</option>)}
          <option value="__CUSTOM__">Custom category</option>
        </select>
      </label>
      {category === "__CUSTOM__" && (
        <Field
          label="Custom category"
          name="customCategory"
          value={customCategory}
          onChange={event => setCustomCategory(event.target.value)}
          maxLength={80}
          required
        />
      )}
      <label className="field">Description
        <textarea name="description" maxLength={5000} required />
      </label>
      {error && <p className="error" role="alert">{error}</p>}
      <button className="primary" type="submit" disabled={busy}>{busy ? "Submitting..." : "Submit complaint"}</button>
    </form>
  );
}

function SupportHistoryFilters({ filters, onChange, onClear }) {
  const [draft, setDraft] = useState(() => createHistoryDraft(filters));

  useEffect(() => setDraft(createHistoryDraft(filters)), [filters]);

  function update(field, value) {
    setDraft(current => ({
      ...current,
      [field]: value,
      ...(field === "category" && value !== "__CUSTOM__" ? { customCategory: "" } : {})
    }));
  }

  function submit(event) {
    event.preventDefault();
    onChange({
      ...draft,
      category: draft.category === "__CUSTOM__" ? (draft.customCategory || "").trim() : draft.category
    });
  }

  return (
    <form className="history-filters" onSubmit={submit}>
      <label className="field">Search
        <input
          value={draft.search}
          onChange={event => update("search", event.target.value)}
          placeholder="Title, complaint ID"
          maxLength={150}
        />
      </label>
      <label className="field">Submitter email
        <input
          type="text"
          value={draft.submitter}
          onChange={event => update("submitter", event.target.value)}
          placeholder="Submitter email"
          maxLength={254}
        />
      </label>
      <label className="field">Category
        <select value={draft.category}
          onChange={event => update("category", event.target.value)}>
          <option value="">All categories</option>
          {COMPLAINT_CATEGORIES.map(category => <option key={category} value={category}>{category}</option>)}
          <option value="__OTHER__">Other and custom categories</option>
          <option value="__CUSTOM__">Search custom category</option>
        </select>
      </label>
      {draft.category === "__CUSTOM__" && (
        <label className="field">Custom category
          <input
            value={draft.customCategory || ""}
            onChange={event => setDraft(current => ({ ...current, customCategory: event.target.value }))}
            placeholder="Enter saved category"
            maxLength={80}
            required
          />
        </label>
      )}
      <label className="field">Closure date
        <select value={draft.closureRange} onChange={event => update("closureRange", event.target.value)}>
          <option value="ALL">All dates</option>
          <option value="TODAY">Today</option>
          <option value="7_DAYS">Last 7 days</option>
          <option value="30_DAYS">Last 30 days</option>
          <option value="CUSTOM">Custom range</option>
        </select>
      </label>
      {draft.closureRange === "CUSTOM" && (
        <>
          <label className="field">From
            <input type="date" value={draft.from} onChange={event => update("from", event.target.value)} required />
          </label>
          <label className="field">To
            <input type="date" value={draft.to} onChange={event => update("to", event.target.value)} required />
          </label>
        </>
      )}
      <label className="field">Sort
        <select value={draft.sort} onChange={event => update("sort", event.target.value)}>
          <option value="CLOSED_DESC">Newest closed first</option>
          <option value="CLOSED_ASC">Oldest closed first</option>
          <option value="UPDATED_DESC">Recently updated first</option>
          <option value="UPDATED_ASC">Oldest updated first</option>
        </select>
      </label>
      <label className="field">Per page
        <select value={draft.size} onChange={event => update("size", Number(event.target.value))}>
          {[10, 25, 50, 100].map(size => <option key={size} value={size}>{size}</option>)}
        </select>
      </label>
      <div className="history-actions">
        <button className="primary compact" type="submit">Apply filters</button>
        <button className="secondary" type="button" onClick={() => {
          setDraft({
            search: "", category: "", submitter: "", closureRange: "ALL",
            from: "", to: "", sort: "CLOSED_DESC", page: 0, size: 10
          });
          onClear();
        }}>Clear filters</button>
      </div>
    </form>
  );
}

function createHistoryDraft(filters) {
  const customCategory = filters.category
    && filters.category !== "__OTHER__"
    && !COMPLAINT_CATEGORIES.includes(filters.category);
  return {
    ...filters,
    category: customCategory ? "__CUSTOM__" : filters.category,
    customCategory: customCategory ? filters.category : ""
  };
}

function Pagination({ page, totalPages, onChange, disabled }) {
  return (
    <div className="pagination" aria-label="Pagination">
      <button className="secondary" type="button" disabled={page === 0 || disabled} onClick={() => onChange(page - 1)}>
        Previous
      </button>
      <span>Page {page + 1} of {totalPages}</span>
      <button className="secondary" type="button" disabled={page + 1 >= totalPages || disabled} onClick={() => onChange(page + 1)}>
        Next
      </button>
    </div>
  );
}

function ComplaintDetailsPage({ complaintId, onBack, onChanged }) {
  const [complaint, setComplaint] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    setError("");
    try {
      const { data } = await api.get(`/api/complaints/${complaintId}`);
      setComplaint(data);
    } catch (requestError) {
      setError(requestError.message);
    }
  }, [complaintId]);

  useEffect(() => { load(); }, [load]);

  async function reopen() {
    setBusy(true);
    setError("");
    try {
      const { data } = await api.put(`/api/complaints/${complaintId}/reopen`);
      setComplaint(data);
      await onChanged();
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="details-page">
      <button className="secondary" type="button" onClick={onBack}>Back to complaints</button>
      {error && <p className="error" role="alert">{error}</p>}
      {!complaint && !error ? <p>Loading complaint details...</p> : complaint && (
        <article className="complaint details-card">
          <div className="complaint-head">
            <h1>{complaint.title}</h1>
            <span className={`status ${complaint.status}`}>{complaint.status}</span>
          </div>
          <p className="description">{complaint.description}</p>
          <dl className="detail-grid">
            <div><dt>Complaint ID</dt><dd>{complaint.id}</dd></div>
            <div><dt>Category</dt><dd>{complaint.category || "General"}</dd></div>
            <div><dt>Created</dt><dd>{formatDateTime(complaint.createdAt)}</dd></div>
            <div><dt>Last updated</dt><dd>{formatDateTime(complaint.updatedAt)}</dd></div>
            <div><dt>Closed</dt><dd>{formatDateTime(complaint.closedAt)}</dd></div>
            <div className="detail-note"><dt>Support note</dt><dd>{complaint.supportNote || "No support note."}</dd></div>
          </dl>
          {(complaint.status === "RESOLVED" || complaint.status === "CLOSED") && (
            <button className="secondary" type="button" disabled={busy} onClick={reopen}>
              {busy ? "Reopening..." : "Reopen complaint"}
            </button>
          )}
        </article>
      )}
    </section>
  );
}

function SupportComplaintDetails({ complaint, onBack, onChanged }) {
  return (
    <section className="details-page">
      <button className="secondary" type="button" onClick={onBack}>Back to notifications</button>
      <ComplaintCard complaint={complaint} support onChanged={onChanged} />
    </section>
  );
}

function ComplaintCard({ complaint, support, onChanged, onViewDetails }) {
  const [status, setStatus] = useState(complaint.status);
  const [supportNote, setSupportNote] = useState(complaint.supportNote || "");
  const [feedbackOpen, setFeedbackOpen] = useState(false);
  const [detailsOpen, setDetailsOpen] = useState(false);
  const [detailsLoading, setDetailsLoading] = useState(false);
  const [details, setDetails] = useState(null);
  const [detailsError, setDetailsError] = useState("");
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [busy, setBusy] = useState(false);
  const created = complaint.createdAt ? formatDateTime(complaint.createdAt) : "";

  async function updateStatus(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      await api.put(`/api/complaints/${complaint.id}/status`, { status, supportNote });
      await onChanged();
      setSuccess("Complaint status updated.");
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  async function toggleDetails() {
    if (detailsOpen) {
      setDetailsOpen(false);
      return;
    }

    setDetailsOpen(true);
    if (details) return;

    setDetailsLoading(true);
    setDetailsError("");
    try {
      const { data } = await api.get(`/api/complaints/${complaint.id}`);
      setDetails(data);
    } catch (requestError) {
      setDetailsError(requestError.message);
    } finally {
      setDetailsLoading(false);
    }
  }

  async function reopenComplaint() {
    if (busy) return;
    setBusy(true);
    setError("");
    setSuccess("");
    try {
      const { data } = await api.put(`/api/complaints/${complaint.id}/reopen`);
      setDetails(data);
      await onChanged();
      setSuccess("Complaint reopened successfully.");
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <article className="complaint">
      <div className="complaint-head">
        <strong>{complaint.title}</strong>
        <span className={`status ${complaint.status}`}>{complaint.status}</span>
      </div>
      <p className="description">{complaint.description}</p>
      <small>
        {complaint.category || "General"}{created ? ` · ${created}` : ""}
        {support && complaint.closedAt ? ` · Closed ${formatDateTime(complaint.closedAt)}` : ""}
        {support && complaint.userEmail ? ` · ${complaint.userEmail}` : ""}
      </small>
      {complaint.supportNote && <p className="support-note"><strong>Support note:</strong> {complaint.supportNote}</p>}

      {support ? (
        <form className="support-form" onSubmit={updateStatus}>
          <label className="field">Status
            <select value={status} onChange={event => setStatus(event.target.value)}>
              {STATUSES.map(value => <option key={value} value={value}>{value.replace("_", " ")}</option>)}
            </select>
          </label>
          <label className="field">Support note
            <input value={supportNote} maxLength={1000} onChange={event => setSupportNote(event.target.value)} />
          </label>
          <button className="secondary" type="submit" disabled={busy}>{busy ? "Saving..." : "Update status"}</button>
        </form>
      ) : (
        <>
          <div className="actions complaint-actions">
            <button className="secondary" type="button"
              onClick={onViewDetails || toggleDetails}
              aria-expanded={onViewDetails ? undefined : detailsOpen}>
              {onViewDetails ? "View details" : detailsOpen ? "Hide details" : "View details"}
            </button>
            {(complaint.status === "RESOLVED" || complaint.status === "CLOSED") && (
              <button className="secondary" type="button" onClick={reopenComplaint} disabled={busy}>
                {busy ? "Reopening..." : "Reopen complaint"}
              </button>
            )}
          </div>
          {detailsOpen && (
            <div className="detail-panel">
              {detailsLoading && <p role="status">Loading complaint details...</p>}
              {detailsError && <p className="error" role="alert">{detailsError}</p>}
              {details && (
                <dl className="detail-grid">
                  <div><dt>Last updated</dt><dd>{formatDateTime(details.updatedAt)}</dd></div>
                  <div><dt>Closed</dt><dd>{formatDateTime(details.closedAt)}</dd></div>
                  <div className="detail-note"><dt>Support note</dt><dd>{details.supportNote || "No support note."}</dd></div>
                </dl>
              )}
            </div>
          )}
          {complaint.status === "CLOSED" && (
            feedbackOpen
              ? <FeedbackForm
                  complaintId={complaint.id}
                  onSubmitted={() => {
                    setFeedbackOpen(false);
                    setSuccess("Feedback submitted successfully.");
                  }}
                  onCancel={() => setFeedbackOpen(false)}
                />
              : <button className="secondary feedback-trigger" type="button" onClick={() => { setError(""); setSuccess(""); setFeedbackOpen(true); }}>Submit feedback</button>
          )}
        </>
      )}
      {error && <p className="error" role="alert">{error}</p>}
      {success && <p className="success" role="status">{success}</p>}
    </article>
  );
}

function formatDateTime(value) {
  return formatComplaintDateTime(value);
}

function FeedbackForm({ complaintId, onSubmitted, onCancel }) {
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    const form = new FormData(event.currentTarget);
    const values = Object.fromEntries(form.entries());
    values.rating = Number(values.rating);
    try {
      await api.post(`/api/feedback/${complaintId}`, values);
      onSubmitted();
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="feedback-form" onSubmit={submit}>
      <label className="field">Rating
        <select name="rating" defaultValue="5">
          {[5, 4, 3, 2, 1].map(rating => <option key={rating} value={rating}>{rating} / 5</option>)}
        </select>
      </label>
      <label className="field">Comment
        <textarea name="comment" maxLength={2000} required />
      </label>
      {error && <p className="error" role="alert">{error}</p>}
      <div className="actions">
        <button className="primary compact" type="submit" disabled={busy}>{busy ? "Submitting..." : "Send feedback"}</button>
        <button className="secondary" type="button" onClick={onCancel}>Cancel</button>
      </div>
    </form>
  );
}

function EmptyState({ message }) {
  return <div className="empty-state"><span className="empty-icon">✓</span><p>{message}</p></div>;
}

export default App;
