import { esc, fmt } from '../core/format.js';
import { highlight } from '../core/highlight.js';
import { P, Q } from './store.js';
import { understanding } from './topics.js';

/* The page around every App courses view: a tab row (courses, review, quiz, endless, playground) with the streak and
   XP, a title, then the work area (code with Run and Edit, and its output) beside the panel that asks the question
   or sums up the view. On a phone the panel comes under the code. */

const root = /** @type {HTMLElement} */ (document.getElementById('ac'));
root.innerHTML = '<nav class="ac-nav" aria-label="App courses"></nav>' +
  '<header class="ac-head"><p class="eyebrow ac-crumb"></p><h1 class="ac-title"></h1><p class="ac-status"></p></header>' +
  '<div class="ac-body"><section class="ac-work" aria-label="Code">' +
  '<div class="ac-bar" hidden><span class="ac-file"></span><span class="ac-tools"></span></div><div class="ac-ed" tabindex="-1"></div>' +
  '<div class="ac-out" hidden><div class="ac-out-h"><b>Output</b><span class="r"></span></div><pre aria-live="polite"></pre></div></section>' +
  '<aside class="ac-side"><h2 class="ph"></h2><div class="body"></div><div class="foot"></div></aside></div>';
const $ = (/** @type {string} */ s) => /** @type {HTMLElement} */ (root.querySelector(s));
export const U = {
  root, nav: $('.ac-nav'), crumb: $('.ac-crumb'), title: $('.ac-title'), status: $('.ac-status'),
  bar: $('.ac-bar'), file: $('.ac-file'), tools: $('.ac-tools'), ed: $('.ac-ed'), out: $('.ac-out'), term: $('.ac-out pre'), termR: $('.ac-out .r'),
  side: $('.ac-side'), sideH: $('.ac-side .ph'), sideB: $('.ac-side .body'), sideF: $('.ac-side .foot'),
};
export const go = (/** @type {string} */ h) => { location.hash = h; };

/* keys: Ctrl+Enter runs; other keys go to the current view */
/** @type {{ handler: ((e: KeyboardEvent) => void) | null, runner: (() => void) | null }} */
export const keys = { handler: null, runner: null };
document.addEventListener('keydown', (e) => {
  if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') { if (keys.runner) { e.preventDefault(); keys.runner(); } return; }
  if (!keys.handler || e.ctrlKey || e.metaKey || e.altKey) return;
  const t = /** @type {HTMLElement} */ (e.target);
  if (t.matches && t.matches('textarea')) return;
  const typing = t.matches && t.matches('input[type="text"], input[type="file"], select');
  if (typing && e.key !== 'Enter') return;
  keys.handler(e);
});

/** The tab row; [where] is the current tab (home, course, review, quiz, endless, play). @param {string} [where] */
let curTab = '';
export function nav(where) {
  curTab = where || '';
  const due = P.due().length, st = P.streak(), log = Q.answers();
  const tab = (/** @type {string} */ id, /** @type {string} */ href, /** @type {string} */ label, /** @type {string} */ extra) =>
    '<a href="' + href + '"' + (where === id ? ' aria-current="page"' : '') + '>' + label + (extra ? ' <span class="cnt">' + extra + '</span>' : '') + '</a>';
  U.nav.innerHTML = '<div class="tabs">' + tab('home', '#', 'Courses', '') + tab('review', '#review', 'Review', due ? String(due) : '') +
    tab('quiz', '#quiz', 'Quiz', log.length ? Math.round(100 * understanding(log)) + '%' : '') + tab('endless', '#endless=all', 'Endless', '') + tab('play', '#play', 'Playground', '') + '</div>' +
    '<span class="ac-prog" title="Streak, lessons today against your daily goal, and XP">' + (st ? '&#9650; ' + st + (st === 1 ? ' day' : ' days') : 'No streak') +
    ' &middot; ' + Math.min(P.doneToday(), 99) + '/' + P.goal() + ' today &middot; ' + P.xp() + ' XP</span>';
}
/** The page title, and the path above it (HTML). @param {string} title @param {string} [crumb] */
export function head(title, crumb) {
  U.title.innerHTML = title;
  U.crumb.innerHTML = crumb || '';
  U.crumb.hidden = !crumb;
  const plain = title.replace(/<[^>]*>/g, '').replace(/&middot;/g, '·').replace(/&amp;/g, '&');
  document.title = plain === 'App courses' ? plain : plain + ' | App courses';
}
/** The file name over the code, or none (no bar). Clears the Run and Edit buttons. @param {string} [file] */
export function tabs(file) {
  U.bar.hidden = !file;
  U.ed.hidden = false;
  U.file.textContent = file || '';
  U.tools.innerHTML = '';
  U.tools.onclick = null;
  keys.runner = null;
}
/** The panel: a heading, a body and a row of buttons (all HTML). @param {string} title @param {string} [body] @param {string} [foot] */
export function side(title, body, foot) {
  U.sideH.innerHTML = title;
  U.sideB.innerHTML = body || '';
  U.sideF.innerHTML = foot || '';
  U.sideF.hidden = !foot;
  U.sideF.onclick = null;
}
/** The line under the title: what to do now, the step, keys. [left] is no longer shown. @param {string} _left @param {string} [right] */
export function status(_left, right) {
  U.status.innerHTML = right || '';
  nav(curTab);                 // the review count, streak and XP may have changed
}

