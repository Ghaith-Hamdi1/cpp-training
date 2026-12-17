import { esc, fmt, mdLite } from '../core/format.js';
import { highlight } from '../core/highlight.js';
import { today, dayOf } from '../progress/days.js';
import { A, ensure, ensureAll, itemStep, nodeOfItem, KIND, RESULTS, supText } from './data.js';
import { get, put, P, Q, when } from './store.js';
import { U, keys, nav, head, tabs, side, status, term, go, linkBtn } from './shell.js';
import { STEPS, toTop } from './steps.js';
import { family, makeGen, showOutput } from './endless.js';
import { topics, topicById, mastery, topicMastery, reviseNext, missedItems, understanding, UNDERSTANDING, LEVELS, pct, chip, meter } from './topics.js';

/* The quiz: unlimited questions across topics (the app's Quiz). Every answer is recorded in the app's format
   (store.js), with a mastery level per topic and lesson, the mistakes, and the overall understanding. */

/** @typedef {import('./topics.js').Topic} Topic */
/** @type {Map<string, import('./endless.js').Family[]>} */
const famCache = new Map();
/** A topic's generated-question families (its course must be loaded). @param {Topic} t */
const famsOf = (t) => { if (!famCache.has(t.id)) famCache.set(t.id, A.families.filter((f) => f.section === t.id).map(family)); return /** @type {any[]} */ (famCache.get(t.id)); };

/**
 * Picks the next question, as the app does: topics that need practice come up more often; within a topic, exercises
 * never seen or last answered wrong come first, then the ones not seen for longest; generated questions are mixed in
 * (never one seen before), so it never runs out. With [only], just those exercises.
 * @param {Topic[]} tps @param {Set<string> | null} only
 */
function makePicker(tps, only) {
  const log = Q.answers();
  /** @type {Map<string, { last: number, lastOk: boolean, wrongs: number }>} */
  const state = new Map();
  log.forEach((a) => {
    const s = state.get(a.id) || { last: 0, lastOk: true, wrongs: 0 };
    if (a.t >= s.last) { s.last = a.t; s.lastOk = a.ok; }
    if (!a.ok) s.wrongs++;
    state.set(a.id, s);
  });
  const need = new Map(tps.map((t) => [t.id, topicMastery(t, log).need]));
  /** @type {Set<string>} */ const used = new Set();
  /** @type {Map<string, number>} */ const per = new Map();
  /** @type {Map<string, ReturnType<typeof makeGen>>} */ const gens = new Map();
  const free = (/** @type {Topic} */ t) => t.items.filter((id) => !used.has(id) && (!only || only.has(id)) && itemStep(id));
  /** @template T @param {T[]} list @param {number[]} w @returns {T | null} */
  function weighted(list, w) {
    const total = w.reduce((a, b) => a + b, 0);
    if (!list.length || total <= 0) return null;
    let r = Math.random() * total;
    for (let k = 0; k < list.length; k++) { r -= w[k]; if (r <= 0) return list[k]; }
    return list[list.length - 1];
  }
  function generated(/** @type {Topic} */ t) {
    const fams = famsOf(t);
    if (!fams.length) return null;
    let g = gens.get(t.id);
    if (!g) gens.set(t.id, g = makeGen(fams));
    const v = g.next();
    const opts = v.options.map(showOutput);
    return { kind: 'quiz', id: 'fam:' + v.fam.f.id + ':' + v.combo.join('.') + ':' + v.set, sec: t.id, les: null, gen: true,
      q: { type: 'OUTPUT', prompt: v.fam.f.question, code: v.code, options: opts, answer: v.options.indexOf(v.answer), explanation: v.fam.explain(v.set), raw: v.answer } };
  }
  function pickIn(/** @type {Topic} */ t) {
    const now = Date.now();
    const fr = free(t);
    const unseen = fr.filter((id) => !state.has(id)).length;
    const famShare = only || !famsOf(t).length ? 0 : !fr.length ? 1 : unseen > fr.length / 2 ? 0.25 : 0.45;
    if (Math.random() < famShare) { const g = generated(t); if (g) return g; }
    if (!fr.length) return null;
    const id = /** @type {string} */ (weighted(fr, fr.map((x) => {
      const s = state.get(x);
      return !s ? 3 : !s.lastOk ? 4 + s.wrongs : 0.4 + Math.min(30, (now - s.last) / 86400000) / 5;
    })));
    const n = nodeOfItem.get(id);
    return Object.assign({}, itemStep(id), { sec: t.id, les: n ? n.id : null });
  }
  return {
    next() {
      const live = tps.filter((t) => free(t).length || (!only && famsOf(t).length));
      for (let guard = 0; guard < 20 && live.length; guard++) {
        const t = weighted(live, live.map((x) => (0.35 + (need.get(x.id) || 0)) / (1 + (per.get(x.id) || 0) * 0.8)));
        const step = t && pickIn(t);
        if (!t || !step) continue;
        used.add(step.id);
        per.set(t.id, (per.get(t.id) || 0) + 1);
        return /** @type {any} */ (step);
      }
      return null;
    },
  };
}

