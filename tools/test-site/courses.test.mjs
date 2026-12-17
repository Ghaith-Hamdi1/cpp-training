// App courses: the split course data (every lesson playable, every exercise found), the app's exercise rules, spaced
// review, the quiz log, quiz topics, and the backup file the app restores (its format: BackupRepository.kt).
import { resetStorage, at } from './env.mjs';
import { test, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync } from 'node:fs';
import { join } from 'node:path';
import { site } from './env.mjs';
import * as D from '../../interactive/js/courses/data.js';
import { P, Q, get, put, done, markDone, mergeLog, logFiles, importBackup, buildBackup } from '../../interactive/js/courses/store.js';
import { topics, topicMastery, missedItems, understanding } from '../../interactive/js/courses/topics.js';
import { dayOf } from '../../interactive/js/progress/days.js';

beforeEach(() => { resetStorage(); Q.set([], []); });   // Q keeps the log in memory too
const today = () => dayOf(Date.now());

test('the index lists every course file, and nothing else is in the folder', () => {
  const files = readdirSync(join(site, 'assets/data/app')).sort();
  assert.deepEqual(files, ['index.js', ...D.A.courses.map((c) => c.id + '.js')].sort());
  assert.ok(D.A.courses.length >= 7);
});

test('the outline alone knows every exercise, before any course loads', () => {
  const items = D.allNodes().flatMap((n) => n.items);
  assert.ok(items.length > 500);
  assert.ok(items.every(D.knownItem));
  assert.equal(D.itemStep(items[0]), null, 'no exercise content until its course loads');
});

test('loading a course brings only that course; loading again is a no-op', async () => {
  const c = D.A.courses[0];
  await D.ensure([c.id]);
  const n = D.courseNodes(c)[0];
  assert.ok(D.stepsOf(n).length > 0);
  const other = D.courseNodes(D.A.courses[1])[0];
  assert.ok(other.items.every((i) => D.itemStep(i) === null || i.startsWith('pz:')));
  const q = D.A.questions.length;
  await D.ensure([c.id]);
  assert.equal(D.A.questions.length, q);
});

test('with every course loaded, every lesson step resolves and ids are unique', async () => {
  await D.ensureAll();
  const kinds = new Set(['explain', 'trace', 'quiz', 'build', 'fix', 'puzzle']);
  for (const n of D.allNodes()) {
    for (const i of n.items) assert.ok(D.itemStep(i), n.id + ': ' + i + ' does not resolve');
    const steps = D.stepsOf(n);
    assert.ok(steps.length >= n.items.length, n.id);
    for (const s of steps) assert.ok(kinds.has(s.kind), n.id + ': ' + s.kind);
    assert.equal(D.lessonOutline(n.id).ex, n.items.length, n.id + ': the outline count');
    assert.ok(D.courseOf(n.id), n.id + ': in a course');
  }
  for (const k of ['questions', 'builds', 'fixes', 'puzzles', 'families']) {
    const ids = D.A[k].map((x) => String(x.id));
    assert.equal(new Set(ids).size, ids.length, k + ' ids are unique (a puzzle in two courses is loaded once)');
  }
  for (const q of D.A.questions) assert.ok(q.answer >= 0 && q.answer < q.options.length, q.id + ': answer in range');
});

test('app: fix-the-code ignores spacing that does not matter', () => {
  assert.equal(D.normCode('  int   x = a + b ;'), 'int x=a+b;');
  assert.equal(D.normCode('unsigned   int'), 'unsigned int');
  assert.equal(D.normCode('a\n\t+ b'), 'a+b');
});

test('spaced review: a miss is due now (or tomorrow in review), right answers climb 1, 3, 7, 14, 30 days', async () => {
  await D.ensureAll();
  const id = D.allNodes()[0].items[0];
  P.record(id, false, false);
  assert.deepEqual(P.srs()[id], { box: 0, due: today() });
  assert.deepEqual(P.due(), [id]);
  P.record(id, false, true);
  assert.deepEqual(P.srs()[id], { box: 0, due: today() + 1 });
  const due = [];
  for (let k = 0; k < 4; k++) { P.record(id, true, true); due.push(P.srs()[id].due - today()); }
  assert.deepEqual(due, [3, 7, 14, 30]);
  P.record(id, true, true);
  assert.equal(P.srs()[id], undefined, 'learned');
  put('srs', { 'gone:1': { box: 0, due: 0 } });
  assert.deepEqual(P.due(), [], 'an exercise that no longer exists is never due');
  assert.equal(P.xp(), 50);
});

test('streak: days that met the goal; today not done yet keeps yesterday\'s streak', () => {
  put('days', { [today() - 1]: 1, [today() - 2]: 2, [today() - 4]: 1 });
  assert.equal(P.streak(), 2);
  P.countToday();
  assert.equal(P.streak(), 3);
  put('goal', 2);
  assert.equal(P.streak(), 0);
});

