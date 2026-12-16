import { useCallback, useEffect, useState } from "react";
import api from "./services/api.js";

const STATUSES = ["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED", "REOPENED"];
const DATE_TIME_FORMATTER = new Intl.DateTimeFormat("en-IN", {
  timeZone: "Asia/Kolkata",
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  second: "2-digit",
  hourCycle: "h23"
});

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
    try {
      const { data: result } = await api.post(`/api/auth/${tab === "login" ? "login" : "register"}`, body);
      onAuthenticated(result);
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="auth-wrap">
      <div className="card">
        <h1>Welcome</h1>
        <div className="tabs">
          <button type="button" className={tab === "login" ? "active" : ""} onClick={() => { setTab("login"); setError(""); }}>Login</button>
          <button type="button" className={tab === "register" ? "active" : ""} onClick={() => { setTab("register"); setError(""); }}>Register</button>
        </div>
        <form onSubmit={submit}>
          {tab === "register" && (
            <Field label="Name" name="name" autoComplete="name" maxLength={80} required />
          )}
          <Field label="Email" name="email" type="email" autoComplete="email" required />
          <Field label="Password" name="password" type="password" autoComplete={tab === "login" ? "current-password" : "new-password"} minLength={tab === "register" ? 8 : undefined} maxLength={72} required />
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
  const [complaints, setComplaints] = useState([]);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const refresh = useCallback(async () => {
    setError("");
    setRefreshing(true);
    try {
      const { data: list } = await api.get(support ? "/api/complaints" : "/api/complaints/my");
      setComplaints(list);
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, [session.token, support]);

  useEffect(() => { refresh(); }, [refresh]);

  async function handleComplaintCreated() {
    setSuccess("");
    await refresh();
    setSuccess("Complaint submitted successfully.");
  }

  return support ? (
    <section>
      <div className="page-heading">
        <div><p className="eyebrow">SUPPORT WORKSPACE</p><h1>All complaints</h1></div>
        <div className="heading-meta">
          {refreshing && <span className="refreshing" role="status">Refreshing...</span>}
          <span className="count">{complaints.length} total</span>
        </div>
      </div>
      {error && <p className="error" role="alert">{error}</p>}
      {loading ? <p>Loading complaints...</p> : complaints.length
        ? <div className="list">{complaints.map(complaint => (
          <ComplaintCard key={complaint.id} complaint={complaint} support onChanged={refresh} />
        ))}</div>
        : <EmptyState message="No complaints found." />}
    </section>
  ) : (
    <div className="grid">
      <aside className="card">
        <h2>Raise complaint</h2>
        <ComplaintForm onCreated={handleComplaintCreated} />
      </aside>
      <section>
        <div className="page-heading">
          <div><p className="eyebrow">YOUR ACCOUNT</p><h1>My complaints</h1></div>
          <div className="heading-meta">
            {refreshing && <span className="refreshing" role="status">Refreshing...</span>}
            <span className="count">{complaints.length} total</span>
          </div>
        </div>
        {success && <p className="success" role="status">{success}</p>}
        {error && <p className="error" role="alert">{error}</p>}
        {loading ? <p>Loading complaints...</p> : complaints.length
          ? <div className="list">{complaints.map(complaint => (
            <ComplaintCard key={complaint.id} complaint={complaint} onChanged={refresh} />
          ))}</div>
          : <EmptyState message="No complaints submitted yet." />}
      </section>
    </div>
  );
}

function ComplaintForm({ onCreated }) {
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError("");
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    try {
      await api.post("/api/complaints", Object.fromEntries(form.entries()));
      formElement.reset();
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
      <Field label="Category" name="category" maxLength={80} required />
      <label className="field">Description
        <textarea name="description" maxLength={5000} required />
      </label>
      {error && <p className="error" role="alert">{error}</p>}
      <button className="primary" type="submit" disabled={busy}>{busy ? "Submitting..." : "Submit complaint"}</button>
    </form>
  );
}

function ComplaintCard({ complaint, support, onChanged }) {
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
      <small>{complaint.category || "General"}{created ? ` · ${created}` : ""}{support && complaint.userEmail ? ` · ${complaint.userEmail}` : ""}</small>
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
            <button className="secondary" type="button" onClick={toggleDetails} aria-expanded={detailsOpen}>
              {detailsOpen ? "Hide details" : "View details"}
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
  if (!value) return "Not available";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "Not available" : DATE_TIME_FORMATTER.format(date);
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