/** What a recorded answer was about: the question, its code, the right answer and the explanation (data loaded). @param {any} a */
function viewOf(a) {
  if (a.id.startsWith('fam:')) {
    const f = A.families.find((x) => x.id === a.id.split(':')[1]);
    const fam = f && family(f);
    const set = Math.max(0, Math.min(+a.id.split(':').pop() || 0, fam ? fam.nameSets - 1 : 0));
    return { prompt: f ? f.question : 'What does this print?', code: a.code, right: a.right || '', why: fam ? fmt(fam.explain(set)) : '', kind: 'Generated' };
  }
  const st = /** @type {any} */ (itemStep(a.id));
  if (!st) return null;
  if (st.q) return { prompt: st.q.prompt, code: st.q.code, right: st.q.options[st.q.answer], why: fmt(st.q.explanation), kind: KIND[st.q.type] || 'Question' };
  if (st.f) return { prompt: st.f.prompt, code: st.f.code, right: st.f.accept[0], why: fmt(st.f.explanation), kind: 'Fix the code' };
  if (st.b) return { prompt: st.b.prompt, code: null, right: st.b.answer.join(' ').replace(/ ;/g, ';'), why: fmt(st.b.explanation), kind: 'Build the code' };
  const p = st.p;
  return { prompt: 'According to the C++ standard, what does this program do?', code: p.code,
    right: p.result === 'OK' ? 'It prints: ' + (p.answer === '' ? '(nothing)' : p.answer) : RESULTS[p.result], why: mdLite(supText(p.explanation)), kind: 'CppQuiz puzzle' };
}

/** Days in a row (ending today, or yesterday if none today) with at least one quiz answer. @param {any[]} log */
function quizStreak(log) {
  const days = new Set(log.map((a) => dayOf(a.t)));
  let d = today();
  if (!days.has(d)) d--;
  let n = 0;
  while (days.has(d)) { n++; d--; }
  return n;
}

/** @type {(() => void) | null} */
let quizEnd = null;           // ends the running quiz, or null
U.status.addEventListener('click', (e) => { if (/** @type {HTMLElement} */ (e.target).dataset.a === 'endquiz' && quizEnd) quizEnd(); });
export const stopQuiz = () => { quizEnd = null; };

/** #quiz, #quiz=go:<what>, #quiz=log[:<filter>] @param {string} v */
export function quizRoute(v) {
  if (v.startsWith('go:')) return quizRun(v.slice(3));
  if (v === 'log' || v.startsWith('log:')) return quizLog(v.slice(4));
  quizHome();
}

