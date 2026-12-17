import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';
import { DAY, dayNo, INTERVALS, allCards, dueCount, dueCards, weakTotal, studyDay, bump, passed, nextLesson, deeperBlock } from '../progress/study.js';

/* ---------------- home page ---------------- */
export function home() {
  const grid = $('#topics');
  if (!grid) return;
  grid.className = 'cards';
  grid.innerHTML = TOPICS.map((t) => {
    const total = store.get('total:' + t.id, 0);
    const done = store.get('done:' + t.id, []).length;
    const q = store.get('quiz:' + t.id, null);
    const pct = total ? Math.round((done / total) * 100) : 0;
    return '<div class="card"><span class="num">Lesson ' + t.n + '</span><h3>' + esc(t.title) + '</h3><p>' + esc(t.blurb) + '</p>' +
      '<div class="meta"><span class="pill">' + t.time + '</span>' + 
      '<span class="pill">' + (total ? done + '/' + total + ' sections' : 'not started') + '</span>' + (q ? '<span class="pill">quiz best ' + q.best + '%</span>' : '') +
      (Object.keys(store.get('weak:' + t.id, {})).length ? '<span class="pill hot">' + Object.keys(store.get('weak:' + t.id, {})).length + ' to review</span>' : '') + '</div>' +
      '<div class="bar-track"><span style="width:' + pct + '%"></span></div>' +
      '<div class="row"><a class="btn sm" href="' + t.file + '">Lesson</a><a class="btn sm ghost" href="session.html?topic=' + t.id + '">Session</a><a class="btn sm ghost" href="' + t.quiz + '">Quiz</a></div></div>';
  }).join('');
  const tb = $('#today-banner');
  if (tb) {
    const d = dueCount(), w = weakTotal(), nx = nextLesson();
    tb.innerHTML = '<a class="resume" href="today.html"><small>Today\'s plan</small><b>' + (d ? d + ' recap card' + (d > 1 ? 's' : '') + ' due' : 'No cards due') + (w ? ', ' + w + ' weak question' + (w > 1 ? 's' : '') : '') + '</b><span>' + (nx ? 'Next lesson: ' + esc(nx.title) : 'All lessons passed') + '</span><i>&rarr;</i></a>';
  }
  const rc = $('#review-count');
  if (rc) { const n = TOPICS.reduce((c, t) => c + Object.keys(store.get('weak:' + t.id, {})).length, 0); rc.textContent = n ? n + ' question' + (n > 1 ? 's' : '') + ' waiting.' : 'Nothing waiting yet.'; }
  const rs = $('#resume');
  const li = store.get('lastinfo', null);
  const lt = li && topicOf(li.id);
  if (rs) rs.innerHTML = lt ? '<a class="resume" href="' + lt.file + '#' + esc(li.sec) + '"><small>Continue where you left off</small><b>' + esc(lt.title) + ', section ' + li.n + ' of ' + li.of + '</b><span>' + esc(li.title) + '</span><i>&rarr;</i></a>' : '';
  const rb = $('#reset-progress');
  if (rb) {
    rb.addEventListener('click', () => {
      if (!confirm('Clear all lesson progress and quiz scores stored in this browser?')) return;
      try { Object.keys(localStorage).filter((k) => k.indexOf('cpptrain:') === 0 && k !== 'cpptrain:theme').forEach((k) => localStorage.removeItem(k)); } catch (e) { /* ignore */ }
      home();
    });
  }
}
