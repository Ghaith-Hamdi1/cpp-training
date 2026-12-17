import { store } from '../core/store.js';
import { TOPICS } from '../core/registry.js';
import { today } from './days.js';
import { mastery, reviseNext } from './mastery.js';

/* All study progress, behind one API. The storage keys are the ones the site has always used, so nothing moves on disk
   and old progress codes still import:
     done:<lesson>   sections ticked "I understand"          total:<lesson>  how many sections the lesson has
     quiz:<lesson>   { best, last, total } of the full quiz  session:<lesson> { d, pct, cards } of the last study session
     weak:<lesson>   question -> right answers since the miss (0 or 1; two clear it)
     log:<lesson>    the last 40 answers, [minute, question hash, 1|0]: what the mastery formula reads
     cards           recap card -> { b: Leitner box, d: day it is due }       study:day  today's counters
     lastinfo        where reading stopped                                      checklist-off  boxes unticked on purpose
     app:qlog        the App courses answer log, in the app's own backup format (read only here) */

/* ---------------- sections, quizzes and sessions ---------------- */
/** @param {string} id */
export const sectionsDone = (id) => /** @type {string[]} */ (store.get('done:' + id, []));
/** @param {string} id @param {string[]} list */
export const setSectionsDone = (id, list) => store.set('done:' + id, list);
/** @param {string} id */
export const sectionTotal = (id) => /** @type {number} */ (store.get('total:' + id, 0));
/** @param {string} id @param {number} n */
export const setSectionTotal = (id, n) => store.set('total:' + id, n);

/** @param {string} id @returns {{ best: number, last: number, total: number } | null} */
export const quizScore = (id) => store.get('quiz:' + id, null);
/** A finished lesson quiz. Only a run through every question changes the best score. */
export function saveQuizScore(/** @type {string} */ id, /** @type {number} */ pct, /** @type {boolean} */ full, /** @type {number} */ n) {
  const prev = quizScore(id);
  store.set('quiz:' + id, full ? { best: Math.max(pct, prev ? prev.best : 0), last: pct, total: n } : prev || { best: 0, last: pct, total: n });
  untickOff(id + '-quiz');
}
/** @param {string} id @returns {{ d: number, pct: number, cards: number } | null} */
export const sessionResult = (id) => store.get('session:' + id, null);
export const saveSession = (/** @type {string} */ id, /** @type {number} */ pct, /** @type {number} */ cards) => store.set('session:' + id, { d: today(), pct, cards });

/** A quiz or session of 70% or more. @param {string} id */
export const passed = (id) => { const s = sessionResult(id), q = quizScore(id); return !!((s && s.pct >= 70) || (q && q.best >= 70)); };
/** @param {string} id */
export const started = (id) => !!(sessionResult(id) || quizScore(id) || sectionsDone(id).length || answersOf(id).length);
/** The first lesson not passed yet: the main path first, then the optional lessons. */
export function nextLesson() {
  const main = TOPICS.filter((t) => !t.optional), opt = TOPICS.filter((t) => t.optional);
  return main.concat(opt).find((t) => !passed(t.id)) || null;
}

/** @returns {{ id: string, sec: string, n: number, of: number, title: string } | null} */
export const lastPlace = () => store.get('lastinfo', null);
export function setLastPlace(/** @type {string} */ id, /** @type {string} */ sec, /** @type {number} */ n, /** @type {number} */ of, /** @type {string} */ title) {
  store.set('last:' + id, sec);
  store.set('lastinfo', { id, sec, n, of, title });
}
/** @param {string} id */
export const lastSection = (id) => /** @type {string} */ (store.get('last:' + id, ''));

/* The study checklist remembers boxes the user unticked on purpose; finishing the section or the quiz again overrides that. */
export function untickOff(/** @type {string} */ k) {
  const o = store.get('checklist-off', []), i = o.indexOf(k);
  if (i >= 0) { o.splice(i, 1); store.set('checklist-off', o); }
}

/* ---------------- answers: weak questions and the answer log ---------------- */
/** The key a question is known by in the weak list: its text and code. @param {{ q: string, code?: string }} q */
export const questionKey = (q) => q.q + (q.code ? '\n' + q.code.trim() : '');
const hash = (/** @type {string} */ s) => {
  let h = 0x811c9dc5;
  for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 0x01000193) >>> 0; }
  return h.toString(36);
};
const LOG_MAX = 40;

