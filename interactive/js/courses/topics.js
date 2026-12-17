import { mastery as masteryOf, LEVELS } from '../progress/mastery.js';
import { A, chById, knownItem } from './data.js';
import { Q } from './store.js';

/* Quiz topics and how well each is known. A topic is one course section (a chapter): its exercises, and in a quiz
   also its generated-question families. The mastery formula is the app's, shared with the rest of the site
   (js/progress/mastery.js). */

export { LEVELS };
/** @typedef {{ id: string, course: string, courseTitle: string, name: string, nodes: any[], items: string[] }} Topic */

/** The topics, from the lesson outline (no course needs to be loaded). @returns {Topic[]} */
export const topics = () => A.courses.flatMap((c) => c.chapters.map((/** @type {string} */ id) => chById.get(id)).filter(Boolean).map((/** @type {any} */ ch) => ({
  id: ch.id, course: c.id, courseTitle: c.title, name: ch.title.replace(/^\d+\.\s*/, ''), nodes: ch.nodes,
  items: ch.nodes.flatMap((/** @type {any} */ n) => n.items).filter(knownItem),
})));
/** @param {string} id */
export const topicById = (id) => topics().find((t) => t.id === id);

/** The app's mastery, plus [shown]: what the answers prove, with no benefit of the doubt. @param {any[]} list @param {number} [total] */
export function mastery(list, total) {
  const m = masteryOf(list, total || 0);
  const conf = Math.min(1, list.length / 8);
  return Object.assign(m, { shown: m.n ? m.score - 0.5 * (1 - conf) : 0 });
}
/** @param {Topic} t @param {any[]} [log] */
export const topicMastery = (t, log) => mastery((log || Q.answers()).filter((a) => a.sec === t.id), t.items.length);
/** Weak or rusty topics with enough answers to judge, weakest first. @param {any[]} log @param {number} [n] @returns {Array<[Topic, ReturnType<typeof mastery>]>} */
export const reviseNext = (log, n) => topics().map((t) => /** @type {[Topic, ReturnType<typeof mastery>]} */ ([t, topicMastery(t, log)]))
  .filter(([, m]) => m.n >= 3 && (m.level === 'WEAK' || m.level === 'SHAKY' || m.rusty)).sort((a, b) => b[1].need - a[1].need).slice(0, n || 3);
/** Exercises whose last answer was wrong. @param {any[]} log */
export function missedItems(log) {
  /** @type {Map<string, any>} */
  const last = new Map();
  log.forEach((a) => { if (!a.id.startsWith('fam:') && (!last.has(a.id) || a.t >= last.get(a.id).t)) last.set(a.id, a); });
  return [...last.values()].filter((a) => !a.ok && knownItem(a.id)).map((a) => a.id);
}
/**
 * Overall understanding, over all topics: each topic's recent accuracy, scaled down until it has 8 answers, so a topic
 * not quizzed yet counts as zero and a few lucky answers count little. @param {any[]} log
 */
export const understanding = (log) => { const ts = topics(); return ts.length ? ts.reduce((s, t) => s + topicMastery(t, log).shown, 0) / ts.length : 0; };
export const UNDERSTANDING = 'Each topic counts its recent accuracy, scaled down until it has 8 answers; topics not quizzed yet count as zero.';

export const pct = (/** @type {number} */ x) => Math.round(100 * x) + '%';
/** The level chip and bar of the site (site.css .lvl, .meter). @param {ReturnType<typeof mastery>} m */
export const chip = (m) => '<span class="lvl lvl-' + m.level.toLowerCase() + '">' + LEVELS[m.level] + (m.rusty ? ', rusty' : '') + '</span>';
/** @param {ReturnType<typeof mastery>} m @param {string} [label] */
export const meter = (m, label) => '<span class="meter lvl-' + m.level.toLowerCase() + '" role="img" aria-label="' + (label ? label + ': ' : '') + 'mastery ' + (m.n ? pct(m.score) : 'unknown') + '"><span style="width:' + (m.n ? Math.round(100 * m.score) : 0) + '%"></span></span>';
