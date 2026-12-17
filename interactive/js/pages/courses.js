import { esc } from '../core/format.js';
import { shuffle } from '../core/random.js';
import { today } from '../progress/days.js';
import { A, ensure, chById, nodeById, nodeOfItem, courseNodes, allNodes, courseOf, courseOfItem, itemStep, stepsOf, lessonOutline } from '../courses/data.js';
import { get, put, done, markDone, P, mergeLog, logFiles } from '../courses/store.js';
import { U, keys, nav, head, tabs, side, status, term, codeEditor, runSource, go, linkBtn, FLAGS } from '../courses/shell.js';
import { session } from '../courses/steps.js';
import { endlessView } from '../courses/endless.js';
import { quizRoute, stopQuiz } from '../courses/quizmode.js';

/* App courses (courses.html): the C++ Quiz app's seven courses at your desk, with the same lessons, exercises,
   endless practice and quiz, and the same progress format, so a backup moves between the app and this page.
   Routes, by hash: #course=<id>, #lesson=<id>, #review[=<item>], #play, #endless=<scope>, #quiz[=...]. */

const plural = (/** @type {number} */ n, /** @type {string} */ w) => n + ' ' + w + (n === 1 ? '' : 's');
let routeNo = 0;

function route() {
  keys.handler = null;
  keys.runner = null;
  stopQuiz();
  const no = ++routeNo;
  const h = decodeURIComponent(location.hash.slice(1));
  const i = h.indexOf('=');
  const k = i < 0 ? h : h.slice(0, i), v = i < 0 ? '' : h.slice(i + 1);
  U.root.dataset.view = k || 'home';
  tabs();
  term();
  const p = k === 'course' && A.courses.some((c) => c.id === v) ? courseView(v)
    : k === 'lesson' && nodeById.has(v) ? lessonView(v, no)
      : k === 'review' ? reviewView(v, no)
        : k === 'play' ? playView()
          : k === 'endless' ? endlessView(v || 'all')
            : k === 'quiz' ? quizRoute(v)
              : homeView();
  Promise.resolve(p).catch((e) => {
    console.error(e);
    U.ed.innerHTML = '<div class="result bad"><p>This part of App courses could not be loaded. Check the connection and reload the page.</p></div>';
  });
}

