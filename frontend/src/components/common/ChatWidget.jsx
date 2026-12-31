import React, { useEffect, useRef, useState } from 'react';
import { useSelector } from 'react-redux';
import { useLocation } from 'react-router-dom';
import {
  BookOpen,
  ChevronDown,
  ChevronUp,
  Send,
  Trash2,
  X,
} from 'lucide-react';
import { chatApi } from '../../api/chatApi';
import { extractErrorMessage } from '../../utils/errorUtils';

const STARTER_QUESTIONS_BY_ROLE = {
  CUSTOMER: [
    'How do I book an appointment?',
    'What is the cancellation cutoff rule?',
    'How does nearby shop search work?',
    'How can I reschedule or review a visit?',
  ],
  SHOP_OWNER: [
    'How do I list and get my shop approved?',
    'How do I add services and assign staff?',
    'How do I configure hours, breaks, and holidays?',
    'How do I add a walk-in appointment?',
  ],
  ADMIN: [
    'How do I review and approve a pending shop?',
    'How do I reject a shop or block a user?',
    'How do I handle customer complaints?',
    'How do I manage shop categories?',
  ],
};

const WELCOME_TEXT_BY_ROLE = {
  CUSTOMER:
    'Hi! I am the SmartSlot Help Assistant. Ask me about finding nearby shops, booking, cancelling, rescheduling, or leaving reviews.',
  SHOP_OWNER:
    'Hi! I am the SmartSlot Shop Owner Assistant. Ask me about setting up your shop, services, staff, working hours, walk-ins, or reviews.',
  ADMIN:
    'Hi! I am the SmartSlot Admin Assistant. Ask me about approving shops, managing users, handling complaints, or configuring categories.',
};

function buildWelcomeMessage(role) {
  return {
    id: `welcome-${role}`,
    role: 'assistant',
    text: WELCOME_TEXT_BY_ROLE[role] || WELCOME_TEXT_BY_ROLE.CUSTOMER,
    sources: [],
  };
}

