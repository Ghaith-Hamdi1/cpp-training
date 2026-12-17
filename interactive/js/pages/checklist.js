import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';

/* ---------------- study checklist page ---------------- */
export function checklist(main) {
  const KEY = 'checklist';
  const boxes = $$('input[type="checkbox"][data-ck]', main);
  const done = new Set(store.get(KEY, []));
  const off = new Set(store.get('checklist-off', []));       // lesson or quiz boxes the user unticked on purpose
  const sections = $$('section[data-ck-section]', main);
  /* A section or quiz box of a lesson follows the lesson itself: a section ticked "I understand this" in the lesson, or a quiz
     that has been taken, shows ticked here, and ticking or unticking a section box here updates the lesson. */
  const lessonKey = (b) => {
    const m = /^([a-z0-9]+)-(.+)$/.exec(b.dataset.ck);
    return m && CT.lessons.some((l) => l.id === m[1]) ? { id: m[1], sec: m[2] } : null;
  };
  const derived = (b) => {
    const lk = lessonKey(b);
    if (!lk) return false;
    return lk.sec === 'quiz' ? !!store.get('quiz:' + lk.id, null) : store.get('done:' + lk.id, []).indexOf(lk.sec) >= 0;
  };
  const sum = $('#ck-summary', main);

  const tabs = $$('.ck-tab', main);
  function showTab(id, remember) {
    const hit = sections.some((s) => s.id === id) ? id : (sections[0] || {}).id;
    sections.forEach((s) => { s.hidden = s.id !== hit; });
    tabs.forEach((t) => { const on = t.dataset.tab === hit; t.classList.toggle('on', on); t.setAttribute('aria-selected', String(on)); t.tabIndex = on ? 0 : -1; });
    if (remember) { store.set('cktab', hit); try { history.replaceState(null, '', '#' + hit); } catch (e) { /* file: pages */ } }
  }
  tabs.forEach((t, i) => {
    t.addEventListener('click', () => showTab(t.dataset.tab, true));
    t.addEventListener('keydown', (e) => {
      const to = e.key === 'ArrowRight' ? i + 1 : e.key === 'ArrowLeft' ? i - 1 : -1;
      if (to < 0 || !tabs[(to + tabs.length) % tabs.length]) return;
      e.preventDefault();
      const nt = tabs[(to + tabs.length) % tabs.length];
      showTab(nt.dataset.tab, true);
      nt.focus();
    });
  });
  if (tabs.length) showTab(decodeURIComponent(location.hash.slice(1)) || store.get('cktab', ''), false);

  function paint() {
    boxes.forEach((b) => b.closest('label').classList.toggle('on', b.checked));
    sections.forEach((s) => {
      const bs = $$('input[data-ck]', s);
      const n = bs.filter((b) => b.checked).length;
      const c = $('.ck-count', s);
      if (c) c.textContent = n + ' / ' + bs.length;
      s.classList.toggle('complete', bs.length > 0 && n === bs.length);
      const t = tabs.find((x) => x.dataset.tab === s.id);
      if (t) { $('.ck-tab-count', t).textContent = n + '/' + bs.length; t.classList.toggle('complete', bs.length > 0 && n === bs.length); }
    });
    const total = boxes.length;
    const n = boxes.filter((b) => b.checked).length;
    if (sum) {
      $('.ck-text', sum).textContent = n + ' of ' + total + ' done' + (total && n === total ? ': everything is ticked. Good luck!' : '');
      const bar = $('.bar-track', sum);
      bar.setAttribute('aria-valuenow', String(n));
      bar.setAttribute('aria-valuemax', String(total));
      $('span', bar).style.width = (total ? (n / total) * 100 : 0) + '%';
    }
  }

  boxes.forEach((b) => {
    const k = b.dataset.ck;
    b.checked = done.has(k) || (derived(b) && !off.has(k));
    b.addEventListener('change', () => {
      const lk = lessonKey(b);
      if (b.checked) { done.add(k); off.delete(k); } else { done.delete(k); if (derived(b)) off.add(k); }
      if (lk && lk.sec !== 'quiz') {                                    // keep the lesson's own "I understand" ticks in step
        const d = store.get('done:' + lk.id, []).filter((x) => x !== lk.sec);
        if (b.checked) d.push(lk.sec);
        store.set('done:' + lk.id, d);
      }
      store.set(KEY, Array.from(done));
      store.set('checklist-off', Array.from(off));
      paint();
    });
  });

  // Live results from the lessons and quizzes completed on this device.
  $$('[data-lesson]', main).forEach((el) => {
    const id = el.dataset.lesson;
    const total = store.get('total:' + id, 0);
    el.textContent = total ? store.get('done:' + id, []).length + '/' + total + ' sections' : 'not started';
  });
  $$('[data-quiz]', main).forEach((el) => {
    const q = store.get('quiz:' + el.dataset.quiz, null);
    el.textContent = q ? 'quiz best ' + q.best + '%' : 'quiz not taken';
  });

  const reset = $('#ck-reset', main);
  if (reset) {
    reset.addEventListener('click', () => {
      if (!confirm('Untick every item on this checklist? Lesson progress and quiz scores are not affected.')) return;
      done.clear();
      store.set(KEY, []);
      boxes.forEach((b) => { if (derived(b)) off.add(b.dataset.ck); b.checked = false; });
      store.set('checklist-off', Array.from(off));
      paint();
    });
  }
  paint();
}
