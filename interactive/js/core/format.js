import { highlight } from './highlight.js';

/** Escaping and the small inline markup used in quiz data: `code` and **bold**. */
export const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
export const fmt = (t) => esc(t).replace(/`([^`]+)`/g, '<code>$1</code>').replace(/\*\*([^*]+)\*\*/g, '<b>$1</b>');

export function dedent(t) {
  const ls = t.split('\n');
  let m = Infinity;
  ls.forEach((l) => { if (l.trim()) m = Math.min(m, l.match(/^[ \t]*/)[0].length); });
  return !isFinite(m) || m === 0 ? t : ls.map((l) => l.slice(m)).join('\n');
}
export const clean = (t) => dedent(t.replace(/^\s*\n/, '').replace(/\s+$/, ''));

/* ---------------- C++ puzzles (questions from CppQuiz.org, CC BY-SA 4.0) ---------------- */
/* A small subset of Markdown: paragraphs, "- " lists, "> " quotes, fenced code, `code`, **bold**, *italic* and links. */
export function mdLite(src) {
  const inline = (s) => esc(s).replace(/`([^`]+)`/g, '<code>$1</code>').replace(/\*\*([^*]+)\*\*/g, '<b>$1</b>')
    .replace(/(^|[\s(])\*([^*\s][^*]*)\*(?=[\s).,;:]|$)/g, '$1<i>$2</i>')
    .replace(/\[([^\]]+)\]\((https?:\/\/[^)\s]+)\)/g, '<a href="$2" target="_blank" rel="noopener">$1</a>');
  const lines = src.replace(/\r\n/g, '\n').split('\n');
  const out = [];
  let i = 0;
  while (i < lines.length) {
    const l = lines[i];
    if (/^```/.test(l)) {
      const code = [];
      i++;
      while (i < lines.length && !/^```/.test(lines[i])) code.push(lines[i++]);
      i++;
      out.push('<figure class="code"><pre><code>' + highlight(code.join('\n')) + '</code></pre></figure>');
    } else if (/^>/.test(l)) {
      const paras = [[]];
      while (i < lines.length && /^>/.test(lines[i])) {
        const t = lines[i].replace(/^>\s?/, '');
        if (!t.trim()) paras.push([]); else paras[paras.length - 1].push(t);
        i++;
      }
      out.push('<blockquote>' + paras.filter((p) => p.length).map((p) => '<p>' + inline(p.join(' ')) + '</p>').join('') + '</blockquote>');
    } else if (/^\s*[-*] /.test(l)) {
      const items = [];
      while (i < lines.length && /^\s*[-*] /.test(lines[i])) items.push('<li>' + inline(lines[i++].replace(/^\s*[-*] /, '')) + '</li>');
      out.push('<ul>' + items.join('') + '</ul>');
    } else if (!l.trim()) {
      i++;
    } else {
      const para = [];
      while (i < lines.length && lines[i].trim() && !/^(```|>|\s*[-*] )/.test(lines[i])) para.push(lines[i++]);
      out.push('<p>' + inline(para.join(' ')) + '</p>');
    }
  }
  return out.join('\n');
}
