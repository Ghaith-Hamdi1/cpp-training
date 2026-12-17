import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';
import { quiz } from '../widgets/quiz.js';

/* ---------------- review: the weak questions of every lesson in one quiz ---------------- */
export function weakQuestions() {
  const out = [];
  TOPICS.forEach((t) => {
    const d = CT.quizData[t.id], w = store.get('weak:' + t.id, {});
    if (!d) return;
    d.questions.forEach((q) => { if ((q.q + (q.code ? '\n' + q.code.trim() : '')) in w) out.push(Object.assign({ topic: t.id }, q)); });
  });
  return out;
}
export function review(sel) {
  const root = typeof sel === 'string' ? $(sel) : sel;
  const list = weakQuestions();
  if (!list.length) {
    root.innerHTML = '<div class="result"><p><b>Nothing to review.</b> A question lands here when you get it wrong in a lesson quiz or the level check, and leaves after you answer it right twice in later runs.</p>' +
      '<div class="pickrow"><a class="btn" href="assess.html">Take the level check</a><a class="btn ghost" href="index.html">Pick a lesson quiz</a></div></div>';
    return;
  }
  const by = {};
  list.forEach((q) => { by[q.topic] = (by[q.topic] || 0) + 1; });
  const intro = $('#review-intro');
  if (intro) intro.innerHTML = '<b>' + list.length + ' question' + (list.length > 1 ? 's' : '') + '</b> from ' + Object.keys(by).length + ' lesson' + (Object.keys(by).length > 1 ? 's' : '') + ': ' +
    TOPICS.filter((t) => by[t.id]).map((t) => esc(t.n + '. ' + t.title) + ' (' + by[t.id] + ')').join(', ') + '.';
  quiz(root, { id: 'review', mixed: true, questions: list });
}