test('quiz log: a phone log merges once, and the files round-trip', () => {
  const a = (t, id, ok, sec = 'f-expr') => ({ t, s: 1, id, sec, ok, a: '', ms: 900 });
  Q.add(a(at(20000), 'f-arith:1', true));
  const phone = { 'answers.jsonl': [a(at(20000), 'f-arith:1', true), a(at(20001), 'f-arith:2', false)].map((x) => JSON.stringify(x)).join('\n') + '\nnot json\n',
    'sessions.jsonl': JSON.stringify({ id: 7, t: at(20001), n: 2, right: 1, secs: ['f-expr'] }) + '\n' };
  assert.equal(mergeLog(phone), 1);
  assert.equal(mergeLog(phone), 0, 'each answer once');
  assert.equal(Q.answers().length, 2);
  assert.equal(Q.sessions().length, 1);
  assert.deepEqual(get('qlog', []), Q.answers(), 'saved');
  const files = logFiles();
  assert.equal(files['answers.jsonl'].trim().split('\n').length, 2);
  assert.deepEqual(JSON.parse(files['sessions.jsonl']), { id: 7, t: at(20001), n: 2, right: 1, secs: ['f-expr'] });
});

test('quiz topics: one per course section, mastery from that section\'s answers', () => {
  const ts = topics();
  assert.equal(ts.length, D.A.courses.reduce((n, c) => n + c.chapters.length, 0));
  const t = ts[0];
  // the oldest answer missed an exercise; seven generated questions since were right
  const log = Array.from({ length: 8 }, (_, i) => ({ t: Date.now() - i, id: i === 7 ? t.items[0] : 'fam:' + i, sec: t.id, ok: i < 7 }));
  const m = topicMastery(t, log);
  assert.equal(m.n, 8);
  assert.equal(m.level, 'STRONG');
  assert.equal(m.shown, m.score, 'eight answers: full confidence');
  assert.ok(understanding(log) > 0 && understanding(log) < 1);
  assert.deepEqual(missedItems(log), [t.items[0]], 'the last answer to it was wrong');
});

/* ---- the backup file the app restores ---- */
const phoneBackup = () => ({
  app: 'cppquiz', version: 1,
  prefs: { cppquiz: { onboarded: { t: 'b', v: true }, completed: { t: 'set', v: ['f-arith', 'not-a-lesson'] }, missed: { t: 'set', v: ['f-arith:2'] }, xp: { t: 'i', v: 120 } },
    endless: { 'best:all': { t: 'i', v: 9 } } },
  files: { 'answers.jsonl': JSON.stringify({ t: at(20000), s: 1, id: 'f-arith:1', sec: 'f-expr', ok: true, a: '1', ms: 800 }) + '\n', 'sessions.jsonl': '' },
});

test('import: refuses anything but a C++ Quiz backup', () => {
  assert.throws(() => importBackup({ app: 'other' }, D.knownItem), /not a C\+\+ Quiz backup/);
  assert.throws(() => importBackup({ app: 'cppquiz', prefs: {} }, D.knownItem), /not a C\+\+ Quiz backup/);
});

test('import: lessons this page knows, and the quiz log', () => {
  const r = importBackup(phoneBackup(), (id) => D.nodeById.has(id));
  assert.deepEqual(r, { lessons: 2, answers: 1 });
  assert.deepEqual([...done()], ['f-arith']);
  assert.equal(Q.answers().length, 1);
});

test('export with no phone backup: a fresh backup the app accepts', () => {
  markDone('f-arith');
  put('srs', { 'f-arith:3': { box: 0, due: 0 } });
  Q.add({ t: at(20002), s: 2, id: 'f-arith:4', sec: 'f-expr', ok: false, a: '0', ms: 700 });
  const b = buildBackup();
  assert.equal(b.app, 'cppquiz');
  assert.equal(b.version, 1);
  assert.deepEqual(b.prefs.cppquiz.completed, { t: 'set', v: ['f-arith'] });
  assert.deepEqual(b.prefs.cppquiz.missed, { t: 'set', v: ['f-arith:3'] });
  assert.equal(b.prefs.cppquiz.onboarded.v, true, 'the app skips its onboarding');
  assert.equal(JSON.parse(b.files['answers.jsonl']).id, 'f-arith:4');
});

test('export after import: the phone\'s settings and log are kept, this browser\'s added, round trip intact', () => {
  importBackup(phoneBackup(), (id) => D.nodeById.has(id));
  const other = D.allNodes().find((n) => n.id !== 'f-arith').id;
  markDone(other);
  Q.add({ t: at(20003), s: 3, id: 'f-arith:5', sec: 'f-expr', ok: true, a: '2', ms: 600 });
  const b = buildBackup();
  assert.deepEqual(new Set(b.prefs.cppquiz.completed.v), new Set(['f-arith', 'not-a-lesson', other]), 'the phone\'s list is kept whole');
  assert.deepEqual(b.prefs.cppquiz.xp, { t: 'i', v: 120 });
  assert.deepEqual(b.prefs.endless, { 'best:all': { t: 'i', v: 9 } });
  assert.equal(b.files['answers.jsonl'].trim().split('\n').length, 2, 'both answers, once each');
  // and the file restores here as it would on the phone
  const text = JSON.stringify(b);
  resetStorage();
  Q.set([], []);
  const r = importBackup(JSON.parse(text), (id) => D.nodeById.has(id));
  assert.equal(r.answers, 2);
  assert.deepEqual(new Set(done()), new Set(['f-arith', other]));
});