/* the quiz home: overall understanding, topics with their mastery, revise next, history */
function quizHome() {
  const log = Q.answers(), tps = topics();
  const ms = new Map(tps.map((t) => [t.id, topicMastery(t, log)]));
  const sel = new Set(get('qtopics', []).filter((/** @type {string} */ id) => topicById(id)));
  const all = mastery(log, 0);
  const last100 = mastery(log.slice(-100), 0);
  const quizzed = tps.filter((t) => /** @type {any} */ (ms.get(t.id)).n).length;
  const todayN = log.filter((a) => dayOf(a.t) === today()).length;
  const missed = missedItems(log);
  const rev = reviseNext(log);
  const lvls = /** @type {Array<keyof LEVELS>} */ (['STRONG', 'GOOD', 'SHAKY', 'WEAK', 'FEW', 'NEW']);
  const byLvl = lvls.map((l) => /** @type {[string, number]} */ ([l, tps.filter((t) => /** @type {any} */ (ms.get(t.id)).level === l).length])).filter(([, n]) => n);
  // the last 14 days
  const days = Array.from({ length: 14 }, (_, k) => today() - 13 + k);
  const perDay = new Map(days.map((d) => [d, { n: 0, ok: 0 }]));
  log.forEach((a) => { const x = perDay.get(dayOf(a.t)); if (x) { x.n++; if (a.ok) x.ok++; } });
  const peak = Math.max(1, ...[...perDay.values()].map((x) => x.n));
  nav('quiz');
  head('Quiz', 'App courses');
  tabs();
  term();
  U.ed.innerHTML = '<div class="md wide"><p class="sub">Questions from every topic, as many as you like: they never run out, because generated, compiler-checked programs are mixed in. ' +
    'Weak topics and questions you missed come up more often. Every answer is recorded.</p>' +
    '<div class="qstats">' +
    '<div title="' + UNDERSTANDING + '"><b>' + pct(understanding(log)) + '</b><span>understanding of C++ across all ' + tps.length + ' topics</span></div>' +
    '<div><b>' + log.length + '</b><span>questions answered, ' + todayN + ' today</span></div>' +
    '<div><b>' + (log.length ? all.acc + '%' : '-') + '</b><span>right overall' + (log.length ? ', ' + last100.acc + '% in the last ' + Math.min(100, log.length) : '') + '</span></div>' +
    '<div><b>' + quizzed + '/' + tps.length + '</b><span>topics quizzed, ' + quizStreak(log) + ' day quiz streak</span></div></div>' +
    (byLvl.length ? '<div class="qdist" role="img" aria-label="Topics by level: ' + byLvl.map(([l, n]) => n + ' ' + LEVELS[/** @type {keyof LEVELS} */ (l)].toLowerCase()).join(', ') + '">' +
      byLvl.map(([l, n]) => '<i class="lvl-' + l.toLowerCase() + '" style="flex:' + n + '" title="' + n + ' ' + LEVELS[/** @type {keyof LEVELS} */ (l)].toLowerCase() + '">' + n + (n / tps.length >= 0.15 ? ' ' + LEVELS[/** @type {keyof LEVELS} */ (l)].toLowerCase() : '') + '</i>').join('') + '</div>' : '') +
    '<div class="qdays" role="img" aria-label="Answers in the last 14 days">' + days.map((d) => { const x = /** @type {{ n: number, ok: number }} */ (perDay.get(d));
      return '<span title="' + x.n + ' answered, ' + x.ok + ' right"><i style="height:' + Math.round(100 * x.n / peak) + '%"><em style="height:' + (x.n ? Math.round(100 * x.ok / x.n) : 0) + '%"></em></i></span>'; }).join('') + '</div>' +
    '<h2>Start a quiz</h2><div class="pickrow">' + linkBtn('#quiz=go:all', 'All topics') +
    (rev.length ? linkBtn('#quiz=go:weak', 'Weak topics (' + rev.length + ')', true) : '') +
    (missed.length ? linkBtn('#quiz=go:miss', 'My mistakes (' + missed.length + ')', true) : '') +
    '<button class="btn ghost" type="button" id="qz-sel"' + (sel.size ? '' : ' disabled') + '>Selected topics (' + sel.size + ')</button></div>' +
    '<p class="kind">The quiz goes on until you press <b>End quiz</b> (or <b>Esc</b>). <b>D</b> is Don\'t know.</p>' +
    '<h2>Topics</h2><p class="kind">Tick topics to quiz just those. Open a topic to see its lessons.</p>' +
    A.courses.map((c) => '<div class="qcourse"><h3>' + esc(c.title) + '</h3>' + tps.filter((t) => t.course === c.id).map((t) => {
      const m = /** @type {any} */ (ms.get(t.id));
      const les = t.nodes.filter((/** @type {any} */ n) => n.items.length).map((/** @type {any} */ n) => {
        const lm = mastery(log.filter((a) => a.les === n.id), n.items.length);
        return '<div class="qles"><a href="#lesson=' + encodeURIComponent(n.id) + '">' + esc(n.title) + '</a>' + meter(lm, n.title) + chip(lm) +
          '<span class="qn">' + (lm.n ? lm.right + '/' + lm.n : '') + '</span><span class="qn">' + lm.seen + '/' + lm.total + ' seen</span></div>';
      }).join('');
      return '<div class="qrow"><input type="checkbox" data-t="' + t.id + '"' + (sel.has(t.id) ? ' checked' : '') + ' aria-label="Quiz ' + esc(t.name) + '">' +
        '<details><summary><span class="qname">' + esc(t.name) + '</span>' + meter(m, t.name) + chip(m) +
        '<span class="qn" title="Right / answered">' + (m.n ? m.right + '/' + m.n + ' (' + m.acc + '%)' : '') + '</span>' +
        '<span class="qn" title="Exercises seen">' + m.seen + '/' + m.total + ' seen</span>' +
        '<span class="qn">' + (m.last ? when(m.last) : '') + '</span></summary>' + les +
        '<div class="qles"><a href="#quiz=go:' + t.id + '">Quiz this topic</a><a href="#quiz=log:' + t.id + '">Its answers</a></div></details></div>';
    }).join('') + '</div>').join('') + '</div>';
  const sess = Q.sessions().slice(-12).reverse();
  side('Revise next', (rev.length ? rev.map(([t, m]) =>
    '<p><a href="#quiz=go:' + t.id + '">' + esc(t.name) + '</a><br><span class="kind">' + LEVELS[m.level] + (m.rusty ? ', not quizzed for two weeks' : '') + ', ' + pct(m.score) + '</span></p>').join('')
    : '<p class="kind">Nothing yet. Topics show up here once they have three answers and are weak, shaky or rusty.</p>') +
    '<h3>Recent quizzes</h3>' + (sess.length ? sess.map((x) => '<p>' + when(x.t) + ': <b>' + x.right + '/' + x.n + '</b>' + (x.n ? ' (' + Math.round(100 * x.right / x.n) + '%)' : '') +
      '<br><span class="kind">' + esc(x.secs.map((/** @type {string} */ id) => (topicById(id) || { name: id }).name).slice(0, 4).join(', ') + (x.secs.length > 4 ? ', +' + (x.secs.length - 4) : '')) + '</span></p>').join('')
      : '<p class="kind">No quizzes yet.</p>'),
    linkBtn('#quiz=log', 'Answer log', true) + '<span class="grow"></span>' + linkBtn('#quiz=go:all', 'Start'));
  status('', log.length + ' answers, ' + Q.sessions().length + ' quizzes &middot; Enter to start');
  const selBtn = /** @type {HTMLButtonElement} */ (document.getElementById('qz-sel'));
  U.ed.querySelectorAll('.qrow input').forEach((el) => el.addEventListener('change', () => {
    const b = /** @type {HTMLInputElement} */ (el);
    const s = new Set(get('qtopics', []));
    if (b.checked) s.add(b.dataset.t); else s.delete(b.dataset.t);
    put('qtopics', Array.from(s));
    selBtn.textContent = 'Selected topics (' + s.size + ')';
    selBtn.disabled = !s.size;
  }));
  selBtn.addEventListener('click', () => go('quiz=go:sel'));
  keys.handler = (e) => { if (e.key === 'Enter') go('quiz=go:all'); };
}

