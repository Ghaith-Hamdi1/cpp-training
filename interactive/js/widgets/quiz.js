import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean } from '../core/format.js';
import { highlight } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { topicOf } from '../core/registry.js';
import { quizScore, saveQuizScore, questionKey, weakOf, recordAnswer } from '../progress/model.js';
import { deeperBlock } from '../ui/deeper.js';

/* ---------------- quiz runner ---------------- */
export function quiz(sel, cfg) {
  const root = typeof sel === 'string' ? $(sel) : sel;
  root.classList.add('quiz');
  let order, pos, missed, right, onKey = null;
  /* the weak list: questions missed and not yet answered right twice since (see progress/model.js) */
  const weakList = () => { const w = weakOf(cfg.id); return cfg.questions.filter((q) => questionKey(q) in w); };
  const lessonHref = (q) => { const t = topicOf((q && q.topic) || document.body.dataset.topic); return t ? t.file : 'index.html'; };

  const codeHtml = (c) => '<figure class="code"><pre><code>' + highlight(clean(c)) + '</code></pre></figure>';

  function intro() {
    const best = quizScore(cfg.id);
    root.innerHTML = '<div class="result"><p><b>' + cfg.questions.length + ' questions.</b> Pick an answer to see the explanation straight away. ' +
      'Questions and answers are shuffled each time.' + (best ? ' Your best score so far: <b>' + best.best + '%</b>.' : '') + '</p>' +
      '<div class="pickrow"><button class="btn" id="qstart" type="button">Start the quiz</button>' +
      (weakList().length ? '<button class="btn ghost" id="qweak" type="button">Review ' + weakList().length + ' weak question' + (weakList().length > 1 ? 's' : '') + '</button>' : '') + '</div></div>';
    $('#qstart', root).addEventListener('click', () => begin(cfg.questions));
    const wb = $('#qweak', root);
    if (wb) wb.addEventListener('click', () => begin(weakList()));
  }
  function begin(list) {
    order = shuffle(list.slice());
    pos = 0; missed = []; right = 0;
    ask();
  }
  function ask() {
    const q = order[pos];
    const opts = shuffle(q.opts.map((t, i) => ({ t, ok: i === q.a })));
    root.innerHTML = '<div class="q-top"><span>Question ' + (pos + 1) + ' of ' + order.length + '</span><span>' + (cfg.mixed ? esc((topicOf(q.topic) || {}).title || '') + ' &middot; ' : '') + right + ' correct</span></div>' +
      '<div class="q-bar"><span style="width:' + (pos / order.length) * 100 + '%"></span></div>' +
      '<p class="q-text">' + fmt(q.q) + '</p>' + (q.code ? codeHtml(q.code) : '') +
      '<div class="opts" role="group" aria-label="Answer choices">' + opts.map((o, i) => '<button class="opt" type="button" data-i="' + i + '"><span class="k">' + (i + 1) + '</span><span>' + fmt(o.t) + '</span></button>').join('') + '</div><div class="fb" role="status" aria-live="polite"></div>';
    let locked = false;
    if (onKey) document.removeEventListener('keydown', onKey);
    onKey = (e) => {
      if (e.ctrlKey || e.metaKey || e.altKey || /^(INPUT|TEXTAREA|SELECT)$/.test((e.target.tagName || ''))) return;
      if (/^[1-9]$/.test(e.key) && !locked) { const b = $$('.opt', root)[+e.key - 1]; if (b) { e.preventDefault(); b.click(); } }
      else if (locked && (e.key === 'n' || e.key === 'N' || e.key === 'ArrowRight')) { const nb = $('#qnext', root); if (nb) { e.preventDefault(); nb.click(); } }
    };
    document.addEventListener('keydown', onKey);
    $$('.opt', root).forEach((b) => b.addEventListener('click', () => {
      if (locked) return;
      locked = true;
      const pick = opts[+b.dataset.i];
      $$('.opt', root).forEach((x, i) => { x.disabled = true; if (opts[i].ok) x.classList.add('right'); });
      if (!pick.ok) b.classList.add('wrong');
      if (pick.ok) right++; else missed.push(q);
      recordAnswer(q.topic || cfg.id, q, pick.ok);
      const last = pos === order.length - 1;
      $('.fb', root).innerHTML = '<div class="why"><b class="' + (pick.ok ? 'ok">Correct.' : 'no">Not quite.') + '</b> ' + fmt(q.why) + '</div>' +
        '<button class="btn" id="qnext" type="button">' + (last ? 'See results' : 'Next question') + '</button>';
      $('#qnext', root).addEventListener('click', () => { pos++; if (pos >= order.length) finish(); else ask(); });
      $('#qnext', root).focus();
    }));
  }
  /* the book chapters for the sections the missed questions belong to (not on a session page, which shows them in its own step) */
  function deeperForMissed() {
    if (cfg.noDeeper || !missed.length || !(window.CT.readMore)) return '';
    const by = {};
    missed.forEach((q) => { const tp = q.topic || cfg.id; if (q.sec) (by[tp] = by[tp] || []).push(q.sec); });
    const html = Object.keys(by).map((tp) => (cfg.mixed ? '<h4>' + esc((topicOf(tp) || {}).title || tp) + '</h4>' : '') + deeperBlock(tp, by[tp])).join('');
    return html ? '<h3>Read more on what you missed</h3>' + html : '';
  }
  function finish() {
    if (onKey) { document.removeEventListener('keydown', onKey); onKey = null; }
    const pct = Math.round((right / order.length) * 100);
    const full = order.length === cfg.questions.length;
    if (!cfg.mixed) saveQuizScore(cfg.id, pct, full, cfg.questions.length);
    const verdict = pct >= 90 ? 'Excellent. You know this topic well.' : pct >= 70 ? 'Solid. Review the explanations below and retry the ones you missed.' :
      pct >= 50 ? 'Getting there. Re-read the lesson sections for the questions you missed.' : 'Go back through the lesson, then try again. This is a normal first score for new material.';
    root.innerHTML = '<div class="result ' + (pct >= 70 ? 'good' : 'bad') + '"><div class="score">' + right + ' / ' + order.length + ' (' + pct + '%)</div><p>' + verdict + '</p></div>' +
      (missed.length ? '<h3>Questions to review</h3>' + missed.map((q) => '<div class="miss"><div class="qq">' + fmt(q.q) + '</div>' + (q.code ? codeHtml(q.code) : '') +
        '<div><b class="ok" style="color:var(--good)">Answer:</b> ' + fmt(q.opts[q.a]) + '</div><div style="color:var(--muted)">' + fmt(q.why) + '</div>' +
        '<div><a href="' + lessonHref(q) + (q.sec ? '#' + q.sec : '') + '">Re-read this in the lesson &rarr;</a></div></div>').join('') : '') +
      deeperForMissed() + '<div class="pickrow">' + (missed.length ? '<button class="btn" id="qretry" type="button">Retry the ' + missed.length + ' missed</button>' : '') +
      '<button class="btn ghost" id="qagain" type="button">' + (cfg.mixed ? 'Check what is left' : 'Restart the full quiz') + '</button></div>';
    const r = $('#qretry', root);
    if (r) r.addEventListener('click', () => begin(missed.slice()));
    $('#qagain', root).addEventListener('click', () => { if (cfg.mixed) location.reload(); else begin(cfg.questions); });
    if (cfg.onFinish) cfg.onFinish({ right, total: order.length, pct, missed, full });
  }
  if ((cfg.mixed || cfg.auto) && cfg.questions.length) begin(cfg.questions); else intro();
}
