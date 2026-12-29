import React, { useEffect, useMemo, useRef, useState } from 'react';
import { BookOpen, Search, X } from 'lucide-react';
import helpGuideRaw from '../../assets/docs/USER_HELP_GUIDE.md?raw';

function slugify(title) {
  return String(title)
    .toLowerCase()
    .replace(/[^a-z0-9\s-]/g, '')
    .trim()
    .replace(/\s+/g, '-');
}

function parseMarkdownSections(markdown) {
  const lines = String(markdown || '').split(/\r?\n/);
  const sections = [];
  let current = null;

  for (const line of lines) {
    if (line.startsWith('## ')) {
      const title = line.slice(3).trim();
      if (title.toLowerCase() === 'table of contents') {
        current = null;
        continue;
      }
      current = { id: slugify(title), title, lines: [] };
      sections.push(current);
      continue;
    }
    if (current) {
      current.lines.push(line);
    }
  }
  return sections;
}

function renderInline(text) {
  const tokens = String(text).split(/(\*\*[^*]+\*\*|\*[^*]+\*|`[^`]+`|\[[^\]]+\]\([^)]+\))/g);
  return tokens.map((token, idx) => {
    if (token.startsWith('**') && token.endsWith('**')) {
      return (
        <strong key={idx} className="font-semibold text-slate-900">
          {token.slice(2, -2)}
        </strong>
      );
    }
    if (token.startsWith('*') && token.endsWith('*') && token.length > 2) {
      return (
        <em key={idx} className="italic text-slate-700">
          {token.slice(1, -1)}
        </em>
      );
    }
    if (token.startsWith('`') && token.endsWith('`')) {
      return (
        <code
          key={idx}
          className="rounded bg-slate-100 px-1.5 py-0.5 font-mono text-[12px] text-brand-indigo"
        >
          {token.slice(1, -1)}
        </code>
      );
    }
    const linkMatch = token.match(/^\[([^\]]+)\]\(([^)]+)\)$/);
    if (linkMatch) {
      return (
        <span key={idx} className="font-medium text-brand-violet">
          {linkMatch[1]}
        </span>
      );
    }
    return token;
  });
}

function MarkdownBlocks({ lines }) {
  const blocks = [];
  let i = 0;

  while (i < lines.length) {
    const raw = lines[i];
    const trimmed = raw.trim();

    if (!trimmed || trimmed === '---') {
      i += 1;
      continue;
    }

    if (trimmed.startsWith('### ')) {
      blocks.push(
        <h3 key={`h3-${i}`} className="mt-5 mb-2 text-base font-bold text-slate-900">
          {renderInline(trimmed.slice(4))}
        </h3>
      );
      i += 1;
      continue;
    }

    if (trimmed.startsWith('> ')) {
      const quoteLines = [];
      while (i < lines.length && lines[i].trim().startsWith('> ')) {
        quoteLines.push(lines[i].trim().slice(2));
        i += 1;
      }
      blocks.push(
        <div
          key={`q-${i}`}
          className="my-3 rounded-xl border-l-4 border-brand-violet bg-indigo-50/50 px-4 py-3 text-sm text-slate-700"
        >
          {quoteLines.map((ql, qi) => (
            <p key={qi}>{renderInline(ql)}</p>
          ))}
        </div>
      );
      continue;
    }

    if (trimmed.startsWith('|') && i + 1 < lines.length && /^\|[\s:|-]+\|/.test(lines[i + 1].trim())) {
      const parseRow = (r) =>
        r
          .trim()
          .replace(/^\|/, '')
          .replace(/\|$/, '')
          .split('|')
          .map((c) => c.trim());

      const headers = parseRow(lines[i]);
      i += 2; // skip header + separator
      const rows = [];
      while (i < lines.length && lines[i].trim().startsWith('|')) {
        rows.push(parseRow(lines[i]));
        i += 1;
      }
      blocks.push(
        <div key={`t-${i}`} className="my-3 overflow-x-auto rounded-xl border border-brand-border">
          <table className="min-w-full divide-y divide-slate-100 text-left text-xs">
            <thead className="bg-slate-50 font-semibold uppercase tracking-wide text-slate-500">
              <tr>
                {headers.map((h, hi) => (
                  <th key={hi} className="px-3.5 py-2.5">
                    {renderInline(h)}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 bg-white text-slate-700">
              {rows.map((row, ri) => (
                <tr key={ri}>
                  {row.map((cell, ci) => (
                    <td key={ci} className="px-3.5 py-2.5 align-top">
                      {renderInline(cell)}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      );
      continue;
    }

    if (/^[-*]\s+/.test(trimmed)) {
      const items = [];
      while (i < lines.length && /^\s*[-*]\s+/.test(lines[i])) {
        items.push(lines[i].replace(/^\s*[-*]\s+/, ''));
        i += 1;
      }
      blocks.push(
        <ul key={`ul-${i}`} className="my-2 list-disc space-y-1.5 pl-5 text-sm text-slate-700">
          {items.map((item, ii) => (
            <li key={ii}>{renderInline(item)}</li>
          ))}
        </ul>
      );
      continue;
    }

    if (/^\d+\.\s+/.test(trimmed)) {
      const items = [];
      while (i < lines.length && /^\s*\d+\.\s+/.test(lines[i])) {
        items.push(lines[i].replace(/^\s*\d+\.\s+/, ''));
        i += 1;
      }
      blocks.push(
        <ol key={`ol-${i}`} className="my-2 list-decimal space-y-1.5 pl-5 text-sm text-slate-700">
          {items.map((item, ii) => (
            <li key={ii}>{renderInline(item)}</li>
          ))}
        </ol>
      );
      continue;
    }

    blocks.push(
      <p key={`p-${i}`} className="my-2 text-sm leading-relaxed text-slate-700">
        {renderInline(trimmed)}
      </p>
    );
    i += 1;
  }

  return blocks;
}

export default function HelpGuidePage() {
  const sections = useMemo(() => parseMarkdownSections(helpGuideRaw), []);
  const [search, setSearch] = useState('');
  const [activeId, setActiveId] = useState(sections[0]?.id || '');
  const tocRefs = useRef({});
  const manualScrollLockRef = useRef(false);
  const manualScrollTimerRef = useRef(null);

  const filteredSections = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return sections;
    return sections.filter(
      (s) =>
        s.title.toLowerCase().includes(q) ||
        s.lines.some((line) => line.toLowerCase().includes(q))
    );
  }, [sections, search]);

  useEffect(() => {
    if (filteredSections.length === 0) return undefined;

    if (!filteredSections.some((s) => s.id === activeId)) {
      setActiveId(filteredSections[0].id);
    }

    const updateActiveOnScroll = () => {
      if (manualScrollLockRef.current) return;

      // Ensure the last section activates when scrolled to the bottom
      const nearBottom =
        window.innerHeight + window.scrollY >= document.documentElement.scrollHeight - 40;
      if (nearBottom) {
        setActiveId(filteredSections[filteredSections.length - 1].id);
        return;
      }

      // Pick the last section whose top has passed the sticky header offset
      const offset = 130;
      let currentId = filteredSections[0].id;
      for (const section of filteredSections) {
        const el = document.getElementById(section.id);
        if (!el) continue;
        if (el.getBoundingClientRect().top <= offset) {
          currentId = section.id;
        } else {
          break;
        }
      }
      setActiveId(currentId);
    };

    window.addEventListener('scroll', updateActiveOnScroll, { passive: true });
    updateActiveOnScroll();
    return () => window.removeEventListener('scroll', updateActiveOnScroll);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [filteredSections]);

  useEffect(() => {
    const btn = tocRefs.current[activeId];
    if (btn && typeof btn.scrollIntoView === 'function') {
      btn.scrollIntoView({ block: 'nearest' });
    }
  }, [activeId]);

  useEffect(() => () => {
    if (manualScrollTimerRef.current) clearTimeout(manualScrollTimerRef.current);
  }, []);

  const jumpTo = (id) => {
    setActiveId(id);
    manualScrollLockRef.current = true;
    if (manualScrollTimerRef.current) clearTimeout(manualScrollTimerRef.current);
    manualScrollTimerRef.current = setTimeout(() => {
      manualScrollLockRef.current = false;
    }, 600);

    const el = document.getElementById(id);
    if (el) {
      el.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }
  };

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
      {/* Header */}
      <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
        <div>
          <div className="inline-flex items-center gap-2 rounded-full border border-indigo-200 bg-indigo-50 px-3 py-1 text-xs font-semibold text-brand-indigo">
            <BookOpen className="h-3.5 w-3.5" />
            SmartSlot Documentation
          </div>
          <h1 className="mt-2 text-2xl font-extrabold text-slate-900 sm:text-3xl">
            User Help Guide
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Step-by-step instructions for Customers, Shop Owners, and Admins — prefer quick answers? Click the <strong>SmartSlot assistant</strong> icon in the bottom-right corner.
          </p>
        </div>

        <div className="relative w-full sm:w-72">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search help topics..."
            className="input-field py-2 pl-9 pr-8 text-sm"
          />
          {search && (
            <button
              type="button"
              onClick={() => setSearch('')}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
              aria-label="Clear search"
            >
              <X className="h-4 w-4" />
            </button>
          )}
        </div>
      </div>

      {/* Layout */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        {/* Sidebar Table of Contents */}
        <aside className="lg:col-span-3">
          <div className="card sticky top-20 p-4">
            <p className="mb-2.5 text-xs font-bold uppercase tracking-wider text-slate-400">
              Contents ({filteredSections.length})
            </p>
            <nav className="max-h-[65vh] space-y-1 overflow-y-auto pr-1">
              {filteredSections.map((section) => (
                <button
                  key={section.id}
                  ref={(el) => {
                    tocRefs.current[section.id] = el;
                  }}
                  type="button"
                  onClick={() => jumpTo(section.id)}
                  className={`block w-full rounded-lg border-l-2 px-2.5 py-1.5 text-left text-xs font-medium transition ${
                    activeId === section.id
                      ? 'border-brand-violet bg-indigo-50 font-semibold text-brand-violet'
                      : 'border-transparent text-slate-600 hover:bg-slate-50 hover:text-slate-900'
                  }`}
                >
                  {section.title}
                </button>
              ))}
            </nav>
          </div>
        </aside>

        {/* Main Content */}
        <div className="space-y-5 lg:col-span-9">
          {filteredSections.length === 0 ? (
            <div className="card p-10 text-center text-sm text-slate-500">
              No help sections matched &ldquo;{search}&rdquo;. Try a different keyword or ask the <strong>SmartSlot assistant</strong>.
            </div>
          ) : (
            filteredSections.map((section) => (
              <section
                key={section.id}
                id={section.id}
                className="card scroll-mt-24 p-6"
              >
                <h2 className="border-b border-slate-100 pb-3 text-lg font-extrabold text-brand-indigo">
                  {section.title}
                </h2>
                <div className="mt-3">
                  <MarkdownBlocks lines={section.lines} />
                </div>
              </section>
            ))
          )}
        </div>
      </div>
    </div>
  );
}