/** @param {string} id @returns {Record<string, number>} */
export const weakOf = (id) => store.get('weak:' + id, {});
/** @param {string} id */
export const weakCount = (id) => Object.keys(weakOf(id)).length;
export const weakTotal = () => TOPICS.reduce((n, t) => n + weakCount(t.id), 0);

/**
 * The first answer to a question in a quiz, the level check or the review: a miss puts it in the weak list, two right
 * answers in later runs take it out, and every answer goes into the lesson's log.
 * @param {string} lesson @param {{ q: string, code?: string }} q @param {boolean} ok
 */
export function recordAnswer(lesson, q, ok) {
  const w = weakOf(lesson), k = questionKey(q);
  if (!ok) w[k] = 0;
  else if (k in w) { w[k]++; if (w[k] >= 2) delete w[k]; }
  store.set('weak:' + lesson, w);
  const log = store.get('log:' + lesson, []);
  log.push([Math.floor(Date.now() / 6e4), hash(k), ok ? 1 : 0]);
  store.set('log:' + lesson, log.slice(-LOG_MAX));
}
/** A lesson's logged answers, oldest first. @param {string} id @returns {import('./mastery.js').Answer[]} */
export const answersOf = (id) => store.get('log:' + id, []).map((/** @type {[number, string, number]} */ e) => ({ t: e[0] * 6e4, id: e[1], ok: e[2] === 1 }));
/** The App courses answer log (cpptrain:app:qlog), the same records as the app's backup. */
export function appAnswers() {
  try { const v = JSON.parse(localStorage.getItem('cpptrain:app:qlog') || '[]'); return Array.isArray(v) ? v : []; } catch (e) { return []; }
}

/* ---------------- recap cards and today's counters ---------------- */
export const INTERVALS = [0, 1, 3, 7, 14, 30];
/** @returns {Record<string, { b: number, d: number }>} */
export const cardStates = () => store.get('cards', {});
export const saveCardStates = (/** @type {Record<string, { b: number, d: number }>} */ st) => store.set('cards', st);
export const allCards = () => /** @type {Array<{ id: string, topic: string }>} */ (window.CT.mockBank || []);
export const dueCount = () => { const st = cardStates(), d = today(); return Object.keys(st).filter((k) => st[k].d <= d).length; };
export const dueCards = () => { const st = cardStates(), d = today(); return allCards().filter((c) => st[c.id] && st[c.id].d <= d); };

/** @returns {{ d: number, cards: number, quizzes: number, sessions: number }} */
export function studyDay() { const s = store.get('study:day', null); return s && s.d === today() ? s : { d: today(), cards: 0, quizzes: 0, sessions: 0 }; }
export function bump(/** @type {'cards'|'quizzes'|'sessions'} */ field, /** @type {number} */ n) { const s = studyDay(); s[field] += n; store.set('study:day', s); }

/* ---------------- understanding ---------------- */
/**
 * Mastery of every lesson, of App courses as a whole, and overall (both logs together), with the lessons to revise next.
 * A lesson quizzed before the answer log existed has no answers yet: its best score stands in until it is quizzed again.
 */
export function understanding() {
  const now = today();
  const lessons = TOPICS.map((t) => /** @type {[typeof t, import('./mastery.js').Mastery]} */ ([t, mastery(answersOf(t.id), (quizScore(t.id) || { total: 0 }).total, now)]));
  const app = appAnswers().map((a) => ({ t: +a.t, id: String(a.id), ok: !!a.ok }));
  const all = lessons.reduce((l, [t]) => l.concat(answersOf(t.id)), /** @type {import('./mastery.js').Answer[]} */ ([])).concat(app);
  return {
    lessons,
    app: mastery(app, 0, now),
    overall: mastery(all, 0, now),
    revise: reviseNext(lessons, 3),
    /** lessons with a best score but no logged answers */
    unlogged: lessons.filter(([t, m]) => !m.n && quizScore(t.id)).map(([t]) => t),
  };
}