function renderInline(text) {
  const parts = String(text).split(/(\*\*[^*]+\*\*|\*[^*\n]+\*|`[^`]+`)/g);
  return parts.map((part, idx) => {
    if (part.startsWith('**') && part.endsWith('**')) {
      return (
        <strong key={idx} className="font-semibold text-slate-900">
          {part.slice(2, -2)}
        </strong>
      );
    }
    if (part.startsWith('*') && part.endsWith('*') && part.length > 2) {
      return (
        <em key={idx} className="italic text-slate-600">
          {renderInline(part.slice(1, -1))}
        </em>
      );
    }
    if (part.startsWith('`') && part.endsWith('`')) {
      return (
        <code
          key={idx}
          className="rounded bg-slate-100 px-1 py-0.5 font-mono text-[11px] text-brand-indigo"
        >
          {part.slice(1, -1)}
        </code>
      );
    }
    return part;
  });
}

function MessageText({ text }) {
  const lines = String(text || '').split(/\r?\n/);
  return (
    <div className="space-y-1.5 leading-relaxed">
      {lines.map((line, idx) => {
        const trimmed = line.trim();
        if (!trimmed) return <div key={idx} className="h-1" />;
        if (/^#{1,4}\s+/.test(trimmed)) {
          return (
            <p key={idx} className="pt-1 text-xs font-bold text-slate-900">
              {renderInline(trimmed.replace(/^#{1,4}\s+/, ''))}
            </p>
          );
        }
        if (/^[-*•]\s+/.test(trimmed)) {
          return (
            <div key={idx} className="flex gap-1.5 pl-1">
              <span className="mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full bg-brand-teal" />
              <span>{renderInline(trimmed.replace(/^[-*•]\s+/, ''))}</span>
            </div>
          );
        }
        const numMatch = trimmed.match(/^(\d+)\.\s+(.*)$/);
        if (numMatch) {
          return (
            <div key={idx} className="flex gap-1.5 pl-1">
              <span className="shrink-0 font-semibold text-brand-violet">{numMatch[1]}.</span>
              <span>{renderInline(numMatch[2])}</span>
            </div>
          );
        }
        return <p key={idx}>{renderInline(line)}</p>;
      })}
    </div>
  );
}

const TYPE_TICK_MS = 28; // smooth ChatGPT-like pacing per token slice

function splitIntoSmoothSlices(text) {
  // Split into word-with-space chunks so typing feels natural and readable
  return String(text).match(/\S+\s*|\s+/g) || [String(text)];
}

export default function ChatWidget() {
  const { pathname } = useLocation();
  const isStaffPortal = pathname === '/staff' || pathname.startsWith('/staff/');
  const { user, isAuthenticated } = useSelector((state) => state.auth);
  const activeRole = user?.role && STARTER_QUESTIONS_BY_ROLE[user.role] ? user.role : 'CUSTOMER';
  const starterQuestions = STARTER_QUESTIONS_BY_ROLE[activeRole];

  const [open, setOpen] = useState(false);
  const [messages, setMessages] = useState(() => [buildWelcomeMessage(activeRole)]);
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [expandedSources, setExpandedSources] = useState({});
  const [historyLoading, setHistoryLoading] = useState(false);
  const scrollRef = useRef(null);
  const inputRef = useRef(null);
  const streamAbortRef = useRef(null);
  const typingQueueRef = useRef([]);
  const typingTimerRef = useRef(null);
  const streamDoneRef = useRef(false);
  const historyLoadedForRef = useRef(null);

  const stopTyping = () => {
    if (typingTimerRef.current) {
      clearInterval(typingTimerRef.current);
      typingTimerRef.current = null;
    }
    typingQueueRef.current = [];
    streamDoneRef.current = false;
  };

  // Reset UI when user account or role changes
  useEffect(() => {
    streamAbortRef.current?.abort();
    streamAbortRef.current = null;
    stopTyping();
    setSending(false);
    setMessages([buildWelcomeMessage(activeRole)]);
    setExpandedSources({});
    historyLoadedForRef.current = null;
  }, [activeRole, user?.id]);

  // Restore saved conversation from PostgreSQL ChatMemory the first time the widget opens
  useEffect(() => {
    if (!open || !isAuthenticated || !user?.id || isStaffPortal) return;
    if (historyLoadedForRef.current === user.id) return;
    historyLoadedForRef.current = user.id;

    let cancelled = false;
    setHistoryLoading(true);
    chatApi
      .getHistory('default')
      .then((rows) => {
        if (cancelled || !Array.isArray(rows) || rows.length === 0) return;
        const restored = rows.map((m, idx) => ({
          id: `hist-${idx}-${Date.now()}`,
          role: m.role === 'user' ? 'user' : 'assistant',
          text: m.text || '',
          sources: [],
        }));
        setMessages([buildWelcomeMessage(activeRole), ...restored]);
      })
      .catch(() => {
        // Keep welcome message if history cannot be fetched
      })
      .finally(() => {
        if (!cancelled) setHistoryLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [open, isAuthenticated, isStaffPortal, user?.id, activeRole]);

  useEffect(() => () => {
    streamAbortRef.current?.abort();
    stopTyping();
  }, []);

  useEffect(() => {
    if (open && scrollRef.current) {
      scrollRef.current.scrollTop = scrollRef.current.scrollHeight;
    }
  }, [messages, open, sending]);

  useEffect(() => {
    if (open) {
      setTimeout(() => inputRef.current?.focus(), 80);
    }
  }, [open]);

  const sendQuestion = async (rawText) => {
    const question = rawText.trim();
    if (!question || sending) return;

    const userMsg = { id: `u-${Date.now()}`, role: 'user', text: question };
    const botId = `a-${Date.now() + 1}`;
    const botPlaceholder = {
      id: botId,
      role: 'assistant',
      text: '',
      sources: [],
      streaming: true,
    };

    setMessages((prev) => [...prev, userMsg, botPlaceholder]);
    setInput('');
    setSending(true);

    const controller = new AbortController();
    streamAbortRef.current = controller;
    stopTyping();

    const startDraining = () => {
      if (typingTimerRef.current) return;
      typingTimerRef.current = setInterval(() => {
        if (typingQueueRef.current.length > 0) {
          const nextSlice = typingQueueRef.current.shift();
          setMessages((prev) =>
            prev.map((m) =>
              m.id === botId ? { ...m, text: m.text + nextSlice } : m
            )
          );
        } else if (streamDoneRef.current) {
          stopTyping();
          setMessages((prev) =>
            prev.map((m) => (m.id === botId ? { ...m, streaming: false } : m))
          );
          setSending(false);
        }
      }, TYPE_TICK_MS);
    };

    try {
      await chatApi.askStream(question, {
        signal: controller.signal,
        onSources: (sources) => {
          setMessages((prev) =>
            prev.map((m) => (m.id === botId ? { ...m, sources } : m))
          );
        },
        onToken: (chunk) => {
          typingQueueRef.current.push(...splitIntoSmoothSlices(chunk));
          startDraining();
        },
        onDone: () => {
          streamDoneRef.current = true;
          if (!typingTimerRef.current && typingQueueRef.current.length === 0) {
            setMessages((prev) =>
              prev.map((m) => (m.id === botId ? { ...m, streaming: false } : m))
            );
            setSending(false);
          } else {
            startDraining();
          }
        },
        onError: (message) => {
          stopTyping();
          setMessages((prev) =>
            prev.map((m) =>
              m.id === botId
                ? {
                    ...m,
                    streaming: false,
                    isError: !m.text,
                    text: m.text || message,
                  }
                : m
            )
          );
          setSending(false);
        },
      });
    } catch (err) {
      if (err?.name !== 'AbortError') {
        stopTyping();
        const errText = extractErrorMessage(
          err,
          'Sorry, the help assistant is temporarily unavailable. Please try again shortly.'
        );
        setMessages((prev) =>
          prev.map((m) =>
            m.id === botId
              ? {
                  ...m,
                  streaming: false,
                  isError: true,
                  text: errText,
                }
              : m
          )
        );
        setSending(false);
      }
    } finally {
      if (streamAbortRef.current === controller) {
        streamAbortRef.current = null;
      }
      if (!typingTimerRef.current && typingQueueRef.current.length === 0) {
        setSending(false);
      }
    }
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    sendQuestion(input);
  };

  const handleClear = async () => {
    streamAbortRef.current?.abort();
    streamAbortRef.current = null;
    stopTyping();
    setSending(false);
    setMessages([buildWelcomeMessage(activeRole)]);
    setExpandedSources({});
    try {
      await chatApi.clearHistory('default');
    } catch {
      // Ignore clear errors so UI still resets cleanly
    }
  };

  useEffect(() => {
    if (!isAuthenticated || isStaffPortal) {
      streamAbortRef.current?.abort();
      streamAbortRef.current = null;
      stopTyping();
      setSending(false);
      setOpen(false);
    }
  }, [isAuthenticated, isStaffPortal]);

  const toggleSources = (msgId) => {
    setExpandedSources((prev) => ({ ...prev, [msgId]: !prev[msgId] }));
  };

  if (!isAuthenticated || isStaffPortal) {
    return null;
  }

  return (
    <>
      {!open && (
        <button
          type="button"
          onClick={() => setOpen(true)}
          className="fixed bottom-4 right-4 z-40 flex h-12 w-12 items-center justify-center rounded-full border border-brand-border bg-white p-1.5 shadow-xl shadow-indigo-900/20 transition hover:scale-105 hover:border-brand-violet hover:shadow-2xl focus:outline-none focus:ring-2 focus:ring-brand-violet focus:ring-offset-2 sm:bottom-5 sm:right-5 sm:h-14 sm:w-14 sm:p-2"
          title="SmartSlot Assistant"
          aria-label="Open SmartSlot Assistant"
        >
          <img
            src="/brand/smartslot-icon.svg"
            alt="SmartSlot Assistant"
            className="h-9 w-9 object-contain"
          />
        </button>
      )}

      {open && (
        <div className="fixed inset-x-3 bottom-3 z-50 flex h-[min(560px,calc(100dvh-1.5rem))] flex-col overflow-hidden rounded-2xl border border-brand-border bg-white shadow-2xl sm:inset-x-auto sm:bottom-4 sm:right-4 sm:w-[370px]">
          {/* Header */}
          <div className="flex items-center justify-between bg-brand-indigo px-4 py-3 text-white">
            <div className="flex items-center gap-2.5">
              <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-white p-1">
                <img
                  src="/brand/smartslot-icon.svg"
                  alt="SmartSlot"
                  className="h-6 w-6 object-contain"
                />
              </div>
              <div>
                <p className="text-sm font-bold leading-tight">SmartSlot Assistant</p>
                <p className="text-[11px] text-indigo-200">
                  {historyLoading ? 'Loading conversation...' : 'Remembers this conversation'}
                </p>
              </div>
            </div>
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={handleClear}
                title="Clear conversation"
                className="rounded-lg p-1.5 text-indigo-200 transition hover:bg-white/10 hover:text-white"
              >
                <Trash2 className="h-4 w-4" />
              </button>
              <button
                type="button"
                onClick={() => setOpen(false)}
                title="Close chat"
                className="rounded-lg p-1.5 text-indigo-200 transition hover:bg-white/10 hover:text-white"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
          </div>

          {/* Messages */}
          <div ref={scrollRef} className="flex-1 space-y-3 overflow-y-auto bg-brand-canvas p-4">
            {messages.map((msg) => {
              const isUser = msg.role === 'user';
              const showSources = Boolean(expandedSources[msg.id]);
              return (
                <div key={msg.id} className={`flex flex-col ${isUser ? 'items-end' : 'items-start'}`}>
                  <div
                    className={`max-w-[88%] rounded-2xl px-3.5 py-2.5 text-xs shadow-sm ${
                      isUser
                        ? 'rounded-br-sm bg-brand-violet text-white'
                        : msg.isError
                          ? 'rounded-bl-sm border border-rose-200 bg-rose-50 text-rose-700'
                          : 'rounded-bl-sm border border-brand-border bg-white text-slate-700'
                    }`}
                  >
                    {isUser ? (
                      msg.text
                    ) : msg.streaming && !msg.text ? (
                      <div className="inline-flex items-center gap-1.5 text-slate-500">
                        <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-brand-violet" />
                        <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-brand-violet [animation-delay:120ms]" />
                        <span className="h-1.5 w-1.5 animate-bounce rounded-full bg-brand-violet [animation-delay:240ms]" />
                        <span className="ml-1">Searching docs...</span>
                      </div>
                    ) : (
                      <>
                        <MessageText text={msg.text} />
                        {msg.streaming && (
                          <span className="ml-0.5 inline-block h-3.5 w-1.5 animate-pulse rounded-sm bg-brand-violet align-middle" />
                        )}
                      </>
                    )}
                  </div>

                  {!isUser && !msg.streaming && msg.sources?.length > 0 && (
                    <div className="mt-1 max-w-[88%]">
                      <button
                        type="button"
                        onClick={() => toggleSources(msg.id)}
                        className="inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-semibold text-slate-500 transition hover:bg-slate-200/70 hover:text-brand-indigo"
                      >
                        <BookOpen className="h-3 w-3 text-brand-teal" />
                        {msg.sources.length} source{msg.sources.length === 1 ? '' : 's'} retrieved
                        {showSources ? (
                          <ChevronUp className="h-3 w-3" />
                        ) : (
                          <ChevronDown className="h-3 w-3" />
                        )}
                      </button>
                      {showSources && (
                        <div className="mt-1 space-y-1.5 rounded-xl border border-slate-200 bg-white p-2 text-[10px] text-slate-600">
                          {msg.sources.map((src, i) => (
                            <div key={i} className="border-b border-slate-100 pb-1 last:border-b-0 last:pb-0">
                              <div className="flex items-center justify-between gap-2">
                                <span className="truncate font-semibold text-brand-indigo">
                                  {src.section}
                                </span>
                                <span className="shrink-0 rounded bg-teal-50 px-1.5 py-0.5 font-mono text-[9px] font-semibold text-teal-700">
                                  {Math.round((src.score || 0) * 100)}%
                                </span>
                              </div>
                              <p className="mt-0.5 line-clamp-2 text-slate-500">{src.excerpt}</p>
                            </div>
                          ))}
                        </div>
                      )}
                    </div>
                  )}
                </div>
              );
            })}

            {messages.length === 1 && !sending && (
              <div className="space-y-1.5 pt-1">
                <p className="text-[11px] font-semibold text-slate-500">Try asking:</p>
                <div className="flex flex-wrap gap-1.5">
                  {starterQuestions.map((q) => (
                    <button
                      key={q}
                      type="button"
                      onClick={() => sendQuestion(q)}
                      className="rounded-full border border-indigo-200 bg-white px-2.5 py-1 text-[11px] font-medium text-brand-indigo transition hover:border-brand-violet hover:bg-indigo-50"
                    >
                      {q}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>

          {/* Input */}
          <form onSubmit={handleSubmit} className="flex items-center gap-2 border-t border-brand-border bg-white p-3">
            <input
              ref={inputRef}
              type="text"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="Ask how to use SmartSlot..."
              maxLength={1000}
              disabled={sending}
              className="input-field flex-1 rounded-full px-3.5 py-2 text-xs"
            />
            <button
              type="submit"
              disabled={!input.trim() || sending}
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-brand-violet text-white transition hover:bg-brand-indigo disabled:cursor-not-allowed disabled:opacity-40"
              aria-label="Send message"
            >
              <Send className="h-4 w-4" />
            </button>
          </form>
        </div>
      )}
    </>
  );
}
