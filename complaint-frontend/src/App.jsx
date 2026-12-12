import { useCallback, useEffect, useState } from "react";
import api from "./services/api.js";

const STATUSES = ["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED", "REOPENED"];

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
    localStorage.setItem("cms_token", result.token);
    localStorage.setItem("cms_user", JSON.stringify(result));
    setSession({ token: result.token, user: result });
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
          <Field label="Password" name="password" type="password" autoComplete={tab === "login" ? "current-password" : "new-password"} minLength={tab === "register" ? 8 : undefined} maxLength={tab === "register" ? 72 : undefined} required />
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
  const [error, setError] = useState("");

  const refresh = useCallback(async () => {
    setError("");
    try {
      const { data: list } = await api.get(support ? "/api/complaints" : "/api/complaints/my");
      setComplaints(list);
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setLoading(false);
    }
  }, [session.token, support]);

  useEffect(() => { refresh(); }, [refresh]);

  return support ? (
    <section>
      <div className="page-heading">
        <div><p className="eyebrow">SUPPORT WORKSPACE</p><h1>All complaints</h1></div>
        <span className="count">{complaints.length} total</span>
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
        <ComplaintForm onCreated={refresh} />
      </aside>
      <section>
        <div className="page-heading">
          <div><p className="eyebrow">YOUR ACCOUNT</p><h1>My complaints</h1></div>
          <span className="count">{complaints.length} total</span>
        </div>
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
        <textarea name="description" maxLength={2000} required />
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
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const created = complaint.createdAt ? new Date(complaint.createdAt).toLocaleString() : "";

  async function updateStatus(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      await api.put(`/api/complaints/${complaint.id}/status`, { status, supportNote });
      await onChanged();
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
      ) : complaint.status === "CLOSED" && (
        feedbackOpen
          ? <FeedbackForm complaintId={complaint.id} onDone={() => setFeedbackOpen(false)} />
          : <button className="secondary feedback-trigger" onClick={() => setFeedbackOpen(true)}>Submit feedback</button>
      )}
      {error && <p className="error" role="alert">{error}</p>}
    </article>
  );
}

function FeedbackForm({ complaintId, onDone }) {
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    const form = new FormData(event.currentTarget);
    const values = Object.fromEntries(form.entries());
    values.rating = Number(values.rating);
    try {
      await api.post(`/api/feedback/${complaintId}`, values);
      onDone();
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
        <button className="secondary" type="button" onClick={onDone}>Cancel</button>
      </div>
    </form>
  );
}

function EmptyState({ message }) {
  return <div className="empty-state"><span className="empty-icon">✓</span><p>{message}</p></div>;
}

export default App;
