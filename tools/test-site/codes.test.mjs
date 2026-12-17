// Progress codes (CPP1.<base64url>.<fnv-1a>): the round trip, what an import accepts, and how it merges.
import { resetStorage } from './env.mjs';
import { test, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { makeCode, parseCode, applyProgress, collectProgress } from '../../interactive/js/progress/codes.js';
import { store } from '../../interactive/js/core/store.js';

beforeEach(resetStorage);
const sample = () => {
  store.set('done:basics', ['s1', 's2']);
  store.set('total:basics', 9);
  store.set('quiz:basics', { best: 80, last: 60, total: 13 });
  store.set('weak:basics', { 'What prints?': 0, 'Why?': 1 });
  store.set('log:basics', [[29000000, 'abc1', 1], [29000001, 'def2', 0]]);
  store.set('cards', { 'basics-1': { b: 2, d: 20800 } });
  store.set('session:basics', { d: 20800, pct: 75, cards: 6 });
  store.set('checklist', ['p1-a']);
  store.set('theme', 'dark');                     // not progress: never in a code
};

test('a code round-trips every kind of progress, and nothing else', () => {
  sample();
  const before = collectProgress();
  assert.ok(!('theme' in before));
  const code = makeCode();
  assert.match(code, /^CPP1\.[A-Za-z0-9_-]+\.[0-9a-f]{8}$/);
  resetStorage();
  const { data, count, schema } = parseCode(code);
  assert.deepEqual(data, before);
  assert.equal(count, 2 + 1 + 2 + 2 + 1 + 1 + 1);
  assert.equal(schema, window.CT.schemaVersion());
  applyProgress(data, true, schema);
  assert.deepEqual(collectProgress(), before);
});

test('a damaged or foreign code is refused with a clear message', () => {
  sample();
  const code = makeCode();
  const bad = code.slice(0, 10) + (code[10] === 'A' ? 'B' : 'A') + code.slice(11);
  assert.throws(() => parseCode(bad), /damaged/);
  assert.throws(() => parseCode('hello'), /CPP1/);
  assert.doesNotThrow(() => parseCode(code.replace(/(.{20})/g, '$1\n')), 'line breaks from copying are fine');
});

test('malformed entries are dropped, not imported', () => {
  const enc = (d) => { const p = Buffer.from(JSON.stringify({ v: 1, s: 1, d })).toString('base64url'); let h = 0x811c9dc5;
    for (const c of p) { h ^= c.charCodeAt(0); h = Math.imul(h, 0x01000193) >>> 0; } return 'CPP1.' + p + '.' + h.toString(16).padStart(8, '0'); };
  const { data } = parseCode(enc({
    'done:basics': ['s1'],
    'done:x': ['<script>'],                      // not an id
    'log:basics': [[1, 'UPPER', 1]],             // hash must be base 36 lower case
    'weak:basics': { q: 2 },                      // 0 or 1 only
    'cards': { a: { b: 9, d: 1 } },               // box 0..5
    'session:basics': { d: 1, pct: 120, cards: 0 },
    'quiz:basics': { best: 50, last: 50, total: 10, extra: 'dropped' },
    'other': 1,
  }));
  assert.deepEqual(data, { 'done:basics': ['s1'], 'quiz:basics': { best: 50, last: 50, total: 10 } });
  assert.throws(() => parseCode(enc({ other: 1 })), /no progress/);
});

test('merging keeps the best of both browsers', () => {
  store.set('done:basics', ['s1']);
  store.set('total:basics', 9);
  store.set('quiz:basics', { best: 90, last: 90, total: 13 });
  store.set('weak:basics', { a: 1, b: 0 });
  store.set('log:basics', [[10, 'x', 1], [20, 'y', 0]]);
  store.set('cards', { c1: { b: 1, d: 100 }, c2: { b: 3, d: 300 } });
  store.set('session:basics', { d: 100, pct: 60, cards: 4 });
  applyProgress({
    'done:basics': ['s2', 's1'],
    'total:basics': 10,
    'quiz:basics': { best: 70, last: 70, total: 13 },
    'weak:basics': { a: 0, c: 0 },
    'log:basics': [[20, 'y', 0], [15, 'z', 1], ...Array.from({ length: 40 }, (_, i) => [100 + i, 'n', 1])],
    'cards': { c1: { b: 2, d: 200 }, c2: { b: 0, d: 50 } },
    'session:basics': { d: 101, pct: 50, cards: 2 },
  }, false, window.CT.schemaVersion());
  assert.deepEqual(store.get('done:basics'), ['s1', 's2'], 'union of ticks');
  assert.equal(store.get('total:basics'), 10);
  assert.deepEqual(store.get('quiz:basics'), { best: 90, last: 90, total: 13 }, 'the better score stays');
  assert.deepEqual(store.get('weak:basics'), { a: 0, b: 0, c: 0 }, 'weak on either side stays weak');
  const log = store.get('log:basics');
  assert.equal(log.length, 40, 'the last 40');
  assert.ok(log.every((e, i) => i === 0 || e[0] >= log[i - 1][0]), 'by time');
  assert.deepEqual(store.get('cards'), { c1: { b: 2, d: 200 }, c2: { b: 3, d: 300 } }, 'per card, the later review');
  assert.deepEqual(store.get('session:basics'), { d: 101, pct: 50, cards: 2 }, 'the later session');
});

test('replace clears this browser first; an older code re-runs the migrations', () => {
  store.set('done:pointers', ['s1']);
  store.set('schema', window.CT.schemaVersion());
  applyProgress({ 'done:basics': ['s1'] }, true, 1);
  assert.equal(store.get('done:pointers', null), null);
  assert.deepEqual(store.get('done:basics'), ['s1']);
  assert.equal(store.get('schema'), 1);
});
