import { dayOf, today } from './days.js';

/* How well a lesson or topic is known, from its answers: the formula of the app's domain/Progress.kt (Mastery). Recent
   answers count most (each older one weighs 0.9 of the one after it, over the last 40), and the score is pulled towards
   50% until there are 8 answers. tools/test-site checks it against the app's own test cases. */

export const LEVELS = { NEW: 'Not quizzed', FEW: 'Just started', WEAK: 'Weak', SHAKY: 'Shaky', GOOD: 'Good', STRONG: 'Strong' };

/**
 * @typedef {{ t: number, ok: boolean, id: string }} Answer
 * @typedef {{ n: number, right: number, score: number, last: number|null, seen: number, total: number,
 *   daysSince: number|null, level: keyof LEVELS, acc: number, rusty: boolean, need: number, fill: number }} Mastery
 */

/** @param {Answer[]} list @param {number} [total] the number of items there are @param {number} [now] today's day number @returns {Mastery} */
export function mastery(list, total = 0, now = today()) {
  /** @type {Mastery} */
  const m = { n: list.length, right: 0, score: 0, last: null, seen: 0, total, daysSince: null, level: 'NEW', acc: 0, rusty: false, need: 0.75, fill: 0 };
  if (!list.length) return m;
  const recent = list.slice().sort((a, b) => a.t - b.t).slice(-40).reverse();
  let w = 0, s = 0;
  recent.forEach((a, k) => { const wk = Math.pow(0.9, k); w += wk; if (a.ok) s += wk; });
  const conf = Math.min(1, list.length / 8);
  m.score = (s / w) * conf + 0.5 * (1 - conf);
  m.right = list.filter((a) => a.ok).length;
  m.last = list.reduce((x, a) => Math.max(x, a.t), 0);
  m.seen = new Set(list.filter((a) => !a.id.startsWith('fam:')).map((a) => a.id)).size;
  m.daysSince = now - dayOf(m.last);
  m.level = m.n < 3 ? 'FEW' : m.score >= 0.85 && m.n >= 8 ? 'STRONG' : m.score >= 0.68 ? 'GOOD' : m.score >= 0.48 ? 'SHAKY' : 'WEAK';
  m.acc = Math.round((100 * m.right) / m.n);
  m.rusty = m.daysSince >= 14;
  m.need = Math.min(1, Math.max(0.05, 1 - m.score + (m.rusty ? 0.25 : 0)));
  m.fill = m.level === 'FEW' ? m.acc / 100 : m.score;
  return m;
}

/**
 * The ones to revise next: weak, shaky or rusty with enough answers to judge, weakest first.
 * @template T @param {Array<[T, Mastery]>} rows @param {number} [limit] @returns {Array<[T, Mastery]>}
 */
export const reviseNext = (rows, limit = 3) => rows
  .filter(([, m]) => m.n >= 3 && (m.level === 'WEAK' || m.level === 'SHAKY' || m.rusty))
  .sort((a, b) => b[1].need - a[1].need)
  .slice(0, limit);
