import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';
import { openSearch } from './search.js';

export function buildHeader(kind) {
  const cur = document.body.dataset.topic;
  const links = '<a href="today.html"' + (kind === 'today' ? ' class="cur"' : '') + '>Today\'s plan</a>' + '<a href="study-checklist.html"' + (kind === 'checklist' ? ' class="cur"' : '') + '>Study checklist</a>' + '<a href="courses.html"' + (kind === 'courses' ? ' class="cur"' : '') + '>App courses</a>' +
    '<a href="review.html"' + (kind === 'review' ? ' class="cur"' : '') + '>Review my mistakes</a>' +
    '<a href="assess.html"' + (kind === 'assess' ? ' class="cur"' : '') + '>Level check</a>' +
    '<a href="mock-interview.html"' + (kind === 'mock' ? ' class="cur"' : '') + '>Mock questions</a>' +
    '<a href="puzzles.html"' + (kind === 'puzzles' ? ' class="cur"' : '') + '>C++ Puzzles</a>' + TOPICS.map((t) =>
    '<a href="' + t.file + '"' + (t.id === cur && kind === 'lesson' ? ' class="cur"' : '') + '>' + t.n + '. ' + esc(t.title) + '</a>' +
    '<a href="' + t.quiz + '"' + (t.id === cur && kind === 'quiz' ? ' class="cur"' : '') + '>&nbsp;&nbsp;&nbsp;&nbsp;&#8627; Quiz</a>').join('');
  const h = document.createElement('header');
  h.className = 'top';
  h.innerHTML = '<a class="brand" href="index.html"><span class="logo">C++</span><span>Study Guide</span></a><span class="spacer"></span>' +
    '<button class="icon-btn" id="search-btn" type="button" aria-label="Search the lessons (press /)">&#128269;</button>' +
    '<details class="menu"><summary>Topics &#9662;</summary><div class="panel">' + links + '</div></details>' +
    '<button class="icon-btn" id="theme" type="button" aria-label="Toggle light or dark theme">&#9680;</button><div class="progress"></div>';
  document.body.prepend(h);
  const mainEl = $('main');
  if (mainEl) {
    if (!mainEl.id) mainEl.id = 'content';
    mainEl.tabIndex = -1;
    const skip = document.createElement('a');
    skip.className = 'skip';
    skip.href = '#' + mainEl.id;
    skip.textContent = 'Skip to content';
    document.body.prepend(skip);
  }
  h.setAttribute('role', 'banner');
  $('#search-btn').addEventListener('click', openSearch);
  document.addEventListener('keydown', (e) => {
    if (e.key === '/' && !/^(INPUT|TEXTAREA|SELECT)$/.test((e.target.tagName || '')) && !e.ctrlKey && !e.metaKey) { e.preventDefault(); openSearch(); }
  });
  $('#theme').addEventListener('click', () => {
    const root = document.documentElement;
    const dark = root.dataset.theme !== 'light';
    root.dataset.theme = dark ? 'light' : 'dark';
    store.set('theme', root.dataset.theme);
    $('#theme').setAttribute('aria-pressed', String(root.dataset.theme === 'dark'));
  });
  $('#theme').setAttribute('aria-pressed', String(document.documentElement.dataset.theme !== 'light'));
  document.addEventListener('click', (e) => { const m = $('.menu', h); if (m && !m.contains(e.target)) m.open = false; });
}