/* ---------------- the course list ---------------- */
function homeView() {
  const d = done();
  const nodes = allNodes(), nDone = nodes.filter((n) => d.has(n.id)).length;
  const due = P.due().length;
  const scopes = ['all', ...A.endless];
  const scopeName = (/** @type {string} */ s) => s === 'all' ? 'All topics' : (A.courses.find((c) => c.id === s) || { title: s }).title;
  nav('home');
  head('App courses', '');
  U.ed.innerHTML = '<div class="md wide"><p class="sub">The C++ Quiz app\'s courses at your desk. Every code answer was compiled and run with g++, and you can run any example yourself.</p>' +
    (due ? '<p>' + linkBtn('#review', 'Review ' + plural(due, 'question') + ' due today') + '</p>' : '') +
    '<div class="ac-courses">' + A.courses.map((c) => {
      const ns = courseNodes(c), n = ns.filter((x) => d.has(x.id)).length;
      return '<a class="tool" href="#course=' + encodeURIComponent(c.id) + '"><b>' + esc(c.title) + '</b><span>' + esc(c.blurb) + '</span>' +
        '<span class="ac-cnt">' + n + ' of ' + ns.length + ' lessons</span><span class="bar-track" aria-hidden="true"><span style="width:' + (ns.length ? 100 * n / ns.length : 0) + '%"></span></span></a>';
    }).join('') + '</div>' +
    '<h2>Quiz</h2><p>Unlimited questions across all topics. Every answer is recorded, with a mastery level for each topic and lesson, your mistakes, and your overall understanding.</p>' +
    '<div class="pickrow">' + linkBtn('#quiz=go:all', 'Start a quiz') + linkBtn('#quiz', 'Progress and answer log', true) + '</div>' +
    '<h2>Endless practice</h2><p>One program, small changes: each question differs from the last in one detail. Three lives; a streak multiplies the points.</p>' +
    '<div class="pickrow"><select id="ac-scope" aria-label="Topics">' + scopes.map((s) => '<option value="' + esc(s) + '">' + esc(scopeName(s)) + '</option>').join('') + '</select>' +
    '<button class="btn" id="ac-endless" type="button">Start a run</button><span class="kind" id="ac-best"></span></div>' +
    '<h2>Daily goal</h2><p>Lessons, reviews or quizzes of 10 answers a day that keep your streak going.</p><div class="pickrow" id="ac-goal">' + [1, 2, 3].map((g) =>
      '<button type="button" class="btn' + (P.goal() === g ? '' : ' ghost') + '" data-g="' + g + '" aria-pressed="' + (P.goal() === g) + '">' + g + ' a day</button>').join('') + '</div>' +
    '<h2>Progress with the app</h2><p><b>From the phone:</b> in the app, Profile, Back up progress to a file, then load that file here.</p>' +
    '<div class="pickrow"><input type="file" id="ac-import" accept=".json,application/json" aria-label="A backup file from the app"><span class="kind" id="ac-msg" role="status"></span></div>' +
    '<p><b>To the phone:</b> save a file with your lessons and quiz answers from here and the phone\'s, then restore it in the app. Restoring replaces the app\'s progress, so load your latest phone backup here first.</p>' +
    '<div class="pickrow"><button class="btn ghost" id="ac-export" type="button">Save a backup for the app</button><span class="kind">' +
    (get('appBackup', null) ? 'Includes the phone backup you loaded.' : 'No phone backup loaded yet: the file will hold only your progress from here.') + '</span></div></div>';
  side('Your progress', '<p><b>' + nDone + '</b> of ' + nodes.length + ' lessons done.</p>' + (due ? '<p><b>' + due + '</b> due for review.</p>' : '') + problemsHtml() +
    '<h3>Keys</h3><p class="kind"><b>Enter</b> check, continue<br><b>1</b> to <b>4</b> pick an answer<br><b>Ctrl+Enter</b> run the code<br><b>&rarr;</b> or <b>F10</b> step over, <b>&larr;</b> step back<br><b>Backspace</b> remove the last piece</p>');
  status('', '');
  /** @type {HTMLElement} */ (document.getElementById('ac-goal')).addEventListener('click', (e) => { const g = +(/** @type {HTMLElement} */ (e.target).dataset.g || 0); if (g) { put('goal', g); homeView(); } });
  const sel = /** @type {HTMLSelectElement} */ (document.getElementById('ac-scope'));
  const best = () => { /** @type {HTMLElement} */ (document.getElementById('ac-best')).textContent = 'Best score: ' + get('best:' + sel.value, 0); };
  sel.addEventListener('change', best); best();
  /** @type {HTMLElement} */ (document.getElementById('ac-endless')).addEventListener('click', () => go('endless=' + sel.value));
  /** @type {HTMLElement} */ (document.getElementById('ac-import')).addEventListener('change', (e) => {
    const f = /** @type {HTMLInputElement} */ (e.target).files?.[0];
    const msg = /** @type {HTMLElement} */ (document.getElementById('ac-msg'));
    if (!f) return;
    f.text().then((t) => {
      const j = JSON.parse(t);
      const set = j.prefs && j.prefs.cppquiz && j.prefs.cppquiz.completed;
      if (j.app !== 'cppquiz' || !set) throw new Error('not a C++ Quiz backup');
      const dd = done();
      set.v.forEach((/** @type {string} */ id) => { if (nodeById.has(id)) dd.add(id); });
      put('done', Array.from(dd));
      put('appBackup', j);
      const added = j.files ? mergeLog(j.files) : 0;
      msg.textContent = plural(set.v.length, 'lesson') + ' and ' + plural(added, 'new quiz answer') + ' imported.';
      setTimeout(homeView, 900);
    }).catch((err) => { msg.textContent = 'Could not read it: ' + err.message; });
  });
  /** @type {HTMLElement} */ (document.getElementById('ac-export')).addEventListener('click', exportForApp);
}

/** The exercises waiting for review, soonest first (what the editor's Problems list showed). */
function problemsHtml() {
  const s = P.srs();
  const ids = Object.keys(s).filter((id) => nodeOfItem.has(id)).sort((a, b) => s[a].due - s[b].due);
  if (!ids.length) return '<p class="kind">No exercises waiting. The ones you miss come back for review after 1, 3, 7, 14 and 30 days.</p>';
  const t = today();
  return '<details class="ac-probs"><summary>' + plural(ids.length, 'exercise') + ' in review</summary><ul>' + ids.slice(0, 60).map((id) => {
    const n = nodeOfItem.get(id), d = s[id].due - t;
    return '<li><a href="#review=' + encodeURIComponent(id) + '">' + esc(n ? n.title : id) + '</a> <span class="kind">' + (d <= 0 ? 'due' : 'in ' + plural(d, 'day')) + '</span></li>';
  }).join('') + '</ul></details>';
}

