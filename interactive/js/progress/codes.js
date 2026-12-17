import { $ } from '../core/dom.js';
import { store } from '../core/store.js';

/* ---------------- export / import of progress ---------------- */
/* Progress lives in this browser's localStorage only. The code below turns the ticks and best
   scores into a short text code that can be pasted into another browser or machine. */
const PROGRESS_KEY = /^(checklist|checklist-off|mock:missed|cards|(done|total|quiz|session|weak|log):[a-z][a-z0-9]*)$/;
const hash32 = (s) => {
  let h = 0x811c9dc5;
  for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 0x01000193) >>> 0; }
  return ('00000000' + h.toString(16)).slice(-8);
};
const b64e = (s) => btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
const b64d = (s) => atob(s.replace(/-/g, '+').replace(/_/g, '/') + '='.repeat((4 - (s.length % 4)) % 4));

export function collectProgress() {
  const d = {};
  try {
    Object.keys(localStorage).forEach((k) => {
      if (k.indexOf('cpptrain:') !== 0) return;
      const name = k.slice(9);
      if (PROGRESS_KEY.test(name)) d[name] = JSON.parse(localStorage.getItem(k));
    });
  } catch (e) { /* storage unavailable */ }
  return d;
}
export function makeCode() {
  const p = b64e(JSON.stringify({ v: 1, s: CT.schemaVersion(), d: collectProgress() }));
  return 'CPP1.' + p + '.' + hash32(p);
}
export function parseCode(text) {
  const m = /^CPP1\.([A-Za-z0-9_-]+)\.([0-9a-f]{8})$/.exec(text.replace(/\s+/g, ''));
  if (!m) throw new Error('That does not look like a progress code. It should start with CPP1.');
  if (hash32(m[1]) !== m[2]) throw new Error('The code is damaged: a character was lost or changed while copying. Copy it again.');
  let obj;
  try { obj = JSON.parse(b64d(m[1])); } catch (e) { throw new Error('The code could not be read.'); }
  if (!obj || obj.v !== 1 || !obj.d || typeof obj.d !== 'object') throw new Error('Unsupported code version.');
  const data = {};
  let count = 0;
  Object.keys(obj.d).forEach((k) => {
    const v = obj.d[k];
    if (!PROGRESS_KEY.test(k)) return;
    if (k === 'checklist' || k === 'checklist-off' || k === 'mock:missed' || k.indexOf('done:') === 0) {
      if (Array.isArray(v) && v.length <= 300 && v.every((x) => typeof x === 'string' && /^[\w-]{1,40}$/.test(x))) { data[k] = v; count += v.length; }
    } else if (k.indexOf('weak:') === 0) {           // question text -> right answers since the miss
      if (v && typeof v === 'object' && !Array.isArray(v) && Object.keys(v).length <= 500 &&
          Object.keys(v).every((q) => q.length <= 4000 && (v[q] === 0 || v[q] === 1))) { data[k] = v; count += Object.keys(v).length; }
    } else if (k.indexOf('log:') === 0) {            // the last answers: [minute, question hash, 1|0]
      if (Array.isArray(v) && v.length <= 40 && v.every((e) => Array.isArray(e) && e.length === 3 && Number.isInteger(e[0]) && e[0] > 0 &&
          typeof e[1] === 'string' && /^[0-9a-z]{1,8}$/.test(e[1]) && (e[2] === 0 || e[2] === 1))) { data[k] = v; count += v.length; }
    } else if (k === 'cards') {                      // recap card -> { b: Leitner box, d: day it is due }
      if (v && typeof v === 'object' && !Array.isArray(v) && Object.keys(v).length <= 2000 &&
          Object.keys(v).every((c) => /^[\w:.-]{1,80}$/.test(c) && v[c] && Number.isInteger(v[c].b) && v[c].b >= 0 && v[c].b <= 5 && Number.isInteger(v[c].d))) {
        data[k] = v; count += Object.keys(v).length;
      }
    } else if (k.indexOf('session:') === 0) {        // the last study session: { d: day, pct, cards }
      if (v && [v.d, v.pct, v.cards].every((x) => Number.isInteger(x) && x >= 0) && v.pct <= 100) { data[k] = { d: v.d, pct: v.pct, cards: v.cards }; count++; }
    } else if (k.indexOf('total:') === 0) {
      if (Number.isInteger(v) && v >= 0 && v <= 1000) data[k] = v;
    } else if (v && [v.best, v.last, v.total].every((x) => Number.isInteger(x) && x >= 0 && x <= 1000)) {
      data[k] = { best: v.best, last: v.last, total: v.total };
      count++;
    }
  });
  if (!Object.keys(data).length) throw new Error('The code contains no progress.');
  const schema = Number.isInteger(obj.s) && obj.s >= 1 && obj.s <= 99 ? obj.s : 1;
  return { data, count, schema };
}
export function applyProgress(data, replace, schema) {
  if (replace) {
    try { Object.keys(localStorage).forEach((k) => { if (k.indexOf('cpptrain:') === 0 && PROGRESS_KEY.test(k.slice(9))) localStorage.removeItem(k); }); } catch (e) { /* ignore */ }
  }
  Object.keys(data).forEach((k) => {
    const v = data[k];
    const cur = store.get(k, null);
    if (cur === null) store.set(k, v);
    else if (k.indexOf('log:') === 0) {                                                    // both logs, by time, the last 40
      const seen = new Set();
      store.set(k, [].concat(cur, v).filter((e) => { const id = e[0] + ':' + e[1]; return seen.has(id) ? false : (seen.add(id), true); })
        .sort((a, b) => a[0] - b[0]).slice(-40));
    } else if (k === 'cards') {                                                             // per card, the later review wins
      const c = Object.assign({}, cur);
      Object.keys(v).forEach((id) => { if (!c[id] || v[id].d > c[id].d) c[id] = v[id]; });
      store.set(k, c);
    } else if (k.indexOf('session:') === 0) { if (v.d > cur.d || (v.d === cur.d && v.pct > cur.pct)) store.set(k, v); }
    else if (k.indexOf('weak:') === 0) {                                                 // still weak if weak on either side
      const w = Object.assign({}, v, cur);
      Object.keys(v).forEach((q) => { if (q in cur) w[q] = Math.min(cur[q], v[q]); });
      store.set(k, w);
    }
    else if (Array.isArray(v)) store.set(k, Array.from(new Set([].concat(cur, v))));      // union of ticks
    else if (typeof v === 'number') store.set(k, Math.max(cur, v));
    else if (v.best > (cur.best || 0)) store.set(k, v);                                    // keep the better quiz score
  });
  // A code from an older schema holds old ids: mark the browser as old so the migrations run again after the reload.
  if (schema < CT.schemaVersion()) store.set('schema', replace ? schema : Math.min(store.get('schema', CT.schemaVersion()), schema));
}

