import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';

export function phaseLine(main, kind) {
  const t = topicOf(document.body.dataset.topic);
  const ph = t && (CT.phases || []).filter((p) => p.n === t.phase)[0];
  const h1 = $('h1', main);
  if (!ph || !h1) return;
  const roadmap = 'https://github.com/Ghaith-Hamdi1/cpp-training/blob/main/docs/reading/roadmap/' + ph.page;
  const el = document.createElement('p');
  el.className = 'eyebrow';
  el.innerHTML = '<b>Phase ' + ph.n + ' of ' + CT.phases.length + '</b>: ' + esc(ph.name) + ' &middot; ' + (kind === 'quiz' ? 'quiz for ' : '') + 'lesson ' + t.n + ' of ' + TOPICS.length +
    ' &middot; <a href="session.html?topic=' + t.id + '">study session</a> &middot; <a href="study-checklist.html#phase-' + ph.n + '">checklist</a> &middot; <a href="' + roadmap + '">book reading</a>';
  h1.parentNode.insertBefore(el, h1);
}

export function buildPager(main, kind) {
  const t = topicOf(document.body.dataset.topic);
  if (!t) return;
  const prev = TOPICS[t.n - 2];
  const next = TOPICS[t.n];
  const p = document.createElement('div');
  p.className = 'pager';
  if (kind === 'lesson') {
    p.innerHTML = (prev ? '<a class="btn ghost" href="' + prev.file + '">&larr; ' + esc(prev.title) + '</a>' : '<span></span>') +
      '<a class="btn" href="' + t.quiz + '">Take the quiz &rarr;</a>' +
      (next ? '<a class="btn ghost" href="' + next.file + '">' + esc(next.title) + ' &rarr;</a>' : '<span></span>');
  } else {
    p.innerHTML = '<a class="btn ghost" href="' + t.file + '">&larr; Back to the lesson</a>' +
      (next ? '<a class="btn" href="' + next.file + '">Next: ' + esc(next.title) + ' &rarr;</a>' : '<a class="btn" href="index.html">Home</a>');
  }
  main.appendChild(p);
}

