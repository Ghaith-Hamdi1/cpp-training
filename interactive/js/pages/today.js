import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';
import { DAY, dayNo, INTERVALS, allCards, dueCount, dueCards, weakTotal, studyDay, bump, passed, nextLesson, deeperBlock } from '../progress/study.js';

export function today(root) {
  const due = dueCount(), weak = weakTotal(), next = nextLesson(), sd = studyDay();
  const li = store.get('lastinfo', null), lt = li && topicOf(li.id);
  const step = (n, title, detail, done, href, label) => '<li class="plan-step' + (done ? ' done' : '') + '"><span class="plan-n">' + (done ? '&#10003;' : n) + '</span><div><b>' + title + '</b><p>' + detail + '</p></div>' +
    (href ? '<a class="btn' + (done ? ' ghost' : '') + '" href="' + href + '">' + label + '</a>' : '') + '</li>';
  const mins = (n, per) => Math.max(1, Math.round(n * per / 60));
  const lessons = TOPICS.map((t) => {
    const s = store.get('session:' + t.id, null), qz = store.get('quiz:' + t.id, null);
    const cls = passed(t.id) ? 'ok' : (s || qz || store.get('done:' + t.id, []).length) ? 'part' : '';
    return '<a class="chip ' + cls + '" href="session.html?topic=' + t.id + '" title="' + esc(t.title) + '">' + t.n + '</a>';
  }).join('');
  root.innerHTML = '<ul class="plan">' +
    step(1, 'Review the cards that are due', due ? due + ' card' + (due > 1 ? 's' : '') + ' (about ' + mins(due, 20) + ' min). Recap cards come back 1, 3, 7, 14 and 30 days after you knew them.' : 'None due. Cards appear here after you finish the recap of a lesson.', !due, due ? 'session.html?mode=due' : '', 'Review cards') +
    step(2, 'Redo your weak questions', weak ? weak + ' question' + (weak > 1 ? 's' : '') + ' you got wrong (about ' + mins(weak, 40) + ' min). A question leaves the list after two right answers.' : 'No weak questions waiting.', !weak, weak ? 'review.html' : '', 'Review mistakes') +
    step(3, next ? 'Learn something new' : 'Everything is passed', next ? 'Lesson ' + next.n + ': <b>' + esc(next.title) + '</b>, about ' + esc(next.time) + '. A session is a recap, the quiz, then book pointers for what you missed.' + (next.optional ? ' (optional lesson)' : '') : 'Every lesson has a passing quiz score. Retake a quiz to keep it fresh.', !next, next ? 'session.html?topic=' + next.id : 'index.html', next ? 'Start the session' : 'All lessons') +
    '</ul>' +
    (lt ? '<p class="ck-note">Or continue reading: <a href="' + lt.file + '#' + esc(li.sec) + '">' + esc(lt.title) + ', ' + esc(li.title) + '</a>.</p>' : '') +
    '<h3>Today</h3><p>' + sd.cards + ' card' + (sd.cards === 1 ? '' : 's') + ' reviewed, ' + sd.quizzes + ' quiz' + (sd.quizzes === 1 ? '' : 'zes') + ' finished.</p>' +
    '<h3>Your lessons</h3><div class="chips">' + lessons + '</div><p class="ck-note"><span class="chip ok">1</span> passed (70% or more) &nbsp; <span class="chip part">2</span> started &nbsp; <span class="chip">3</span> not started</p>';
}
