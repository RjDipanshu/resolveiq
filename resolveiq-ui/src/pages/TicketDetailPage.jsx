import { useEffect, useState } from 'react';
import { AlertTriangle, ArrowLeft, RefreshCw, UserCheck } from 'lucide-react';
import api from '../api/client';

export default function TicketDetailPage({ ticketId, currentUser, onBack }) {
  const [ticket, setTicket] = useState(null);
  const [conflictMsg, setConflictMsg] = useState('');
  const [commentText, setCommentText] = useState('');
  const [comments, setComments] = useState([]);
  const [postingComment, setPostingComment] = useState(false);

  const loadTicket = async () => {
    setConflictMsg('');
    const [{ data: ticketData }, { data: commentsPage }] = await Promise.all([
      api.get(`/tickets/${ticketId}`),
      api.get(`/tickets/${ticketId}/comments`),
    ]);
    setTicket(ticketData);
    setComments(commentsPage.content || []);
  };

  useEffect(() => {
    loadTicket();
  }, [ticketId]);

  const handleAssignToMe = async () => {
    try {
      const { data } = await api.patch(`/tickets/${ticketId}/assign`, {
        agentId: currentUser.email,
        expectedVersion: ticket.version,
      });
      setTicket(data);
    } catch (err) {
      if (err.response?.status === 409) {
        setConflictMsg('This ticket was updated by another agent. Refresh to load the latest version.');
      }
    }
  };

  const handleAddComment = async (e) => {
    e.preventDefault();
    if (!commentText.trim()) return;
    setPostingComment(true);
    try {
      const { data } = await api.post(`/tickets/${ticketId}/comments`, { message: commentText });
      setComments((prev) => [...prev, data]);
      setCommentText('');
    } finally {
      setPostingComment(false);
    }
  };

  if (!ticket) return <div className="p-8 text-sm text-slate-500">Loading ticket...</div>;

  return (
    <div className="min-h-screen bg-slate-50 p-6">
      <div className="mx-auto max-w-6xl">
        <button
          onClick={onBack}
          className="mb-4 inline-flex items-center gap-1.5 text-xs font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-3.5 w-3.5" /> Back to tickets
        </button>

        {conflictMsg && (
          <div className="mb-4 flex items-center justify-between rounded-md border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900">
            <div className="flex items-center gap-2">
              <AlertTriangle className="h-4 w-4 text-amber-600" />
              <span>{conflictMsg}</span>
            </div>
            <button
              onClick={loadTicket}
              className="inline-flex items-center gap-1 rounded border border-amber-300 bg-white px-2.5 py-1 text-xs font-medium text-amber-900 hover:bg-amber-100"
            >
              <RefreshCw className="h-3 w-3" /> Refresh
            </button>
          </div>
        )}

        <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
          {/* Left 65%: Ticket Description & Reply Box */}
          <div className="space-y-6 lg:col-span-2">
            <div className="rounded-lg border border-slate-200 bg-white p-6">
              <div className="flex items-center gap-2 font-mono text-xs text-slate-400">
                <span>#{ticket.id}</span>
                <span>•</span>
                <span>v{ticket.version}</span>
              </div>
              <h1 className="mt-1 text-lg font-semibold text-slate-900">{ticket.title}</h1>
              <p className="mt-3 whitespace-pre-wrap text-sm leading-relaxed text-slate-700">
                {ticket.description}
              </p>
            </div>

            {comments.length > 0 && (
              <div className="space-y-3">
                {comments.map((c) => (
                  <div key={c.id} className="rounded-lg border border-slate-200 bg-white p-4 text-sm text-slate-700">
                    <p>{c.message}</p>
                    <p className="mt-1.5 font-mono text-[11px] text-slate-400">{c.createdAt}</p>
                  </div>
                ))}
              </div>
            )}

            <form onSubmit={handleAddComment} className="rounded-lg border border-slate-200 bg-white p-5">
              <label className="block text-xs font-medium text-slate-700">Add a reply</label>
              <textarea
                rows={3}
                value={commentText}
                onChange={(e) => setCommentText(e.target.value)}
                placeholder="Write a clear response to the reporter..."
                className="mt-2 w-full rounded-md border border-slate-300 p-3 text-sm text-slate-900 focus:border-slate-500 focus:outline-none"
              />
              <div className="mt-3 flex justify-end">
                <button
                  type="submit"
                  disabled={postingComment || !commentText.trim()}
                  className="rounded-md bg-slate-900 px-4 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-50"
                >
                  {postingComment ? 'Posting...' : 'Post Reply'}
                </button>
              </div>
            </form>
          </div>

          {/* Right 35%: Metadata & Quiet Automated Triage */}
          <div className="space-y-4">
            <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5 text-sm">
              <div className="flex items-center justify-between">
                <span className="text-slate-500">Status</span>
                <span className="rounded bg-slate-100 px-2 py-0.5 font-medium text-slate-800">{ticket.status}</span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-slate-500">Priority</span>
                <span className="rounded bg-red-50 px-2 py-0.5 font-medium text-red-700">{ticket.priority}</span>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-slate-500">Assignee</span>
                <span className="text-slate-900">{ticket.assignedTo || 'Unassigned'}</span>
              </div>
              <button
                onClick={handleAssignToMe}
                className="mt-2 flex w-full items-center justify-center gap-1.5 rounded-md border border-slate-300 bg-white px-3 py-1.5 text-xs font-medium text-slate-800 hover:bg-slate-50"
              >
                <UserCheck className="h-3.5 w-3.5" /> Assign to Me
              </button>
            </div>

            <div className="rounded-lg border border-slate-200 bg-white p-5">
              <div className="flex items-center justify-between">
                <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                  Automated Triage
                </h3>
                <span className="font-mono text-[11px] text-slate-500">{ticket.triageStatus}</span>
              </div>
              {ticket.aiSuggestedReply && (
                <div className="mt-3 space-y-2 text-xs text-slate-600">
                  <p><strong className="text-slate-800">Category:</strong> {ticket.aiCategory}</p>
                  <p><strong className="text-slate-800">Sentiment:</strong> {ticket.aiSentiment}</p>
                  <p className="rounded border border-slate-100 bg-slate-50 p-2.5 text-slate-700">
                    {ticket.aiSuggestedReply}
                  </p>
                  <button
                    onClick={() => setCommentText(ticket.aiSuggestedReply)}
                    className="text-xs font-medium text-blue-600 hover:underline"
                  >
                    Insert suggested reply
                  </button>
                </div>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