/** Runs a quiz. arg: all, weak, miss, sel, or a topic id. It goes on until it is ended. @param {string} arg */
async function quizRun(arg) {
  let tps = topics(), only = /** @type {Set<string> | null} */ (null), label = 'All topics';
  if (arg === 'weak') { tps = reviseNext(Q.answers(), 5).map(([t]) => t); label = 'Weak topics'; }
  else if (arg === 'miss') { const o = new Set(missedItems(Q.answers())); only = o; tps = tps.filter((t) => t.items.some((i) => o.has(i))); label = 'My mistakes'; }
  else if (arg === 'sel') { tps = tps.filter((t) => get('qtopics', []).includes(t.id)); label = tps.length === 1 ? tps[0].name : tps.length + ' topics'; }
  else if (topicById(arg)) { tps = [/** @type {Topic} */ (topicById(arg))]; label = tps[0].name; }
  if (!tps.length) { go('quiz'); return; }
  nav('quiz');
  head('Quiz &middot; ' + esc(label), 'App courses &rsaquo; Quiz');
  await ensure([...new Set(tps.map((t) => t.course))]);
  const picker = makePicker(tps, only);
  const sid = Date.now();
  /** @type {any[]} */
  const mine = [];
  let right = 0, given = '', t0 = 0, recorded = false;
  const hud = () => mine.length + ' answered &middot; ' + right + ' right' + (mine.length ? ' (' + Math.round(100 * right / mine.length) + '%)' : '') +
    ' <button type="button" class="btn sm ghost" data-a="endquiz" title="End the quiz (Esc)">End quiz</button>';
  /** @type {import('./steps.js').Ctx} */
  const ctx = { once: true, give: (t) => { given = t; }, status: (extra) => status('', (extra ? extra + ' &middot; ' : '') + hud()) };
  function record(/** @type {any} */ step, /** @type {boolean} */ ok) {
    if (recorded) return;
    recorded = true;
    /** @type {any} */
    const a = { t: Date.now(), s: sid, id: step.id, sec: step.sec, ok, a: given, ms: Date.now() - t0 };
    if (step.les) a.les = step.les;
    if (step.gen) { a.code = step.q.code; a.right = step.q.options[step.q.answer]; a.opts = step.q.options; }
    Q.add(a);
    mine.push(a);
    if (ok) right++;
    Q.saveSession({ id: sid, t: sid, n: mine.length, right, secs: [...new Set(mine.map((x) => x.sec))] });
    if (step.gen) { if (ok) P.addXp(10); } else P.record(step.id, ok, false);
    if (mine.length === 10) P.countToday();
    ctx.status();
  }
  function show() {
    const step = picker.next();
    if (!step) { end(); return; }
    given = ''; t0 = Date.now(); recorded = false;
    head('Quiz &middot; ' + esc(label), 'App courses &rsaquo; Quiz &rsaquo; ' + esc((topicById(step.sec) || { name: '' }).name) + ' &middot; #' + (mine.length + 1));
    term();
    toTop();
    STEPS[step.kind](step, ctx, (ok) => record(step, ok), show);
    const h = keys.handler;
    keys.handler = (e) => { if (e.key === 'Escape') { e.preventDefault(); end(); } else if (h) h(e); };
  }
  async function end() {
    quizEnd = null; keys.runner = null; keys.handler = null;
    await ensureAll();
    const n = mine.length;
    const log = Q.answers();
    nav('quiz');
    head('Quiz over &middot; ' + esc(label), 'App courses &rsaquo; Quiz');
    tabs();
    term();
    const secs = [...new Set(mine.map((a) => a.sec))];
    const wrong = mine.filter((a) => !a.ok);
    U.ed.innerHTML = '<div class="md wide"><div class="center"><div class="big">' + right + ' / ' + n + '</div><p class="kind">' +
      (n ? Math.round(100 * right / n) + '% right' : 'No answers') + ' &middot; understanding now ' + pct(understanding(log)) + '</p></div>' +
      (secs.length ? '<h2>By topic</h2>' + secs.map((id) => {
        const t = /** @type {Topic} */ (topicById(id)), here = mine.filter((a) => a.sec === id), m = topicMastery(t, log);
        return '<div class="qles"><a href="#quiz=log:' + id + '">' + esc(t.name) + '</a>' + meter(m, t.name) + chip(m) + '<span class="qn">' + here.filter((a) => a.ok).length + '/' + here.length + ' this time</span></div>';
      }).join('') : '') +
      (wrong.length ? '<h2>Missed (' + wrong.length + ')</h2>' + wrong.map(logEntry).join('') : '') + '</div>';
    side('Quiz over', '<p>' + (n ? 'All ' + n + ' answers are in the answer log.' + (wrong.length ? ' Missed exercises also go to <b>Review</b>, and come back after 1, 3, 7, 14 and 30 days.' : '') : 'Nothing was answered.') + '</p>',
      linkBtn('#quiz', 'Progress', true) + '<span class="grow"></span><button class="btn" type="button" data-a="again">Another quiz</button>');
    U.sideF.onclick = (e) => { if (/** @type {HTMLElement} */ (e.target).dataset.a === 'again') quizRun(arg); };
    status('', 'Over: ' + right + ' of ' + n + ' right &middot; Enter for another quiz');
    keys.handler = (e) => { if (e.key === 'Enter') quizRun(arg); };
  }
  quizEnd = end;
  show();
}

