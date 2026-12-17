/* C++ Study Guide: the one entry point of every page.
 *
 * A page declares <body data-kind="lesson|quiz|home|..." data-topic="..."> and loads, in this order:
 *   assets/data/lessons.js          the lesson registry (a classic script, also read by the Node tools)
 *   assets/data/*.js                any data the page needs (quiz questions, puzzles...), also classic scripts
 *   <script type="module" src="js/main.js">
 * Classic scripts run while the page is parsed and modules after it, so the data is always there before this runs.
 * Interactive widgets are declared as data, not code:
 *   <script type="application/json" data-widget="stepper" data-target="#st-ptr">{ ...config... }</script>
 * Only the module for the page's kind is loaded. */
import { $, $$ } from './core/dom.js';
import { esc, fmt, mdLite } from './core/format.js';
import { highlight } from './core/highlight.js';
import { store } from './core/store.js';
import { TOPICS } from './core/registry.js';
import { renderCodeBlocks } from './ui/codeblocks.js';
import { buildHeader } from './ui/header.js';

/** Widget name -> loader of a function (target element, config). */
const WIDGETS = {
  stepper: () => import('./widgets/stepper.js').then((m) => m.stepper),
  threadsim: () => import('./widgets/threadsim.js').then((m) => m.threadsim),
  memsim: () => import('./widgets/memsim.js').then((m) => m.memsim),
  // a lesson quiz names its questions by lesson id: { "quiz": "basics" }
  quiz: () => import('./widgets/quiz.js').then((m) => (el, cfg) => m.quiz(el, cfg.quiz ? window.CT.quizData[cfg.quiz] : cfg)),
};

/** Page kind -> what to run once the header is built. */
const PAGES = {
  lesson: async (main) => { const m = await import('./pages/lesson.js'); m.buildLesson(main); m.buildPager(main, 'lesson'); m.phaseLine(main, 'lesson'); },
  quiz: async (main) => { main.classList.add('solo'); const m = await import('./pages/lesson.js'); m.buildPager(main, 'quiz'); m.phaseLine(main, 'quiz'); },
  home: async (main) => { main.classList.add('solo'); (await import('./pages/home.js')).home(); },
  checklist: async (main) => { main.classList.add('solo'); (await import('./pages/checklist.js')).checklist(main); },
  mock: async (main) => { main.classList.add('solo'); (await import('./pages/mock.js')).mock(); },
  puzzles: async (main) => { main.classList.add('solo'); (await import('./pages/puzzles.js')).puzzles(); },
  assess: async (main) => { main.classList.add('solo'); (await import('./pages/assess.js')).assess('#assess'); },
  review: async (main) => { main.classList.add('solo'); (await import('./pages/review.js')).review('#review'); },
  session: async (main) => { main.classList.add('solo'); (await import('./pages/session.js')).session($('#session', main)); },
  today: async (main) => { main.classList.add('solo'); (await import('./pages/today.js')).today($('#today', main)); },
  courses: async () => { (await import('./pages/courses.js')).courses(); },
};

/** Mounts one widget: loads its module, then runs it on its target with its JSON config. */
async function mountWidget(/** @type {HTMLScriptElement} */ s) {
  if (s.dataset.mounted) return;
  s.dataset.mounted = '1';
  const load = WIDGETS[s.dataset.widget];
  const el = $(s.dataset.target);
  if (!load || !el) { console.error('Unknown widget or missing target', s.dataset.widget, s.dataset.target); return; }
  try {
    (await load())(el, JSON.parse(s.textContent));
  } catch (e) {
    console.error(e);
    el.textContent = 'This interactive part could not start. Reload the page to try again.';
  }
}

/* Widgets mount when they come within about a screen of the viewport, so a long lesson loads and runs only the
   simulators you reach. When printing (and in the PDF build, which emulates print media) they all mount up front. */
async function mountWidgets() {
  const all = /** @type {HTMLScriptElement[]} */ ($$('script[type="application/json"][data-widget]'));
  const mountAll = () => Promise.all(all.map(mountWidget));
  if (!('IntersectionObserver' in window) || matchMedia('print').matches) return mountAll();
  addEventListener('beforeprint', () => { mountAll(); });
  const byTarget = new Map();
  const io = new IntersectionObserver((entries) => entries.forEach((e) => {
    if (!e.isIntersecting) return;
    io.unobserve(e.target);
    mountWidget(byTarget.get(e.target));
  }), { rootMargin: '100% 0px' });
  for (const s of all) {
    const el = $(s.dataset.target);
    if (!el) { mountWidget(s); continue; }                 // reports the missing target
    byTarget.set(el, s);
    io.observe(el);
  }
}

async function boot() {
  window.CT.migrate(store);
  const kind = document.body.dataset.kind || 'lesson';
  renderCodeBlocks();
  buildHeader(kind);
  const main = $('main');
  const page = PAGES[kind];
  if (page && main) await page(main);
  await mountWidgets();
  const pt = $('#progress-tools');
  if (pt) (await import('./progress/codes.js')).progressTools(pt);
  window.CT.ready = true;                                   // tools that drive the pages (the PDF build) wait for this
  document.dispatchEvent(new CustomEvent('ct:ready'));
}

/* What the one-off widget scripts in some lessons (<script type="module"> blocks) use. Kept small on purpose. */
Object.assign(window.CT, { TOPICS, highlight, fmt, esc, mdLite });

/* offline support: manifest + service worker (only on http/https). The worker serves from its cache first, which would
   hide every edit while developing, so on localhost it is off unless localStorage has cpptrain:dev-sw (to test offline). */
if (/^https?:$/.test(location.protocol)) {
  const link = document.createElement('link');
  link.rel = 'manifest';
  link.href = 'manifest.webmanifest';
  document.head.appendChild(link);
  const dev = /^(localhost|127\.0\.0\.1|\[::1\])$/.test(location.hostname) && !localStorage.getItem('cpptrain:dev-sw');
  if ('serviceWorker' in navigator) {
    if (!dev) navigator.serviceWorker.register('sw.js').catch(() => { /* optional */ });
    else navigator.serviceWorker.getRegistrations().then((rs) => rs.forEach((r) => r.unregister())).catch(() => { /* optional */ });
  }
}

boot().catch((e) => console.error(e));
