import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';
import { DAY, dayNo, INTERVALS, allCards, dueCount, dueCards, weakTotal, studyDay, bump, passed, nextLesson, deeperBlock } from '../progress/study.js';

/* flashcards: deck is a list of mock-bank entries; onDone gets { total, again } */
export function cardsRun(root, deck, onDone) {
  const st = store.get('cards', {});
  const failed = {};
  const queue = shuffle(deck.slice());
  const total = deck.length;
  let gotIt = 0, onKey = null;
  const stop = () => { if (onKey) { document.removeEventListener('keydown', onKey); onKey = null; } };
  function finish() {
    stop();
    store.set('cards', st);
    bump('cards', total);
    onDone({ total, again: Object.keys(failed).length });
  }
  function show() {
    if (!queue.length) { finish(); return; }
    const c = queue[0];
    const t = topicOf(c.topic);
    root.innerHTML = '<div class="q-top"><span>Card ' + (gotIt + 1) + ' of ' + total + (t ? ' &middot; ' + esc(t.title) : '') + '</span><span>' + Object.keys(failed).length + ' to repeat</span></div>' +
      '<div class="q-bar"><span style="width:' + (gotIt / total) * 100 + '%"></span></div>' +
      '<div class="flash"><p class="q-text">' + fmt(c.q) + '</p><p class="ck-note">Answer it aloud first, then reveal.</p>' +
      '<div class="flash-a" hidden>' + c.a + '</div></div>' +
      '<div class="pickrow"><button class="btn" id="creveal" type="button">Show the answer</button>' +
      '<button class="btn" id="cgot" type="button" hidden>I knew it</button><button class="btn ghost" id="cagain" type="button" hidden>Again</button></div>';
    const reveal = () => { $('.flash-a', root).hidden = false; $('#creveal', root).hidden = true; $('#cgot', root).hidden = false; $('#cagain', root).hidden = false; $('#cgot', root).focus(); };
    const grade = (ok) => {
      const prev = st[c.id];
      queue.shift();
      if (ok) {
        st[c.id] = failed[c.id] ? { b: 1, d: dayNo() + INTERVALS[1] } : (() => { const b = Math.min((prev ? prev.b : 0) + 1, 5); return { b, d: dayNo() + INTERVALS[b] }; })();
        gotIt++;
      } else {
        failed[c.id] = true;
        st[c.id] = { b: 0, d: dayNo() };
        queue.push(c);
      }
      show();
    };
    $('#creveal', root).addEventListener('click', reveal);
    $('#cgot', root).addEventListener('click', () => grade(true));
    $('#cagain', root).addEventListener('click', () => grade(false));
    stop();
    onKey = (e) => {
      if (e.ctrlKey || e.metaKey || e.altKey || /^(INPUT|TEXTAREA|SELECT)$/.test((e.target.tagName || ''))) return;
      const shown = !$('.flash-a', root).hidden;
      if (!shown && (e.key === ' ' || e.key === 'Enter')) { e.preventDefault(); reveal(); }
      else if (shown && (e.key === 'g' || e.key === 'ArrowRight')) { e.preventDefault(); grade(true); }
      else if (shown && (e.key === 'a' || e.key === 'ArrowLeft')) { e.preventDefault(); grade(false); }
    };
    document.addEventListener('keydown', onKey);
  }
  if (!total) { onDone({ total: 0, again: 0 }); return; }
  show();
}
