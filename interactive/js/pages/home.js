import { $ } from '../core/dom.js';
import { esc } from '../core/format.js';
import { TOPICS, topicOf } from '../core/registry.js';
import { sectionsDone, sectionTotal, quizScore, weakCount, weakTotal, dueCount, nextLesson, lastPlace } from '../progress/model.js';
import { understandingCard } from '../ui/understanding.js';

const plural = (/** @type {number} */ n, /** @type {string} */ w) => n + ' ' + w + (n === 1 ? '' : 's');

/* ---------------- home page ---------------- */
export function home() {
  const grid = $('#topics');
  if (!grid) return;
  grid.className = 'cards';
  grid.innerHTML = TOPICS.map((t) => {
    const total = sectionTotal(t.id), done = sectionsDone(t.id).length, q = quizScore(t.id), w = weakCount(t.id);
    const pct = total ? Math.round((done / total) * 100) : 0;
    return '<div class="card"><span class="num">Lesson ' + t.n + '</span><h3>' + esc(t.title) + '</h3><p>' + esc(t.blurb) + '</p>' +
      '<div class="meta"><span class="pill">' + t.time + '</span>' +
      '<span class="pill">' + (total ? done + '/' + total + ' sections' : 'not started') + '</span>' + (q ? '<span class="pill">quiz best ' + q.best + '%</span>' : '') +
      (w ? '<span class="pill hot">' + w + ' to review</span>' : '') + '</div>' +
      '<div class="bar-track"><span style="width:' + pct + '%"></span></div>' +
      '<div class="row"><a class="btn sm" href="' + t.file + '">Lesson</a><a class="btn sm ghost" href="session.html?topic=' + t.id + '">Session</a><a class="btn sm ghost" href="' + t.quiz + '">Quiz</a></div></div>';
  }).join('');
  const tb = $('#today-banner');
  if (tb) {
    const d = dueCount(), w = weakTotal(), nx = nextLesson();
    tb.innerHTML = '<a class="resume" href="today.html"><small>Today\'s plan</small><b>' + (d ? plural(d, 'recap card') + ' due' : 'No cards due') + (w ? ', ' + plural(w, 'weak question') : '') + '</b><span>' + (nx ? 'Next lesson: ' + esc(nx.title) : 'All lessons passed') + '</span><i>&rarr;</i></a>';
  }
  const rc = $('#review-count');
  if (rc) { const n = weakTotal(); rc.textContent = n ? plural(n, 'question') + ' waiting.' : 'Nothing waiting yet.'; }
  const rs = $('#resume');
  const li = lastPlace(), lt = li && topicOf(li.id);
  if (rs) rs.innerHTML = li && lt ? '<a class="resume" href="' + lt.file + '#' + esc(li.sec) + '"><small>Continue where you left off</small><b>' + esc(lt.title) + ', section ' + li.n + ' of ' + li.of + '</b><span>' + esc(li.title) + '</span><i>&rarr;</i></a>' : '';
  const un = $('#understanding');
  if (un) un.innerHTML = understandingCard(true);
  const rb = $('#reset-progress');
  if (rb && !rb.dataset.wired) {
    rb.dataset.wired = '1';
    rb.addEventListener('click', () => {
      if (!confirm('Clear all lesson progress and quiz scores stored in this browser?')) return;
      try { Object.keys(localStorage).filter((k) => k.indexOf('cpptrain:') === 0 && k !== 'cpptrain:theme').forEach((k) => localStorage.removeItem(k)); } catch (e) { /* ignore */ }
      home();
    });
  }
}