/** A backup the app can restore: the loaded phone backup (if any) with this browser's lessons and misses added. */
function exportForApp() {
  const base = get('appBackup', null) || { app: 'cppquiz', version: 1, prefs: { cppquiz: {
    onboarded: { t: 'b', v: true }, placementDone: { t: 'b', v: true }, ids2: { t: 'b', v: true } } } };
  const out = JSON.parse(JSON.stringify(base));
  out.prefs = out.prefs || {};
  const pc = /** @type {any} */ (out.prefs.cppquiz = out.prefs.cppquiz || {});
  const was = new Set(pc.completed ? pc.completed.v : []);
  done().forEach((id) => was.add(id));
  pc.completed = { t: 'set', v: Array.from(was) };
  const missed = new Set(pc.missed ? pc.missed.v : []);
  Object.keys(P.srs()).forEach((id) => missed.add(id));
  pc.missed = { t: 'set', v: Array.from(missed) };
  // the quiz log: the phone's (merged when its backup was loaded) and this browser's, each answer once
  if (out.files) mergeLog(out.files);
  out.files = Object.assign({}, out.files || {}, logFiles());
  const blob = new Blob([JSON.stringify(out, null, 1)], { type: 'application/json' });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = 'cppquiz-progress.json';
  document.body.appendChild(a);
  a.click();
  setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 500);
}

/* ---------------- one course ---------------- */
/** @param {string} id */
function courseView(id) {
  const c = /** @type {any} */ (A.courses.find((x) => x.id === id));
  const d = done();
  const nodes = courseNodes(c);
  nav('home');
  head(esc(c.title), '<a href="#">App courses</a>');
  U.ed.innerHTML = '<div class="md wide"><p class="sub">' + esc(c.blurb) + '</p>' + c.chapters.map((/** @type {string} */ cid) => {
    const ch = chById.get(cid);
    if (!ch) return '';
    return '<h2>' + esc(ch.title) + '</h2>' + (ch.desc ? '<p class="kind">' + esc(ch.desc) + '</p>' : '') + '<ol class="ac-lessons">' + ch.nodes.map((/** @type {any} */ n) => {
      const o = lessonOutline(n.id);
      return '<li class="' + (d.has(n.id) ? 'done' : '') + '"><a href="#lesson=' + encodeURIComponent(n.id) + '"><span class="ic" aria-hidden="true">' + (d.has(n.id) ? '&#10003;' : n.boss ? '&#9733;' : '') + '</span>' +
        '<span class="n">' + esc(n.title) + (d.has(n.id) ? '<span class="sr-only"> (done)</span>' : '') + '</span><span class="kind">' +
        (n.boss ? 'Challenge: CppQuiz puzzles' : plural(o.ex, 'exercise') + (o.trace ? ', with a step-through' : '')) + '</span></a></li>';
    }).join('') + '</ol>';
  }).join('') + '</div>';
  const n = nodes.filter((x) => d.has(x.id)).length;
  const next = nodes.find((x) => !d.has(x.id));
  side('Course', '<p><b>' + n + '</b> of ' + nodes.length + ' lessons done.</p>' + (next ? '<p>Next up: <b>' + esc(next.title) + '</b></p>' : '<p>All done.</p>'),
    next ? '<span class="grow"></span>' + linkBtn('#lesson=' + encodeURIComponent(next.id), 'Open') : '');
  status('', next ? 'Enter opens the next lesson' : '');
  keys.handler = (e) => { if (e.key === 'Enter' && next) go('lesson=' + next.id); };
}

/* ---------------- playground ---------------- */
const PLAY_START = '#include <iostream>\n\nstruct Animal {\n    virtual void speak() const { std::cout << "...\\n"; }\n    virtual ~Animal() = default;\n};\n\n' +
  'struct Dog : Animal {\n    void speak() const override { std::cout << "Woof\\n"; }\n};\n\nint main() {\n    Dog d;\n    const Animal& a = d;\n    a.speak();\n}\n';
function playView() {
  nav('play');
  head('Playground', 'App courses');
  tabs('playground.cpp');
  let text = get('play', PLAY_START);
  const ta = codeEditor(text, (v) => { text = v; put('play', v); });
  U.tools.innerHTML = '<button type="button" class="btn sm" title="Compile and run on Compiler Explorer (Ctrl+Enter)">&#9654; Run</button>';
  U.tools.onclick = (e) => { if (/** @type {HTMLElement} */ (e.target).closest('button')) runSource(text); };
  keys.runner = () => runSource(text);
  side('Playground', '<p>Write any C++ and press <b>Run</b> or <b>Ctrl+Enter</b>. It compiles with g++ 13.2 (' + esc(FLAGS) + ') on Compiler Explorer, so it needs a network connection.</p>' +
    '<p class="kind">Your code is saved in this browser. Common headers are added for you, so <code>#include</code> lines are optional.</p>',
    '<button class="btn ghost" type="button" data-a="reset">Reset</button><span class="grow"></span><button class="btn" type="button" data-a="run">Run</button>');
  U.sideF.onclick = (e) => {
    const a = /** @type {HTMLElement} */ (e.target).dataset.a;
    if (a === 'run') runSource(text);
    else if (a === 'reset') { text = PLAY_START; put('play', text); ta.value = text; ta.dispatchEvent(new Event('input')); }
  };
  status('', 'Ctrl+Enter to run');
}

