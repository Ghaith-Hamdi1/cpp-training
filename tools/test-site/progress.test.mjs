// The progress model: day numbers, the mastery formula (checked against the app's DomainTest cases), and the rules of
// js/progress/model.js for weak questions, the answer log, quiz scores and recap cards.
import { at, DAY, resetStorage } from './env.mjs';
import { test, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { dayOf } from '../../interactive/js/progress/days.js';
import { mastery, reviseNext } from '../../interactive/js/progress/mastery.js';
import * as M from '../../interactive/js/progress/model.js';
import { TOPICS } from '../../interactive/js/core/registry.js';

const NOW = 20000;                                  // the app tests' NOW: day 20000, noon UTC
const ans = (id, ok, t = at(NOW)) => ({ id, ok, t });
beforeEach(resetStorage);

test('dayOf counts local days (UTC here) from midnight', () => {
  assert.equal(dayOf(at(NOW)), NOW);
  assert.equal(dayOf(NOW * DAY), NOW);
  assert.equal(dayOf(NOW * DAY - 1), NOW - 1);
});

/* ---- the app's MasteryTest, case by case ---- */
test('app: empty is NEW, and needs 0.75', () => {
  const m = mastery([], 5, NOW);
  assert.equal(m.level, 'NEW');
  assert.equal(m.need, 0.75);
});
test('app: fewer than three answers is just started', () => {
  assert.equal(mastery([ans('a', true), ans('b', true)], 5, NOW).level, 'FEW');
});
test('app: the score is pulled to half until eight answers', () => {
  const m = mastery(Array.from({ length: 4 }, (_, i) => ans('a' + i, true, at(NOW) - i)), 10, NOW);
  assert.ok(Math.abs(m.score - 0.75) < 1e-4);
  assert.equal(m.level, 'GOOD');
});
test('app: strong needs eight answers', () => {
  const m = mastery(Array.from({ length: 10 }, (_, i) => ans('a' + i, true, at(NOW) - i)), 10, NOW);
  assert.equal(m.level, 'STRONG');
  assert.equal(m.acc, 100);
});
test('app: recent answers weigh more', () => {
  const oldWrongNewRight = Array.from({ length: 8 }, (_, i) => ans('a' + i, i < 4, at(NOW) - i * 1000));
  const oldRightNewWrong = Array.from({ length: 8 }, (_, i) => ans('a' + i, i >= 4, at(NOW) - i * 1000));
  assert.ok(mastery(oldWrongNewRight, 8, NOW).score > mastery(oldRightNewWrong, 8, NOW).score);
});
test('app: two weeks makes it rusty', () => {
  assert.equal(mastery(Array.from({ length: 5 }, (_, i) => ans('a' + i, true, at(NOW - 15))), 5, NOW).rusty, true);
  assert.equal(mastery(Array.from({ length: 5 }, (_, i) => ans('a' + i, true, at(NOW - 3))), 5, NOW).rusty, false);
});

/* ---- the rest of the formula ---- */
test('mastery: levels at their thresholds, only the last 40 answers count', () => {
  const run = (right, wrong) => [...Array.from({ length: wrong }, (_, i) => ans('w' + i, false, at(NOW) - 1000 - i)),
    ...Array.from({ length: right }, (_, i) => ans('r' + i, true, at(NOW) - i))];
  assert.equal(mastery(run(0, 10), 0, NOW).level, 'WEAK');
  assert.equal(mastery(run(10, 0), 0, NOW).level, 'STRONG');
  // 40 recent right answers hide any number of older misses
  assert.equal(mastery(run(40, 30), 0, NOW).score, 1);
  const m = mastery(run(3, 3), 6, NOW);
  assert.equal(m.right, 3);
  assert.equal(m.acc, 50);
  assert.equal(m.seen, 6);
  assert.equal(m.daysSince, 0);
});
test('mastery: need is 1 - score, plus a quarter when rusty, kept within 0.05..1', () => {
  const fresh = mastery(Array.from({ length: 10 }, (_, i) => ans('a' + i, true, at(NOW) - i)), 10, NOW);
  assert.equal(fresh.need, 0.05);
  const rusty = mastery(Array.from({ length: 10 }, (_, i) => ans('a' + i, i % 2 === 0, at(NOW - 20) - i)), 10, NOW);
  assert.ok(Math.abs(rusty.need - Math.min(1, 1 - rusty.score + 0.25)) < 1e-9);
});
test('mastery: endless-family answers are not counted as items seen', () => {
  assert.equal(mastery([ans('fam:x', true), ans('fam:y', true), ans('q1', true)], 3, NOW).seen, 1);
});
test('reviseNext: weak, shaky or rusty with 3+ answers, weakest first', () => {
  const rows = [
    ['weak', mastery(Array.from({ length: 8 }, (_, i) => ans('a' + i, false, at(NOW) - i)), 8, NOW)],
    ['strong', mastery(Array.from({ length: 8 }, (_, i) => ans('a' + i, true, at(NOW) - i)), 8, NOW)],
    ['few', mastery([ans('a', false)], 8, NOW)],
    ['rusty', mastery(Array.from({ length: 8 }, (_, i) => ans('a' + i, true, at(NOW - 30) - i)), 8, NOW)],
  ];
  assert.deepEqual(reviseNext(rows).map(([k]) => k), ['weak', 'rusty']);
});

/* ---- model.js ---- */
const Q1 = { q: 'What prints?', code: 'int x;\n' }, Q2 = { q: 'Other?' };
test('a miss makes a question weak; two later right answers clear it', () => {
  M.recordAnswer('basics', Q1, false);
  assert.deepEqual(M.weakOf('basics'), { [M.questionKey(Q1)]: 0 });
  M.recordAnswer('basics', Q1, true);
  assert.equal(M.weakCount('basics'), 1);
  M.recordAnswer('basics', Q1, true);
  assert.equal(M.weakCount('basics'), 0);
  M.recordAnswer('basics', Q2, true);                       // a right answer to a question never missed adds nothing
  assert.equal(M.weakTotal(), 0);
});
test('every answer is logged, the last 40 per lesson, and read back as answers', () => {
  for (let i = 0; i < 45; i++) M.recordAnswer('basics', i % 2 ? Q1 : Q2, i % 3 !== 0);
  const log = M.answersOf('basics');
  assert.equal(log.length, 40);
  assert.ok(log.every((a) => typeof a.t === 'number' && typeof a.ok === 'boolean' && /^[0-9a-z]{1,8}$/.test(a.id)));
  assert.equal(new Set(log.map((a) => a.id)).size, 2, 'a question is named by a hash of its text and code');
  assert.ok(M.started('basics'));
  assert.ok(!M.started('pointers'));
});
test('quiz score: only a full run moves the best; 70% passes; nextLesson skips passed lessons', () => {
  const first = TOPICS.filter((t) => !t.optional)[0].id;
  assert.equal(M.nextLesson().id, first);
  M.saveQuizScore(first, 50, false, 10);
  assert.deepEqual(M.quizScore(first), { best: 0, last: 50, total: 10 });
  M.saveQuizScore(first, 80, true, 10);
  M.saveQuizScore(first, 60, true, 10);
  assert.deepEqual(M.quizScore(first), { best: 80, last: 60, total: 10 });
  assert.ok(M.passed(first));
  assert.notEqual(M.nextLesson().id, first);
});
test('cards due today or before are counted', () => {
  const d = dayOf(Date.now());
  M.saveCardStates({ a: { b: 1, d: d - 1 }, b: { b: 2, d }, c: { b: 3, d: d + 2 } });
  assert.equal(M.dueCount(), 2);
  window.CT.mockBank = [{ id: 'a', topic: 'basics' }, { id: 'c', topic: 'basics' }];
  assert.deepEqual(M.dueCards().map((c) => c.id), ['a'], 'only cards that still exist');
  delete window.CT.mockBank;
});
test('understanding: every lesson, App courses and both together', () => {
  M.recordAnswer('basics', Q1, false);
  M.recordAnswer('basics', Q2, true);
  localStorage.setItem('cpptrain:app:qlog', JSON.stringify([{ t: Date.now(), id: 'f-arith:1', sec: 'f-expr', ok: true }]));
  const u = M.understanding();
  assert.equal(u.lessons.length, TOPICS.length);
  assert.equal(u.lessons.find(([t]) => t.id === 'basics')[1].n, 2);
  assert.equal(u.app.n, 1);
  assert.equal(u.overall.n, 3);
  M.saveQuizScore('pointers', 90, true, 10);
  assert.deepEqual(u.unlogged, []);
  assert.deepEqual(M.understanding().unlogged.map((t) => t.id), ['pointers'], 'a best score with no logged answers');
});
test('the registry: unique lesson ids and files, every migration step numbered', () => {
  assert.equal(new Set(TOPICS.map((t) => t.id)).size, TOPICS.length);
  assert.equal(new Set(TOPICS.map((t) => t.file)).size, TOPICS.length);
  assert.deepEqual(TOPICS.map((t) => t.n), TOPICS.map((_, i) => i + 1));
  assert.equal(window.CT.migrate({ get: (k, d) => d, set() {} }), window.CT.schemaVersion());
});
