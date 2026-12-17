import { esc } from '../core/format.js';
import { LEVELS } from '../progress/mastery.js';
import { understanding, quizScore } from '../progress/model.js';

/** @typedef {import('../progress/mastery.js').Mastery} Mastery */

const pct = (/** @type {Mastery} */ m) => Math.round(m.fill * 100);
const chip = (/** @type {Mastery} */ m) => '<span class="lvl lvl-' + m.level.toLowerCase() + '">' + LEVELS[m.level] + '</span>';
const meter = (/** @type {Mastery} */ m, /** @type {string} */ label) =>
  '<span class="meter lvl-' + m.level.toLowerCase() + '" role="img" aria-label="' + esc(label) + ': ' + pct(m) + '%"><span style="width:' + pct(m) + '%"></span></span>';
const ago = (/** @type {Mastery} */ m) => m.daysSince == null ? '' : m.daysSince === 0 ? 'today' : m.daysSince === 1 ? 'yesterday' : m.daysSince + ' days ago';
const plural = (/** @type {number} */ n, /** @type {string} */ w) => n + ' ' + w + (n === 1 ? '' : 's');

/**
 * The "Understanding" card of Home and Today: one level for everything answered (lesson quizzes, the level check, the
 * review and App courses), the lessons to revise next, and every lesson's level. Same formula as the app.
 * @param {boolean} [full] list every lesson (Home) or only the summary (Today)
 */
export function understandingCard(full) {
  const u = understanding();
  const o = u.overall;
  const quizzed = u.lessons.filter(([, m]) => m.n);
  if (!o.n) {
    return '<section class="understand" aria-labelledby="u-h"><div class="u-top"><h2 id="u-h">Understanding</h2>' + chip(o) + '</div>' +
      '<p class="u-sub">Answer questions in a lesson quiz, the <a href="assess.html">level check</a> or <a href="courses.html">App courses</a>, and this shows how well you know each lesson, the way the app does.' +
      (u.unlogged.length ? ' Your earlier best scores are kept; the levels start with your next answers.' : '') + '</p></section>';
  }
  const row = (/** @type {any} */ t, /** @type {Mastery} */ m) => '<li><a href="session.html?topic=' + t.id + '"><span class="u-n">' + t.n + '</span><span class="u-t">' + esc(t.title) + '</span></a>' +
    chip(m) + meter(m, t.title) + '<span class="u-d">' + (m.n ? plural(m.n, 'answer') + (m.rusty ? ', rusty' : '') : (quizScore(t.id) ? 'best quiz ' + (quizScore(t.id) || { best: 0 }).best + '%' : '')) + '</span></li>';
  return '<section class="understand" aria-labelledby="u-h"><div class="u-top"><h2 id="u-h">Understanding</h2>' + chip(o) + '</div>' +
    meter(o, 'Overall') +
    '<p class="u-sub"><b>' + pct(o) + '%</b> over your recent answers. ' + plural(quizzed.length, 'lesson') + ' quizzed' +
    (u.app.n ? ', ' + plural(u.app.n, 'App courses answer') + ' (' + LEVELS[u.app.level].toLowerCase() + ')' : '') + '; last answer ' + ago(o) + '.</p>' +
    (u.revise.length ? '<h3>Revise next</h3><ul class="u-list">' + u.revise.map(([t, m]) => row(t, m)).join('') + '</ul>' : '') +
    (full ? '<details class="u-all"><summary>Every lesson</summary><ul class="u-list">' + u.lessons.map(([t, m]) => row(t, m)).join('') + '</ul></details>' : '') +
    '</section>';
}