/** One answer in the log: closed, a line; open, the question, both answers and the explanation. @param {any} a */
function logEntry(a) {
  const v = viewOf(a);
  const t = topicById(a.sec);
  const first = v && v.code ? v.code.split('\n').find((/** @type {string} */ l) => l.trim() && !/^#include/.test(l)) : '';
  const hd = v ? v.prompt.replace(/[`*]/g, '') + (first ? '  ' + first.trim() : '') : a.id;
  return '<details class="qlog' + (a.ok ? ' ok' : ' no') + '"><summary><span class="qic" aria-label="' + (a.ok ? 'Right' : 'Wrong') + '">' + (a.ok ? '&#10003;' : '&#10007;') + '</span><span class="qhd">' + esc(hd.slice(0, 120)) + '</span>' +
    '<span class="qn">' + esc(t ? t.name : '') + '</span><span class="qn">' + when(a.t) + '</span></summary>' + (v ? '<div class="qbody"><p class="kind">' + esc(v.kind) + '</p><p>' + fmt(v.prompt) + '</p>' +
    (v.code ? '<figure class="code"><pre><code>' + highlight(v.code) + '</code></pre></figure>' : '') +
    '<p><b>Your answer:</b> <code>' + esc(a.a || '(none)') + '</code>' + (a.ms ? ' <span class="kind">in ' + Math.round(a.ms / 1000) + ' s</span>' : '') + '</p>' +
    '<p><b>Right answer:</b> <code>' + esc(v.right) + '</code></p><div class="why">' + v.why + '</div>' +
    (!a.id.startsWith('fam:') ? '<p><a href="#review=' + encodeURIComponent(a.id) + '">Try it again</a></p>' : '') + '</div>' : '<div class="qbody"><p class="kind">This exercise is no longer in the courses.</p></div>') + '</details>';
}

/** The answer log, newest first. f: '', wrong, right, or a topic id. @param {string} f */
async function quizLog(f) {
  nav('quiz');
  head('Answer log', 'App courses &rsaquo; Quiz');
  tabs();
  term();
  U.ed.innerHTML = '<p class="kind">Loading...</p>';
  await ensureAll();
  const log = Q.answers(), tps = topics();
  const list = log.filter((a) => f === 'wrong' ? !a.ok : f === 'right' ? a.ok : topicById(f) ? a.sec === f : true).slice().reverse();
  let shown = 0;
  const opt = (/** @type {string} */ v, /** @type {string} */ t) => '<option value="' + v + '"' + (f === v ? ' selected' : '') + '>' + esc(t) + '</option>';
  U.ed.innerHTML = '<div class="md wide"><p class="sub">Every quiz answer, newest first. Open one to see the question, your answer, the right one and why.</p>' +
    '<p><label class="kind" for="qz-f">Show</label> <select id="qz-f">' + opt('', 'All answers (' + log.length + ')') + opt('wrong', 'Wrong only (' + log.filter((a) => !a.ok).length + ')') +
    opt('right', 'Right only (' + log.filter((a) => a.ok).length + ')') + tps.map((t) => opt(t.id, t.name + ' (' + log.filter((a) => a.sec === t.id).length + ')')).join('') + '</select></p>' +
    '<div id="qz-list"></div><div class="pickrow" id="qz-more"></div></div>';
  const box = /** @type {HTMLElement} */ (document.getElementById('qz-list')), more = /** @type {HTMLElement} */ (document.getElementById('qz-more'));
  function page() {
    box.insertAdjacentHTML('beforeend', list.slice(shown, shown + 100).map(logEntry).join(''));
    shown = Math.min(list.length, shown + 100);
    more.innerHTML = shown < list.length ? '<button class="btn ghost" type="button">Show more (' + (list.length - shown) + ')</button>' : '';
    if (!list.length) box.innerHTML = '<p class="kind">No answers here yet.</p>';
  }
  more.addEventListener('click', (e) => { if (/** @type {HTMLElement} */ (e.target).closest('button')) page(); });
  /** @type {HTMLElement} */ (document.getElementById('qz-f')).addEventListener('change', (e) => go('quiz=log' + (/** @type {HTMLSelectElement} */ (e.target).value ? ':' + /** @type {HTMLSelectElement} */ (e.target).value : '')));
  page();
  const m = mastery(list, 0);
  side('Answer log', '<p><b>' + list.length + '</b> answers shown, ' + m.right + ' right' + (list.length ? ' (' + m.acc + '%)' : '') + '.</p>' +
    '<p class="kind">Exercises you missed are also in <b>Review</b>, for spaced review. <b>My mistakes</b> on the quiz page asks again every exercise whose last answer was wrong.</p>',
    linkBtn('#quiz', 'Progress', true) + '<span class="grow"></span>' + linkBtn('#quiz=go:' + (f === 'wrong' ? 'miss' : topicById(f) ? f : 'all'), 'Quiz'));
  status('', log.length + ' answers');
}
