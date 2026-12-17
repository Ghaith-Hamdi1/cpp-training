import { today, dayOf } from '../progress/days.js';
import { knownItem } from './data.js';

/* App courses progress, saved in this browser under cpptrain:app:* (the same keys as before the rebuild):
     done      lessons completed            xp, goal, days   XP, daily goal, answers per day (streak)
     srs       missed exercise -> { box, due }: spaced review after 1, 3, 7, 14 and 30 days
     qlog      every quiz answer, in the app's backup format     qsess  quiz sessions
     qtopics   topics ticked for a quiz     seen, miss:*, best:*   endless practice
     play      the playground's code        appBackup  the last phone backup loaded */
const K = 'cpptrain:app:';
/** @param {string} k @param {any} d */
export const get = (k, d) => { try { const v = JSON.parse(localStorage.getItem(K + k) || 'null'); return v == null ? d : v; } catch (e) { return d; } };
/** @param {string} k @param {any} v */
export const put = (k, v) => { try { localStorage.setItem(K + k, JSON.stringify(v)); } catch (e) { /* private mode */ } };

/** @returns {Set<string>} */
export const done = () => new Set(get('done', []));
export const markDone = (/** @type {string} */ id) => { const d = done(); d.add(id); put('done', Array.from(d)); };

/* ---------------- XP, daily goal, streak, spaced review ---------------- */
const INTERVALS = [1, 3, 7, 14, 30];
export const P = {
  xp: () => /** @type {number} */ (get('xp', 0)),
  addXp: (/** @type {number} */ n) => put('xp', get('xp', 0) + Math.max(0, Math.round(n))),
  goal: () => /** @type {number} */ (get('goal', 1)),
  /** @returns {Record<string, number>} */
  days: () => get('days', {}),
  countToday: () => { const d = P.days(); d[today()] = (d[today()] || 0) + 1; put('days', d); },
  doneToday: () => P.days()[today()] || 0,
  streak: () => {
    const d = P.days(), g = P.goal();
    let t = today();
    if ((d[t] || 0) < g) t--;
    let n = 0;
    while ((d[t] || 0) >= g) { n++; t--; }
    return n;
  },
  /** @returns {Record<string, { box: number, due: number }>} */
  srs: () => get('srs', {}),
  /** A first answer to an exercise: a miss puts it in the review list (due now); a right answer in review moves it up a box. */
  record: (/** @type {string} */ id, /** @type {boolean} */ ok, /** @type {boolean} */ inReview) => {
    const s = P.srs();
    if (!ok) s[id] = { box: 0, due: inReview ? today() + 1 : today() };
    else if (s[id]) {
      const box = s[id].box + 1;
      if (box >= INTERVALS.length) delete s[id]; else s[id] = { box, due: today() + INTERVALS[box] };
    }
    put('srs', s);
    if (ok) P.addXp(10);
  },
  /** The exercises due for review today. */
  due: () => Object.entries(P.srs()).filter(([id, v]) => v.due <= today() && knownItem(id)).map(([id]) => id),
};

/* ---------------- the quiz answer log ---------------- */
/*
 * Every answer is recorded in the app's format, so the log merges with a phone backup both ways:
 * answer { t, s (session id), id, sec (topic), les (lesson), ok, a (the answer given), ms, code?, right?, opts? }
 * (code, right and opts only for generated questions, which exist nowhere else) and session { id, t, n, right, secs }.
 */
/** @type {any[] | null} */ let qlog = null;
/** @type {any[] | null} */ let qsess = null;
export const Q = {
  /** @returns {any[]} */ answers: () => qlog || (qlog = get('qlog', [])),
  /** @returns {any[]} */ sessions: () => qsess || (qsess = get('qsess', [])),
  add: (/** @type {any} */ a) => { Q.answers().push(a); put('qlog', qlog); },
  saveSession: (/** @type {any} */ x) => { const l = Q.sessions(); const k = l.findIndex((y) => y.id === x.id); if (k >= 0) l[k] = x; else l.push(x); put('qsess', l); },
  set: (/** @type {any[]} */ answers, /** @type {any[]} */ sessions) => { qlog = answers; qsess = sessions; put('qlog', qlog); put('qsess', qsess); },
};

/** Adds a phone backup's answer log to this browser's (each answer once). Returns how many were new. @param {Record<string, string>} files */
export function mergeLog(files) {
  const lines = (/** @type {string} */ t) => (t || '').split('\n').map((l) => { try { return l.trim() ? JSON.parse(l) : null; } catch (e) { return null; } }).filter((x) => x && x.id != null);
  const key = (/** @type {any} */ a) => a.t + '|' + a.id;
  const have = new Set(Q.answers().map(key));
  const add = lines(files['answers.jsonl']).filter((a) => !have.has(key(a)));
  const ids = new Set(Q.sessions().map((x) => x.id));
  const sess = lines(files['sessions.jsonl']).filter((x) => !ids.has(x.id));
  Q.set(Q.answers().concat(add).sort((a, b) => a.t - b.t), Q.sessions().concat(sess).sort((a, b) => a.t - b.t));
  return add.length;
}
export const logFiles = () => ({ 'answers.jsonl': Q.answers().map((a) => JSON.stringify(a) + '\n').join(''), 'sessions.jsonl': Q.sessions().map((x) => JSON.stringify(x) + '\n').join('') });

/** "today 14:05", "yesterday 09:12" or a date. @param {number} t */
export const when = (t) => {
  const d = today() - dayOf(t), hm = new Date(t).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
  return d === 0 ? 'today ' + hm : d === 1 ? 'yesterday ' + hm : new Date(t).toLocaleDateString([], { day: 'numeric', month: 'short', year: d > 300 ? 'numeric' : undefined });
};
