import { useEffect, useState } from 'react';
import { LogOut, Plus, RefreshCw } from 'lucide-react';
import api from './api/client';
import CreateTicketModal from './components/CreateTicketModal';
import TicketDetailPage from './pages/TicketDetailPage';

function parseUserFromToken(token) {
  try {
    const payload = JSON.parse(atob(token.split('.')[1]));
    return { email: payload.sub, role: payload.role };
  } catch {
    return null;
  }
}

export default function App() {
  const [token, setToken] = useState(() => localStorage.getItem('token') || '');
  const [currentUser, setCurrentUser] = useState(() => {
    const t = localStorage.getItem('token');
    return t ? parseUserFromToken(t) : null;
  });
  const [email, setEmail] = useState('agent@resolveiq.com');
  const [password, setPassword] = useState('agent123');
  const [authError, setAuthError] = useState('');

  const [tickets, setTickets] = useState([]);
  const [selectedTicketId, setSelectedTicketId] = useState(() => {
    const params = new URLSearchParams(window.location.search);
    return params.get('ticket') ? Number(params.get('ticket')) : null;
  });
  const [showCreateModal, setShowCreateModal] = useState(false);

  const loadTickets = async () => {
    if (!token) return;
    const { data } = await api.get('/tickets?size=20&sort=createdAt,desc');
    setTickets(data.content || []);
  };

  useEffect(() => {
    if (token) loadTickets();
  }, [token]);

  const handleLogin = async (e) => {
    e.preventDefault();
    setAuthError('');
    try {
      const { data } = await api.post('/auth/login', { email, password });
      localStorage.setItem('token', data.token);
      setToken(data.token);
      setCurrentUser(parseUserFromToken(data.token));
    } catch (err) {
      setAuthError(err.response?.data?.error || 'Login failed');
    }
  };

  const handleLogout = () => {
    localStorage.removeItem('token');
    setToken('');
    setCurrentUser(null);
    setSelectedTicketId(null);
  };

  const selectTicket = (id) => {
    setSelectedTicketId(id);
    const url = new URL(window.location);
    if (id) url.searchParams.set('ticket', id);
    else url.searchParams.delete('ticket');
    window.history.replaceState({}, '', url);
  };

  if (!token || !currentUser) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50 p-4">
        <form onSubmit={handleLogin} className="w-full max-w-sm space-y-4 rounded-lg border border-slate-200 bg-white p-6">
          <div>
            <h1 className="text-lg font-semibold text-slate-900">ResolveIQ</h1>
            <p className="text-xs text-slate-500">Sign in to the incident workspace</p>
          </div>
          {authError && (
            <div className="rounded border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700">{authError}</div>
          )}
          <div>
            <label className="block text-xs font-medium text-slate-700">Email</label>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm"
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-700">Password</label>
            <input
              type="password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm"
            />
          </div>
          <button type="submit" className="w-full rounded-md bg-slate-900 py-2 text-sm font-medium text-white hover:bg-slate-800">
            Sign in
          </button>
          <p className="text-[11px] text-slate-400">
            Demo: agent@resolveiq.com / agent123 • admin@resolveiq.com / admin123
          </p>
        </form>
      </div>
    );
  }

  if (selectedTicketId) {
    return (
      <TicketDetailPage
        ticketId={selectedTicketId}
        currentUser={currentUser}
        onBack={() => {
          selectTicket(null);
          loadTickets();
        }}
      />
    );
  }

  return (
    <div className="min-h-screen bg-slate-50">
      <header className="border-b border-slate-200 bg-white px-6 py-3">
        <div className="mx-auto flex max-w-6xl items-center justify-between">
          <div className="flex items-center gap-3">
            <span className="text-sm font-semibold text-slate-900">ResolveIQ</span>
            <span className="rounded bg-slate-100 px-2 py-0.5 font-mono text-[11px] text-slate-600">
              {currentUser.email} ({currentUser.role})
            </span>
          </div>
          <div className="flex items-center gap-2">
            <button
              onClick={loadTickets}
              className="inline-flex items-center gap-1 rounded-md border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
            >
              <RefreshCw className="h-3.5 w-3.5" /> Refresh
            </button>
            <button
              onClick={() => setShowCreateModal(true)}
              className="inline-flex items-center gap-1 rounded-md bg-slate-900 px-3 py-1.5 text-xs font-medium text-white hover:bg-slate-800"
            >
              <Plus className="h-3.5 w-3.5" /> New Ticket
            </button>
            <button
              onClick={handleLogout}
              className="inline-flex items-center gap-1 rounded-md border border-slate-200 px-2.5 py-1.5 text-xs text-slate-600 hover:bg-slate-50"
            >
              <LogOut className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl p-6">
        <div className="overflow-hidden rounded-lg border border-slate-200 bg-white">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500">
              <tr>
                <th className="px-4 py-3">Ticket</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3">Priority</th>
                <th className="px-4 py-3">Triage</th>
                <th className="px-4 py-3">Assignee</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {tickets.map((t) => (
                <tr
                  key={t.id}
                  onClick={() => selectTicket(t.id)}
                  className="cursor-pointer hover:bg-slate-50"
                >
                  <td className="px-4 py-3">
                    <span className="mr-2 font-mono text-xs text-slate-400">#{t.id}</span>
                    <span className="font-medium text-slate-900">{t.title}</span>
                  </td>
                  <td className="px-4 py-3">
                    <span className="rounded bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-800">{t.status}</span>
                  </td>
                  <td className="px-4 py-3">
                    <span className="rounded bg-red-50 px-2 py-0.5 text-xs font-medium text-red-700">{t.priority}</span>
                  </td>
                  <td className="px-4 py-3 font-mono text-xs text-slate-500">{t.triageStatus}</td>
                  <td className="px-4 py-3 text-xs text-slate-600">{t.assignedTo || 'Unassigned'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </main>

      {showCreateModal && (
        <CreateTicketModal
          onClose={() => setShowCreateModal(false)}
          onCreated={(created) => setTickets((prev) => [created, ...prev])}
        />
      )}
    </div>
  );
}
