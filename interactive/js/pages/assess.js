import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean } from '../core/format.js';
import { highlight } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store } from '../core/store.js';
import { TOPICS, topicOf, loadQuizzes } from '../core/registry.js';
import { recordAnswer } from '../progress/model.js';

/* ---------------- level check: a mixed quiz that scores each topic ---------------- */
const ASSESS_COUNTS = {};                                  // lesson id -> questions drawn (the `assess` field in lessons.js)
TOPICS.forEach((t) => { if (t.assess > 0) ASSESS_COUNTS[t.id] = t.assess; });
export function assess(sel) {
  const root = typeof sel === 'string' ? $(sel) : sel;
  root.classList.add('quiz');
  const codeHtml = (c) => '<figure class="code"><pre><code>' + highlight(clean(c)) + '</code></pre></figure>';
  const secTitle = (t, q) => {
    const h = q.sec && ((CT.sections || {})[t.file] || {})[q.sec];   // assets/data/sections.js, from tools/build-search-index.mjs
    return h || 'the lesson';
  };
  const secHref = (t, q) => t.file + (q.sec ? '#' + q.sec : '');
  let order, pos, onKey = null;

  function intro() {
    const total = Object.keys(ASSESS_COUNTS).reduce((n, k) => n + ASSESS_COUNTS[k], 0);
    const last = store.get('assess:last', null);
    root.innerHTML = '<div class="result"><p><b>' + total + ' multiple-choice questions</b> from every topic, two from each lesson (about 20 minutes). ' +
      'No explanations until the end, like a real test. If you would be guessing, press <b>I don&rsquo;t know</b> (or key 0) instead: a lucky guess would hide a gap, and it counts the same as a wrong answer. Go back and change answers freely with the buttons or the &larr; &rarr; keys. ' +
      'At the end you get your level, a score per topic, and the lesson section to review for every question.' +
      (last ? ' Last result: <b>' + last.pct + '%</b>.' : '') + '</p><div class="pickrow"><button class="btn" id="astart" type="button">Start</button></div></div>';
    const btn = /** @type {HTMLButtonElement} */ ($('#astart', root));
    btn.addEventListener('click', () => {
      btn.disabled = true; btn.textContent = 'Loading the questions...';
      loadQuizzes(Object.keys(ASSESS_COUNTS)).then(begin, () => { btn.disabled = false; btn.textContent = 'Could not load the questions: try again'; });
    });
  }
  function begin() {
    order = [];
    Object.keys(ASSESS_COUNTS).forEach((id) => {
      const d = CT.quizData[id];
      if (d) shuffle(d.questions.slice()).slice(0, ASSESS_COUNTS[id]).forEach((q) => order.push({ q: q, topic: id, opts: shuffle(q.opts.map((t, i) => ({ t: t, ok: i === q.a }))), pick: -1, dk: false }));
    });
    order = shuffle(order);
    pos = 0;
    if (onKey) document.removeEventListener('keydown', onKey);
    onKey = (e) => {
      if (e.ctrlKey || e.metaKey || e.altKey || /^(INPUT|TEXTAREA|SELECT)$/.test((e.target.tagName || ''))) return;
      const k = e.key;
      if (k === 'ArrowRight' && pos < order.length - 1) { e.preventDefault(); pos++; ask(); }
      else if (k === 'ArrowLeft' && pos > 0) { e.preventDefault(); pos--; ask(); }
      else if (/^[a-gA-G1-7]$/.test(k)) {
        const i = /\d/.test(k) ? +k - 1 : k.toLowerCase().charCodeAt(0) - 97;
        if (i < order[pos].opts.length) { order[pos].pick = i; order[pos].dk = false; ask(); }
      }
      else if (k === '0' || k === 'x' || k === 'X') { order[pos].pick = -1; order[pos].dk = true; ask(); }
    };
    document.addEventListener('keydown', onKey);
    ask();
  }
  function ask() {
    const item = order[pos], q = item.q;
    const answered = order.filter((x) => x.pick >= 0 || x.dk).length;
    root.innerHTML = '<div class="q-top"><span>Question ' + (pos + 1) + ' of ' + order.length + '</span><span>' + esc(topicOf(item.topic).title) + ' &middot; ' + answered + ' answered</span></div>' +
      '<div class="q-bar"><span style="width:' + (answered / order.length) * 100 + '%"></span></div>' +
      '<p class="q-text">' + fmt(q.q) + '</p>' + (q.code ? codeHtml(q.code) : '') +
      '<div class="opts" role="group" aria-label="Answer choices">' + item.opts.map((o, i) => '<button class="opt' + (item.pick === i ? ' picked' : '') + '" type="button" data-i="' + i + '" aria-pressed="' + (item.pick === i) + '"><span class="k">' + (i + 1) + '</span><span>' + fmt(o.t) + '</span></button>').join('') + '</div>' +
      '<div class="pickrow"><button class="btn ghost dk' + (item.dk ? ' picked' : '') + '" id="adk" type="button" aria-pressed="' + item.dk + '">I don&rsquo;t know (counts as not known, not as a guess)</button></div>' +
      '<div class="pickrow anav"><button class="btn ghost" id="aprev" type="button"' + (pos === 0 ? ' disabled' : '') + '>&larr; Back</button>' +
      (pos < order.length - 1 ? '<button class="btn" id="anext" type="button">Next &rarr;</button>' : '<button class="btn" id="afinish" type="button">Finish and see results</button>') + '</div>' +
      '<div class="qdots" aria-label="Jump to a question">' + order.map((x, i) => '<button type="button" class="qdot' + (x.pick >= 0 ? ' done' : x.dk ? ' dk' : '') + (i === pos ? ' cur' : '') + '" data-j="' + i + '" aria-label="Question ' + (i + 1) + '">' + (i + 1) + '</button>').join('') + '</div>';
    $$('.opt', root).forEach((b) => b.addEventListener('click', () => { item.pick = +b.dataset.i; item.dk = false; ask(); }));
    $('#adk', root).addEventListener('click', () => { item.dk = !item.dk; if (item.dk) item.pick = -1; ask(); });
    $$('.qdot', root).forEach((b) => b.addEventListener('click', () => { pos = +b.dataset.j; ask(); }));
    $('#aprev', root).addEventListener('click', () => { if (pos > 0) { pos--; ask(); } });
    const nx = $('#anext', root);
    if (nx) nx.addEventListener('click', () => { pos++; ask(); });
    const fin = $('#afinish', root);
    if (fin) fin.addEventListener('click', () => {
      const left = order.length - answered;
      if (left && !confirm(left + ' question' + (left > 1 ? 's are' : ' is') + ' unanswered and will count as not known. Finish anyway?')) return;
      finish();
    });
  }
  function finish() {
    if (onKey) { document.removeEventListener('keydown', onKey); onKey = null; }
    const ok = (x) => x.pick >= 0 && x.opts[x.pick].ok;
    const per = {};
    order.forEach((x) => {
      const p = per[x.topic] || (per[x.topic] = { right: 0, n: 0 });
      p.n++;
      if (ok(x)) p.right++;
      recordAnswer(x.topic, x.q, ok(x));                     // the same weak list and answer log as the lesson quizzes
    });
    const right = order.filter(ok).length;
    const unknown = order.filter((x) => x.dk || x.pick < 0).length;
    const pct = Math.round((right / order.length) * 100);
    const level = pct >= 80 ? 'Strong' : pct >= 60 ? 'Solid, with gaps' : pct >= 40 ? 'Developing' : 'Early stage';
    const advice = pct >= 80 ? 'Keep sharp: use the mock questions and retake the quizzes of your weakest topics.' :
      pct >= 60 ? 'Fix the weakest topics below, then retest.' :
      pct >= 40 ? 'Work through the lessons of the weakest topics first, then their quizzes.' : 'Start with the lessons in order (basics first), then take each quiz. This is a normal first score.';
    store.set('assess:last', { pct: pct });
    const rows = Object.keys(per).map((id) => ({ id: id, p: per[id], pc: Math.round((per[id].right / per[id].n) * 100) }))
      .sort((a, b) => a.pc - b.pc);
    // sections to review: every section a question pointed at, missed ones first
    const secs = {};
    order.forEach((x) => {
      const t = topicOf(x.topic);
      const key = x.topic + '#' + (x.q.sec || '');
      const s = secs[key] || (secs[key] = { t: t, q: x.q, missed: 0, n: 0 });
      s.n++;
      if (!ok(x)) s.missed++;
    });
    const secList = Object.keys(secs).map((k) => secs[k]).sort((a, b) => b.missed - a.missed || a.t.n - b.t.n);
    root.innerHTML = '<div class="result ' + (pct >= 60 ? 'good' : 'bad') + '"><div class="score">' + right + ' / ' + order.length + ' (' + pct + '%): ' + level + '</div><p>' + advice + '</p>' +
      '<p style="color:var(--muted)">' + unknown + ' marked &ldquo;don&rsquo;t know&rdquo; or skipped, ' + (order.length - right - unknown) + ' answered wrongly. Honest gaps are the most useful result: start with the &ldquo;don&rsquo;t know&rdquo; ones.</p></div>' +
      '<h3>By topic, weakest first</h3>' + rows.map((r) => { const t = topicOf(r.id); return '<div class="miss"><div class="qq">' + esc(t.n + '. ' + t.title) + ': ' + r.p.right + ' / ' + r.p.n + '</div>' +
        '<div class="bar-track"><span style="width:' + r.pc + '%"></span></div><div class="pickrow"><a class="btn sm" href="' + t.file + '">Lesson</a><a class="btn sm ghost" href="' + t.quiz + '">Topic quiz</a></div></div>'; }).join('') +
      '<p style="color:var(--muted)">Only 2 to 5 questions per topic, so treat each topic score as a hint, not a verdict.</p>' +
      '<h3>Sections to review</h3><p style="color:var(--muted)">Every section these questions drew on, missed ones first. Worth a read even when you answered correctly.</p>' +
      '<ul class="seclist">' + secList.map((s) => '<li class="' + (s.missed ? 'miss-sec' : 'ok-sec') + '"><a href="' + secHref(s.t, s.q) + '">' + esc(s.t.n + '. ' + s.t.title + ' › ' + secTitle(s.t, s.q)) + '</a> <span>' +
        (s.missed ? s.missed + ' of ' + s.n + ' missed' : 'all correct') + '</span></li>').join('') + '</ul>' +
      '<h3>Every question</h3>' + order.map((x, i) => { const t = topicOf(x.topic), q = x.q; const good = ok(x);
        return '<details class="aq ' + (good ? 'good' : x.dk ? 'dk' : 'bad') + '"><summary><span class="mark">' + (good ? '&#10003;' : x.dk ? '?' : x.pick < 0 ? '&ndash;' : '&#10007;') + '</span> ' + (i + 1) + '. ' + fmt(q.q) + '</summary><div>' +
          (q.code ? codeHtml(q.code) : '') +
          (x.pick >= 0 && !good ? '<div><b style="color:var(--bad)">Your answer:</b> ' + fmt(x.opts[x.pick].t) + '</div>' : x.dk ? '<div><b style="color:var(--warn)">You marked this &ldquo;don&rsquo;t know&rdquo;.</b></div>' : '<div><b style="color:var(--bad)">Not answered.</b></div>') +
          '<div><b style="color:var(--good)">Answer:</b> ' + fmt(q.opts[q.a]) + '</div><div style="color:var(--muted)">' + fmt(q.why) + '</div>' +
          '<div><a href="' + secHref(t, q) + '">Review: ' + esc(secTitle(t, q)) + ' &rarr;</a></div></div></details>'; }).join('') +
      '<div class="pickrow"><button class="btn" id="aagain" type="button">Take it again with new questions</button></div>';
    $('#aagain', root).addEventListener('click', begin);
  }
  intro();
}
