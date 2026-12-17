import { $ } from '../core/dom.js';
import { esc } from '../core/format.js';
import { TOPICS, loadQuizzes } from '../core/registry.js';
import { quiz } from '../widgets/quiz.js';
import { questionKey, weakOf, weakCount } from '../progress/model.js';

/* ---------------- review: the weak questions of every lesson in one quiz ---------------- */
export function weakQuestions() {
  const out = [];
  TOPICS.forEach((t) => {
    const d = CT.quizData[t.id], w = weakOf(t.id);
    if (!d) return;
    d.questions.forEach((q) => { if (questionKey(q) in w) out.push(Object.assign({ topic: t.id }, q)); });
  });
  return out;
}
export async function review(sel) {
  const root = typeof sel === 'string' ? $(sel) : sel;
  // only the quiz files of lessons that have weak questions
  try { await loadQuizzes(TOPICS.filter((t) => weakCount(t.id) > 0).map((t) => t.id)); }
  catch (e) { root.innerHTML = '<div class="result bad"><p>The questions could not be loaded. Check your connection, then reload the page.</p></div>'; return; }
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
