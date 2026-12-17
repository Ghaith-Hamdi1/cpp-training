import { $ } from '../core/dom.js';
import { esc } from '../core/format.js';
import { store } from '../core/store.js';
import { TOPICS } from '../core/registry.js';
import { openSearch } from './search.js';
import { icon } from './icons.js';

/* The theme: 'system' (no stored value: follow the operating system), 'light' or 'dark' (stored in cpptrain:theme and
   applied before the page paints by the snippet in each page's <head>). */
const THEMES = ['system', 'light', 'dark'];
const THEME_LABEL = { system: 'Theme: system', light: 'Theme: light', dark: 'Theme: dark' };
const THEME_ICON = { system: 'themeAuto', light: 'sun', dark: 'moon' };

function currentTheme() {
  const t = store.get('theme', null);
  return t === 'light' || t === 'dark' ? t : 'system';
}

function applyTheme(btn, t) {
  const root = document.documentElement;
  if (t === 'system') { delete root.dataset.theme; store.remove('theme'); }
  else { root.dataset.theme = t; store.set('theme', t); }
  const next = THEMES[(THEMES.indexOf(t) + 1) % THEMES.length];
  btn.innerHTML = icon(THEME_ICON[t]);
  btn.setAttribute('aria-label', THEME_LABEL[t] + '. Switch to ' + next + '.');
  btn.title = THEME_LABEL[t];
}

/** The top app bar: brand, search, the Lessons menu and the theme switch, plus the skip link. */
export function buildHeader(kind) {
  const cur = document.body.dataset.topic;
  const link = (href, text, on, cls) => '<a href="' + href + '"' + (on || cls ? ' class="' + [on ? 'cur' : '', cls || ''].join(' ').trim() + '"' : '') + (on ? ' aria-current="page"' : '') + '>' + text + '</a>';
  const tools = [
    ['today.html', "Today's plan", 'today'], ['study-checklist.html', 'Study checklist', 'checklist'], ['courses.html', 'App courses', 'courses'],
    ['review.html', 'Review my mistakes', 'review'], ['assess.html', 'Level check', 'assess'], ['mock-interview.html', 'Mock questions', 'mock'],
    ['puzzles.html', 'C++ Puzzles', 'puzzles'],
  ];
  const links = '<p class="group">Practice</p>' + tools.map(([h, t, k]) => link(h, t, kind === k)).join('') +
    '<hr><p class="group">Lessons</p>' + TOPICS.map((t) => link(t.file, t.n + '. ' + esc(t.title), t.id === cur && kind === 'lesson') +
      link(t.quiz, 'Quiz', t.id === cur && kind === 'quiz', 'sub')).join('');
  const h = document.createElement('header');
  h.className = 'top';
  h.innerHTML = '<a class="brand" href="index.html" aria-label="C++ Study Guide, home"><span class="logo" aria-hidden="true">C++</span><span>Study Guide</span></a><span class="spacer"></span>' +
    '<button class="icon-btn" id="search-btn" type="button" aria-label="Search the lessons (press /)" title="Search (/)">' + icon('search') + '</button>' +
    '<details class="menu"><summary>Lessons ' + icon('expand') + '</summary><nav class="panel" aria-label="Lessons and practice">' + links + '</nav></details>' +
    '<button class="icon-btn" id="theme" type="button"></button><div class="progress"></div>';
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
    const t = /** @type {HTMLElement} */ (e.target);
    if (e.key === '/' && !/^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName || '') && !e.ctrlKey && !e.metaKey) { e.preventDefault(); openSearch(); }
  });
  const themeBtn = $('#theme');
  applyTheme(themeBtn, currentTheme());
  themeBtn.addEventListener('click', () => applyTheme(themeBtn, THEMES[(THEMES.indexOf(currentTheme()) + 1) % THEMES.length]));
  const menu = /** @type {HTMLDetailsElement} */ ($('.menu', h));
  document.addEventListener('click', (e) => { if (!menu.contains(/** @type {Node} */ (e.target))) menu.open = false; });
  menu.addEventListener('keydown', (e) => { if (e.key === 'Escape' && menu.open) { menu.open = false; $('summary', menu).focus(); } });
  menu.addEventListener('toggle', () => { if (menu.open) { const c = $('.panel a.cur', menu); if (c) c.scrollIntoView({ block: 'center' }); } });
}