/* ---------------- a lesson ---------------- */
/** @param {string} nodeId @param {number} no */
async function lessonView(nodeId, no) {
  const course = /** @type {any} */ (courseOf(nodeId));
  nav('home');
  head(esc(nodeById.get(nodeId).title), '<a href="#">App courses</a> &rsaquo; <a href="#course=' + encodeURIComponent(course.id) + '">' + esc(course.title) + '</a>');
  U.ed.innerHTML = '<p class="kind">Loading the lesson...</p>';
  side('Lesson', '');
  await ensure([course.id]);
  if (no !== routeNo) return;
  const node = nodeById.get(nodeId);
  const crumb = '<a href="#">App courses</a> &rsaquo; <a href="#course=' + encodeURIComponent(course.id) + '">' + esc(course.title) + '</a>';
  session(stepsOf(node), {
    title: esc(node.title), crumb,
    finish: (scored) => {
      markDone(nodeId);
      P.countToday();
      const right = scored.filter(Boolean).length;
      const list = courseNodes(course);
      const nxt = list[list.findIndex((/** @type {any} */ n) => n.id === nodeId) + 1];
      head(esc(node.title), crumb);
      tabs();
      term();
      U.ed.innerHTML = '<div class="md center"><p class="kind">Lesson complete</p><div class="big">' + (scored.length ? right + ' / ' + scored.length : '&#10003;') + '</div>' +
        '<p class="kind">' + (scored.length ? 'right on the first try' : '') + (scored.length > right ? ' &middot; the others are in Review' : '') + '</p></div>';
      side('Done', '<p><b>' + esc(node.title) + '</b> is marked as done.</p>' + (nxt ? '<p>Next: <b>' + esc(nxt.title) + '</b></p>' : '<p>That was the last lesson of the course.</p>'),
        linkBtn('#course=' + encodeURIComponent(course.id), 'Course', true) + '<span class="grow"></span>' + (nxt ? linkBtn('#lesson=' + encodeURIComponent(nxt.id), 'Next lesson') : ''));
      status('', nxt ? 'Enter opens the next lesson' : 'Complete');
      keys.handler = (e) => { if (e.key === 'Enter' && nxt) go('lesson=' + nxt.id); };
    },
  });
}

/* ---------------- review: the missed exercises that are due ---------------- */
/** @param {string} one an exercise to try again, or '' for everything due @param {number} no */
async function reviewView(one, no) {
  const ids = one ? [one] : P.due();
  nav('review');
  head('Review', 'App courses');
  await ensure(/** @type {string[]} */ ([...new Set(ids.map(courseOfItem).filter(Boolean))]));
  if (no !== routeNo) return;
  const steps = shuffle(ids).map(itemStep).filter(Boolean);
  if (!steps.length) {
    U.ed.innerHTML = '<div class="md center"><p class="kind">Review</p><div class="big">0</div><p class="kind">Nothing is due. Missed questions come back here after 1, 3, 7, 14 and 30 days.</p></div>';
    side('All caught up', problemsHtml(), '<span class="grow"></span>' + linkBtn('#', 'Courses'));
    status('', 'nothing due');
    return;
  }
  session(steps, {
    title: 'Review', crumb: 'App courses', review: true, noRetry: true,
    finish: (scored) => {
      P.countToday();
      const right = scored.filter(Boolean).length;
      head('Review complete', 'App courses');
      tabs();
      term();
      U.ed.innerHTML = '<div class="md center"><div class="big">' + right + ' / ' + scored.length + '</div>' +
        '<p class="kind">Right answers come back later and later; misses come back tomorrow.</p></div>';
      side('Done', '<p>' + (P.due().length ? P.due().length + ' more due.' : 'Nothing else is due today.') + '</p>', '<span class="grow"></span>' + linkBtn('#', 'Courses'));
      status('', 'Complete');
    },
  });
}

export function courses() {
  window.addEventListener('hashchange', route);
  route();
}
