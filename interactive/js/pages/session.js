import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';
import { DAY, dayNo, INTERVALS, allCards, dueCount, dueCards, weakTotal, studyDay, bump, passed, nextLesson, deeperBlock } from '../progress/study.js';
import { cardsRun } from '../widgets/cards.js';
import { quiz } from '../widgets/quiz.js';

export function session(root) {
  const q = new URLSearchParams(location.search);
  const id = q.get('topic'), mode = q.get('mode');
  const links = '<div class="pickrow"><a class="btn ghost" href="today.html">Today\'s plan</a><a class="btn ghost" href="index.html">All lessons</a></div>';
  if (mode === 'due') {
    const deck = dueCards();
    root.innerHTML = '<h1>Cards due today</h1><p class="lead">The recap cards that are due for another look. Answer aloud, then check.</p><div id="stage"></div>';
    if (!deck.length) { $('#stage', root).innerHTML = '<div class="result good"><p><b>Nothing is due.</b> Cards come back 1, 3, 7, 14 and 30 days after you knew them.</p></div>' + links; return; }
    cardsRun($('#stage', root), deck, (r) => {
      $('#stage', root).innerHTML = '<div class="result good"><div class="score">' + r.total + ' card' + (r.total > 1 ? 's' : '') + ' reviewed</div><p>' + (r.again ? r.again + ' needed another go, and will come back tomorrow.' : 'You knew them all.') + '</p></div>' + links;
    });
    return;
  }
  const t = topicOf(id);
  if (!t) {
    root.innerHTML = '<h1>Study session</h1><p class="lead">Pick a lesson: a short recap with flashcards, then the quiz, then pointers to the book chapters for what you missed.</p>' +
      '<ol class="plan-list">' + TOPICS.map((x) => '<li><a href="session.html?topic=' + x.id + '">' + esc(x.n + '. ' + x.title) + '</a>' + (passed(x.id) ? ' <span class="pill">done</span>' : '') + '</li>').join('') + '</ol>';
    return;
  }
  document.title = 'Study session: ' + t.title;
  const deck = allCards().filter((c) => c.topic === id);
  root.innerHTML = '<p class="eyebrow">Study session &middot; lesson ' + t.n + ' of ' + TOPICS.length + '</p><h1>' + esc(t.title) + '</h1>' +
    '<ol class="steps"><li id="step1">1. Recap</li><li id="step2">2. Quiz</li><li id="step3">3. Go deeper</li></ol>' +
    '<div id="stage"></div><div id="deeper"></div>';
  const stage = $('#stage', root), deeper = $('#deeper', root);
  const setStep = (n) => [1, 2, 3].forEach((i) => { const el = $('#step' + i, root); el.className = i === n ? 'cur' : i < n ? 'done' : ''; });
  const lessonLink = '<a class="btn ghost" href="' + t.file + '">Read the full lesson</a>';
  function stageQuiz() {
    setStep(2);
    const load = window.CT.quizData[id] ? Promise.resolve() : loadScript('assets/data/' + 'quiz-' + id + '.js');
    load.then(() => {
      quiz(stage, { id, questions: window.CT.quizData[id].questions, auto: true, noDeeper: true, onFinish: (r) => stageDeeper(r) });
    }).catch(() => { stage.innerHTML = '<div class="result bad"><p>The quiz could not be loaded. Open it from the <a href="' + t.quiz + '">quiz page</a>.</p></div>'; });
  }
  function stageDeeper(r) {
    setStep(3);
    store.set('session:' + id, { d: dayNo(), pct: r.pct, cards: deck.length });
    bump('quizzes', 1); bump('sessions', 1);
    const secs = r.missed.map((m) => m.sec).filter(Boolean);
    const next = TOPICS[t.n] || null;
    deeper.innerHTML = '<h2>Go deeper</h2>' +
      (secs.length ? '<p>You missed questions in these sections. Re-read each one, then the book chapters listed under it.</p>' + deeperBlock(id, secs) :
        '<p>' + (r.missed.length ? 'The questions you missed are not tied to one section; re-read the lesson.' : 'No misses. Nothing to review.') + '</p>') +
      '<details class="deeper-all"><summary>More reading for the whole lesson</summary>' + deeperBlock(id) + '</details>' +
      '<div class="pickrow"><a class="btn" href="session.html?topic=' + id + '&stage=quiz">Quiz again</a>' + lessonLink +
      (next ? '<a class="btn ghost" href="session.html?topic=' + next.id + '">Next: ' + esc(next.title) + ' &rarr;</a>' : '') + '<a class="btn ghost" href="today.html">Today\'s plan</a></div>';
  }
  function stageRecap() {
    setStep(1);
    if (!deck.length) { stageQuiz(); return; }
    stage.innerHTML = '<p>' + deck.length + ' recap card' + (deck.length > 1 ? 's' : '') + ': the questions an interviewer asks about this lesson. Say the answer, then check it.</p>' +
      '<div class="pickrow"><button class="btn" id="rstart" type="button">Start the recap</button><button class="btn ghost" id="rskip" type="button">Skip to the quiz</button>' + lessonLink + '</div>';
    $('#rskip', stage).addEventListener('click', stageQuiz);
    $('#rstart', stage).addEventListener('click', () => {
      cardsRun(stage, deck, (r) => {
        stage.innerHTML = '<div class="result good"><div class="score">Recap done</div><p>' + r.total + ' cards' + (r.again ? ', ' + r.again + ' needed another go' : ', all known') + '. They come back in a day or more.</p></div>' +
          '<div class="pickrow"><button class="btn" id="rquiz" type="button">Start the quiz</button></div>';
        $('#rquiz', stage).addEventListener('click', stageQuiz);
      });
    });
  }
  if (q.get('stage') === 'quiz') stageQuiz(); else stageRecap();
}