export function progressTools(el) {
  el.className = 'widget';
  el.innerHTML = '<div class="w-head"><span class="tag">Backup</span>Save or move your progress</div><div class="w-body">' +
    '<p class="ck-note">Your progress is stored only in this browser. To continue on another browser or machine, show a code here and import it there. The code covers checklist ticks, lesson section ticks, best quiz scores, the questions to review, your recent answers, recap cards and study sessions. App courses has its own backup on its page.</p>' +
    '<div class="pickrow"><button class="btn sm" id="pt-export" type="button">Show my progress code</button><button class="btn sm ghost" id="pt-copy" type="button" hidden>Copy</button></div>' +
    '<textarea id="pt-out" class="pt-box" rows="3" readonly hidden aria-label="Your progress code"></textarea>' +
    '<p style="margin:16px 0 6px"><label for="pt-in"><b>Import a code</b></label></p>' +
    '<textarea id="pt-in" class="pt-box" rows="3" placeholder="Paste a code that starts with CPP1." spellcheck="false"></textarea>' +
    '<div class="pickrow"><button class="btn sm" id="pt-import" type="button">Import</button><label><input type="checkbox" id="pt-replace"> Replace the progress in this browser instead of merging</label></div>' +
    '<div class="result" id="pt-msg" role="status" aria-live="polite" hidden></div></div>';
  const q = (id) => $('#' + id, el);
  const say = (text, cls) => { const m = q('pt-msg'); m.hidden = false; m.className = 'result ' + (cls || ''); m.textContent = text; };
  q('pt-export').addEventListener('click', () => {
    if (!Object.keys(collectProgress()).length) { say('Nothing to export yet. Tick a checklist item or finish a quiz first.'); return; }
    const out = q('pt-out');
    out.value = makeCode();
    out.hidden = false;
    q('pt-copy').hidden = false;
    out.focus();
    out.select();
    say('Copy this code and paste it into the Import box on the other machine.', 'good');
  });
  q('pt-copy').addEventListener('click', () => {
    const out = q('pt-out');
    out.select();
    try { navigator.clipboard.writeText(out.value).then(() => say('Copied.', 'good'), () => say('Press Ctrl+C to copy the selected code.')); } catch (e) { say('Press Ctrl+C to copy the selected code.'); }
  });
  q('pt-import').addEventListener('click', () => {
    let parsed;
    try { parsed = parseCode(q('pt-in').value); } catch (e) { say(e.message, 'bad'); return; }
    const replace = q('pt-replace').checked;
    if (replace && !confirm('Replace the checklist ticks, lesson ticks and quiz scores in this browser with the imported ones?')) return;
    applyProgress(parsed.data, replace, parsed.schema);
    say('Imported ' + parsed.count + ' item' + (parsed.count === 1 ? '' : 's') + (replace ? ' (replaced)' : ' (merged)') + '. Reloading the page...', 'good');
    setTimeout(() => location.reload(), 900);
  });
}