/* ---------------- output and running code on Compiler Explorer ---------------- */
const HEADERS = ['iostream', 'string', 'vector', 'memory', 'utility', 'algorithm', 'numeric', 'map', 'set', 'unordered_map', 'unordered_set',
  'optional', 'variant', 'functional', 'string_view', 'array', 'type_traits', 'cstring', 'climits', 'cstdint', 'stdexcept', 'limits',
  'list', 'deque', 'span', 'tuple', 'sstream', 'iterator', 'thread', 'mutex', 'atomic', 'future', 'concepts', 'chrono',
  'condition_variable', 'shared_mutex', 'exception', 'typeinfo', 'initializer_list', 'cmath', 'cassert', 'cstdlib', 'cstdio', 'iomanip', 'queue', 'stack', 'bitset', 'regex']
  .map((h) => '#include <' + h + '>');
const COMPILER = 'g132';
export const FLAGS = '-std=c++20 -O1 -pthread';
const stripAnsi = (/** @type {string} */ s) => s.replace(/\x1b\[[0-9;]*[mK]/g, '');
/**
 * Compiles and runs a snippet: common headers are added, and a main() around it when it has none.
 * @param {string} src @returns {Promise<{ built: boolean, timedOut: boolean, exit: number, errors: string[], stdout: string, stderr: string }>}
 */
async function compileRun(src) {
  const hasMain = /\bint\s+main\s*\(/.test(src);
  const text = HEADERS.join('\n') + '\n' + (hasMain ? src : 'int main() {\n' + src + '\n}') + '\n';
  const offset = HEADERS.length + (hasMain ? 0 : 1);
  const r = await fetch('https://godbolt.org/api/compiler/' + COMPILER + '/compile', {
    method: 'POST', headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({ source: text, lang: 'c++', options: { userArguments: FLAGS, executeParameters: { args: [], stdin: '' },
      compilerOptions: { executorRequest: true }, filters: { execute: true }, tools: [], libraries: [] }, allowStoreCodeDebug: false }),
  });
  if (!r.ok) throw new Error('Compiler Explorer answered ' + r.status);
  const j = await r.json();
  const lines = (/** @type {any[]} */ a) => (a || []).map((x) => stripAnsi(x.text));
  const fixLines = (/** @type {string} */ s) => s.replace(/(?:<source>|example\.cpp|\/app\/example\.cpp):(\d+)(:\d+)?/g, (m, l, c) => 'main.cpp:' + Math.max(1, l - offset) + (c || ''));
  const build = j.buildResult || j;
  const built = build.code === 0;
  return {
    built, timedOut: !!j.timedOut, exit: j.code,
    errors: built ? [] : lines(build.stderr).map(fixLines).filter((l) => !/^In file included|^\s*$/.test(l)).slice(0, 18),
    stdout: built ? lines(j.stdout).join('\n') : '', stderr: built ? lines(j.stderr).join('\n') : '',
  };
}

/** Shows the output panel with [html], or hides it (no argument). @param {string|null} [html] @param {string} [label] */
export function term(html, label) {
  U.out.hidden = html == null;
  U.term.innerHTML = html == null ? '' : html;
  U.termR.textContent = label || '';
}
/** What a program prints. @param {string} out */
export const run = (out) => out === '' ? '<span class="dim">(prints nothing)</span>' : esc(out);
export const ceText = '<span class="err">error: the program does not compile</span>';
const cmd = (/** @type {boolean} */ andRun) => '<span class="dim">$ g++ ' + esc(FLAGS) + ' main.cpp' + (andRun ? ' &amp;&amp; ./main' : '') + '</span>\n';

/** Shows a real compile and run. @param {Awaited<ReturnType<typeof compileRun>>} res */
function showRun(res) {
  let h = cmd(res.built);
  if (!res.built) h += '<span class="err">' + esc(res.errors.join('\n') || 'compilation failed') + '</span>\n';
  else {
    if (res.stdout) h += esc(res.stdout) + '\n';
    if (res.stderr) h += '<span class="err">' + esc(res.stderr) + '</span>\n';
    if (!res.stdout && !res.stderr) h += '<span class="dim">(prints nothing)</span>\n';
    if (res.timedOut) h += '<span class="err">stopped: it ran too long</span>\n';
    else if (res.exit) h += '<span class="dim">exit code ' + res.exit + '</span>\n';
  }
  term(h, 'g++ 13.2 on Compiler Explorer');
}
/** Compiles and runs [src] on Compiler Explorer and shows the result; null when it could not be reached. @param {string} src */
export async function runSource(src) {
  term(cmd(true) + '<span class="dim">compiling on Compiler Explorer...</span>', 'running');
  try { const res = await compileRun(src); showRun(res); return res; }
  catch (e) { term('<span class="err">Could not reach Compiler Explorer. Running code needs a network connection.</span>', 'offline'); return null; }
}

/* ---------------- code ---------------- */
/** Code with line numbers. opts: cur (the paused line, 0-based), chg (Set of changed lines), edit {line}, slot (line).
    @param {string} src @param {{ cur?: number, chg?: Set<number>, edit?: { line: number }, slot?: number }} [opts] */
export function codeView(src, opts) {
  const o = opts || {};
  return '<div class="code-view">' + src.split('\n').map((l, k) => {
    const cls = (k === o.cur ? ' cur' : '') + (o.chg && o.chg.has(k) ? ' chg' : '') + (o.edit && o.edit.line === k ? ' ed' : '') + (o.slot === k ? ' slot' : '');
    let t;
    if (o.edit && o.edit.line === k) t = '<span style="white-space:pre">' + esc((l.match(/^\s*/) || [''])[0]) + '</span><input type="text" spellcheck="false" autocomplete="off" autocapitalize="off" aria-label="The line to fix">';
    else if (o.slot === k) t = '<span class="slot-box" aria-label="Your code"></span>';
    else t = highlight(l) || ' ';
    return '<div class="row' + cls + '"' + (k === o.cur ? ' aria-current="step"' : '') + '><span class="g" aria-hidden="true">' + (k + 1) + '</span><span class="t">' + t + '</span></div>';
  }).join('') + '</div>';
}
/** A plain-text editor with line numbers; Tab indents. Calls onChange(text). @param {string} src @param {(t: string) => void} [onChange] */
export function codeEditor(src, onChange) {
  U.ed.innerHTML = '<div class="code-edit"><pre class="g" aria-hidden="true"></pre><textarea spellcheck="false" autocapitalize="off" autocomplete="off" aria-label="Code"></textarea></div>';
  const ta = /** @type {HTMLTextAreaElement} */ (U.ed.querySelector('textarea')), g = /** @type {HTMLElement} */ (U.ed.querySelector('.g'));
  const nums = () => { const n = ta.value.split('\n').length; g.textContent = Array.from({ length: n }, (_, k) => k + 1).join('\n'); ta.rows = n + 1; };
  ta.value = src;
  nums();
  ta.addEventListener('input', () => { nums(); if (onChange) onChange(ta.value); });
  ta.addEventListener('keydown', (e) => {
    if (e.key === 'Tab' && !e.shiftKey) { e.preventDefault(); const a = ta.selectionStart; ta.setRangeText('    ', a, ta.selectionEnd, 'end'); ta.dispatchEvent(new Event('input')); }
  });
  return ta;
}
/**
 * Run and Edit buttons over the code. allowed() says whether they work yet (after the question is answered, so
 * running never gives the answer away).
 * @param {string} src @param {{ allowed: () => boolean, view: (t: string) => void, editable?: boolean }} o
 */
export function codeTools(src, { allowed, view, editable = true }) {
  let text = src, editing = false;
  U.tools.innerHTML = (editable ? '<button type="button" class="btn sm ghost" data-t="edit">Edit</button>' : '') +
    '<button type="button" class="btn sm" data-t="run">&#9654; Run</button>';
  const sync = () => {
    const ok = allowed();
    U.tools.querySelectorAll('button').forEach((b) => { b.disabled = !ok; b.title = ok ? (b.dataset.t === 'run' ? 'Compile and run on Compiler Explorer (Ctrl+Enter)' : 'Edit this code, then run it') : 'Answer first'; });
  };
  keys.runner = () => { if (allowed()) runSource(text); };
  U.tools.onclick = (e) => {
    const b = /** @type {HTMLElement} */ (e.target).closest('button');
    const t = b && b.dataset.t;
    if (!t || !allowed()) return;
    if (t === 'run') runSource(text);
    else if (t === 'edit' && b) {
      editing = !editing;
      b.textContent = editing ? 'Done' : 'Edit';
      if (editing) codeEditor(text, (v) => { text = v; }).focus(); else view(text);
    }
  };
  sync();
  return { sync, text: () => text };
}
/** Paragraphs of lesson text. @param {string} t */
export const para = (t) => t.split(/\n\s*\n/).map((p) => '<p>' + fmt(p).replace(/\n/g, '<br>') + '</p>').join('');
/** A button-styled link. @param {string} href @param {string} label @param {boolean} [ghost] */
export const linkBtn = (href, label, ghost) => '<a class="btn' + (ghost ? ' ghost' : '') + '" href="' + href + '">' + label + '</a>';