export function buildLesson(main) {
  const id = document.body.dataset.topic;
  const wanted = decodeURIComponent(location.hash.slice(1));
  if (wanted && !document.getElementById(wanted)) {            // a link to a section that has moved to another lesson
    const moved = CT.resolveMoved(location.pathname.split('/').pop(), wanted);
    if (moved) { location.replace(moved); return; }
  }
  const secs = $$('main > section');
  secs.forEach((s, i) => {
    if (!s.id) s.id = 's' + (i + 1);
    if (!s.dataset.title) s.dataset.title = ($('h2', s) || {}).textContent || 'Section ' + (i + 1);
  });
  const done = new Set(store.get('done:' + id, []));
  store.set('total:' + id, secs.length);

  const aside = document.createElement('aside');
  aside.className = 'toc';
  aside.setAttribute('aria-label', 'Lesson contents');
  aside.innerHTML = '<button class="toggle" type="button" aria-expanded="false">Contents &#9662;</button><nav class="list" aria-label="Sections in this lesson"><h4>In this lesson</h4>' +
    secs.map((s) => '<a href="#' + s.id + '" data-id="' + s.id + '"><span class="tick"></span><span>' + esc(s.dataset.title) + '</span></a>').join('') +
    '<div class="count"></div></nav>';
  const layout = document.createElement('div');
  layout.className = 'layout';
  main.parentNode.insertBefore(layout, main);
  layout.append(aside, main);
  $('.toggle', aside).addEventListener('click', () => {
    $('.toggle', aside).setAttribute('aria-expanded', String(aside.classList.toggle('open')));
  });

  function paint() {
    secs.forEach((s) => {
      const a = $('a[data-id="' + s.id + '"] .tick', aside);
      if (a) a.textContent = done.has(s.id) ? '✓' : '';
      a.parentNode.title = done.has(s.id) ? 'Marked as understood' : '';
    });
    $('.count', aside).textContent = done.size + ' of ' + secs.length + ' sections understood';
    if (typeof navLabel === 'function') navLabel();
    const bar = $('.top .progress');
    if (bar) bar.style.width = (secs.length ? (done.size / secs.length) * 100 : 0) + '%';
  }

  secs.forEach((s) => {
    const lab = document.createElement('label');
    lab.className = 'done' + (done.has(s.id) ? ' on' : '');
    lab.hidden = true;                  // the button at the bottom of the section does the ticking
    lab.innerHTML = '<input type="checkbox"' + (done.has(s.id) ? ' checked' : '') + '> I understand this section';
    $('input', lab).addEventListener('change', (e) => {
      if (e.target.checked) done.add(s.id); else done.delete(s.id);
      lab.classList.toggle('on', e.target.checked);
      store.set('done:' + id, Array.from(done));
      if (e.target.checked) unoff(id + '-' + s.id);
      paint();
    });
    s.appendChild(lab);
  });
  paint();
  function navLabel() { secs.forEach((s, i) => {
    const b = $('[data-done]', s);
    const n = secs[i + 1];
    const next = n ? 'next: ' + esc(n.dataset.title) : 'take the quiz';
    if (b) b.innerHTML = (done.has(s.id) ? next.charAt(0).toUpperCase() + next.slice(1) : '&#10003; Understood, ' + next) + ' &rarr;';
  }); }

  /* one section per page: #id shows that section, prev/next buttons walk through them */
  secs.forEach((s, i) => {
    const nav = document.createElement('div');
    nav.className = 'secnav';
    const p = secs[i - 1], n = secs[i + 1];
    const topic = topicOf(id);
    nav.innerHTML = (p ? '<a class="btn sm ghost" href="#' + p.id + '">&larr; ' + esc(p.dataset.title) + '</a>' : '<span></span>') +
      '<span class="secpos">' + (i + 1) + ' / ' + secs.length + '</span>' +
      '<a class="btn sm" data-done href="' + (n ? '#' + n.id : topic ? topic.quiz : '#') + '">&#10003; Understood, ' + (n ? 'next: ' + esc(n.dataset.title) : 'take the quiz') + ' &rarr;</a>';
    $('[data-done]', nav).addEventListener('click', () => {      // tick the section, then follow the link
      const box = $('.done input', s);
      if (box && !box.checked) { box.checked = true; box.dispatchEvent(new Event('change')); }
    });
    s.appendChild(nav);
  });
  navLabel();
  aside.addEventListener('click', (e) => {                         // click a tick in the contents list to toggle it
    const t = e.target.closest ? e.target.closest('.tick') : null;
    if (!t) return;
    e.preventDefault();
    const box = $('.done input', document.getElementById(t.parentNode.dataset.id));
    if (box) { box.checked = !box.checked; box.dispatchEvent(new Event('change')); }
  });
  document.addEventListener('keydown', (e) => {                  // left / right arrows walk through the sections
    if (e.ctrlKey || e.metaKey || e.altKey || e.shiftKey || /^(INPUT|TEXTAREA|SELECT)$/.test((e.target.tagName || ''))) return;
    if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return;
    const i = secs.findIndex((s) => !s.hidden);
    const t = secs[i + (e.key === 'ArrowRight' ? 1 : -1)];
    if (t) { e.preventDefault(); location.hash = '#' + t.id; }
  });
  let intro = true;
  function show(first) {
    let cur = null;
    const h = decodeURIComponent(location.hash.slice(1));
    if (h) {
      const t = document.getElementById(h);
      cur = t && t.closest ? t.closest('main > section') : null;
    }
    if (!cur && first && !h) {                                    // no link target: resume where you stopped
      const saved = store.get('last:' + id, '');
      cur = secs.find((s) => s.id === saved) || null;
    }
    if (!cur) cur = secs[0];
    store.set('last:' + id, cur.id);
    store.set('lastinfo', { id: id, sec: cur.id, n: secs.indexOf(cur) + 1, of: secs.length, title: cur.dataset.title });
    secs.forEach((s) => { s.hidden = s !== cur; });
    Array.from(main.children).forEach((el) => {       // intro paragraphs between the title and the first section: first page only
      if (el === secs[0]) { intro = false; }
      else if (intro && el.tagName !== 'H1') el.hidden = cur !== secs[0];
    });
    intro = true;
    main.classList.toggle('last-page', cur === secs[secs.length - 1]);
    $$('a', aside).forEach((a) => {
      const on = a.dataset.id === cur.id;
      a.classList.toggle('active', on);
      if (on) a.setAttribute('aria-current', 'page'); else a.removeAttribute('aria-current');
    });
    aside.classList.remove('open');
    $('.toggle', aside).setAttribute('aria-expanded', 'false');
    if (!first || h) {
      const t = h && document.getElementById(h);
      if (t && t !== cur) t.scrollIntoView(); else window.scrollTo(0, 0);
    }
  }
  window.addEventListener('hashchange', () => show(false));
  show(true);
}
