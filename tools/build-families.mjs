// Builds the truth tables of the endless-practice families (android-quiz/content/families/*.json) into
// android-quiz/app/src/main/assets/families.json.
//
// A family is one program with a few switches and, optionally, random values. Every combination of switch values
// is crossed with up to MAX_SETS value sets (params): each pair is a variant. This tool compiles every variant with
// g++ and records what it really prints, or that it does not compile. Variants whose output differs between -O0
// and -O2, or that crash, are dropped as unreliable.
//
// Value sets: "params": [{ "name": "A", "values": ["7", "9"] }, ...] fill {{A}} anywhere in the program, in switch
// values and in their "say" texts. The same value sets are used for every switch combination, so wrong options can
// come from neighbouring variants with the same values. They are picked with a seeded shuffle, so the output is stable.
// A result key is "i.j.k" (switch choices), with "#n" added for value set n when the family has params.
//
// Cosmetic names ({{Base}}, {{Derived}}, ...) come in sets; outputs are recorded for set 0, and the app swaps
// names in the code and the output together. One other set is compiled per family to check that the swap holds.
//
// Usage: node tools/build-families.mjs [--check] [family-id-filter]   (needs g++ on PATH, or CXX set)
import { readFileSync, readdirSync, writeFileSync, mkdirSync, rmSync, existsSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { tmpdir } from 'node:os';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';

const repo = resolve(fileURLToPath(new URL('..', import.meta.url)));
const dir = join(repo, 'android-quiz', 'content', 'families');
const out = join(repo, 'android-quiz', 'app', 'src', 'main', 'assets', 'families.json');
const check = process.argv.includes('--check');
const only = process.argv.slice(2).find((a) => !a.startsWith('--')) || '';
const CXX = process.env.CXX || 'g++';
const work = join(tmpdir(), 'cppquiz-families');
const MAX_SETS = 96;

const HEADERS = ['iostream', 'string', 'string_view', 'vector', 'memory', 'utility', 'map', 'set', 'functional', 'stdexcept', 'optional',
  'variant', 'algorithm', 'numeric', 'array', 'type_traits', 'atomic', 'thread', 'mutex', 'future', 'regex', 'sstream', 'cctype']
  .map((h) => `#include <${h}>`).join('\n');

function product(lists) {
  let all = [[]];
  for (const n of lists) all = all.flatMap((c) => Array.from({ length: n }, (_, i) => [...c, i]));
  return all;
}

/** A small seeded random generator (mulberry32), so the chosen value sets are the same on every run. */
function rng(seedText) {
  let a = 0;
  for (const ch of seedText) a = (a * 31 + ch.charCodeAt(0)) | 0;
  return () => {
    a = (a + 0x6D2B79F5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

/** Up to MAX_SETS value-index tuples for the family's params ([[]] when it has none). */
function paramSets(fam) {
  const ps = fam.params || [];
  if (!ps.length) return [[]];
  const all = product(ps.map((p) => p.values.length));
  if (all.length <= MAX_SETS) return all;
  const r = rng(fam.id);
  for (let i = all.length - 1; i > 0; i--) { const j = Math.floor(r() * (i + 1)); [all[i], all[j]] = [all[j], all[i]]; }
  return all.slice(0, MAX_SETS).sort((x, y) => x.join(',').localeCompare(y.join(','), 'en', { numeric: true }));
}

const keyOf = (fam, sw, k) => sw.join('.') + ((fam.params || []).length ? '#' + k : '');

function fill(lines, fam, sw, set, names) {
  let text = lines.join('\n');
  fam.switches.forEach((s, k) => { text = text.split(`{{${s.name}}}`).join(s.values[sw[k]].v); });
  (fam.params || []).forEach((p, i) => { text = text.split(`{{${p.name}}}`).join(p.values[set[i]]); });
  for (const [key, list] of Object.entries(fam.names || {})) text = text.split(`{{${key}}}`).join(list[names]);
  return text;
}

function compile(src, exe, opt) {
  const cpp = exe.replace(/\.exe$/, '.cpp');
  writeFileSync(cpp, src);
  const r = spawnSync(CXX, ['-std=c++20', '-w', `-O${opt}`, cpp, '-o', exe], { encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 });
  return r.status === 0 ? null : (r.stderr || 'error');
}

function run(exe, arg) {
  const r = spawnSync(exe, arg === undefined ? [] : [String(arg)], { encoding: 'utf8', timeout: 10000 });
  return r.status === 0 ? r.stdout : null;
}

/** One translation unit holding every variant in its own namespace; main runs the variant named by argv[1]. */
function bundle(fam, list, names) {
  let src = HEADERS + '\n';
  list.forEach((v, i) => {
    src += `namespace v${i} {\n${fill(fam.body || [], fam, v.sw, v.set, names)}\nvoid run() {\n${fill(fam.main, fam, v.sw, v.set, names)}\n}\n}\n`;
  });
  src += 'int main(int argc, char** argv) {\n  int k = std::atoi(argv[1]);\n  switch (k) {\n';
  list.forEach((_, i) => { src += `    case ${i}: v${i}::run(); break;\n`; });
  return src + '  }\n}\n';
}

function single(fam, v, names) {
  return `${HEADERS}\n${fill(fam.body || [], fam, v.sw, v.set, names)}\nint main() {\n${fill(fam.main, fam, v.sw, v.set, names)}\n}\n`;
}

const families = [];
const problems = [];
if (!check) {
  rmSync(work, { recursive: true, force: true });
  mkdirSync(work, { recursive: true });
}
const previous = existsSync(out) ? JSON.parse(readFileSync(out, 'utf8')).families : [];
const files = readdirSync(dir).filter((f) => f.endsWith('.json')).sort();
for (const f of files) {
  for (const fam of JSON.parse(readFileSync(join(dir, f), 'utf8'))) {
    const sets = paramSets(fam);
    const swAll = product(fam.switches.map((s) => s.values.length));
    const all = swAll.flatMap((sw) => sets.map((set, k) => ({ sw, set, k })));
    let result = {};
    if (!check && only && !fam.id.includes(only)) {
      // building one family: keep the others' recorded results
      result = (previous.find((p) => p.id === fam.id) || {}).results || {};
    } else if (!check) {
      // Compile errors depend on the switches, not on the values: find them per switch combination, with value set 0.
      let ok = all;
      let err = compile(bundle(fam, all, 0), join(work, `${fam.id}_b0.exe`), 0);
      if (err) {
        const ce = new Set();
        for (const sw of swAll) if (compile(single(fam, { sw, set: sets[0] }, 0), join(work, `${fam.id}_s.exe`), 0)) ce.add(sw.join('.'));
        ok = all.filter((v) => !ce.has(v.sw.join('.')));
        all.filter((v) => ce.has(v.sw.join('.'))).forEach((v) => { result[keyOf(fam, v.sw, v.k)] = '!CE'; });
        if (ok.length) err = compile(bundle(fam, ok, 0), join(work, `${fam.id}_b0.exe`), 0);
        if (err) { problems.push(`${fam.id}: bundle does not compile: ${err.slice(0, 400)}`); continue; }
      }
      if (ok.length) {
        const e2 = compile(bundle(fam, ok, 0), join(work, `${fam.id}_b2.exe`), 2);
        if (e2) { problems.push(`${fam.id}: -O2 build failed`); continue; }
        ok.forEach((v, i) => {
          const a = run(join(work, `${fam.id}_b0.exe`), i);
          const b = run(join(work, `${fam.id}_b2.exe`), i);
          if (a === null || b === null || a !== b) return; // crashes or optimization-dependent output: unreliable
          result[keyOf(fam, v.sw, v.k)] = a;
        });
      }
      // The cosmetic swap must hold: compile another name set and compare with swapped outputs.
      const nsets = Object.values(fam.names || {})[0]?.length || 1;
      if (nsets > 1 && ok.length) {
        const k = 1 + (fam.id.length % (nsets - 1));
        if (!compile(bundle(fam, ok, k), join(work, `${fam.id}_bk.exe`), 0)) {
          ok.forEach((v, i) => {
            const want = result[keyOf(fam, v.sw, v.k)];
            if (want === undefined) return;
            let swapped = want;
            for (const set of Object.values(fam.names)) swapped = swapped.split(set[0]).join(`\u0000${set[k]}\u0001`);
            swapped = swapped.replace(/\u0000|\u0001/g, '');
            const got = run(join(work, `${fam.id}_bk.exe`), i);
            if (got !== swapped) problems.push(`${fam.id} ${keyOf(fam, v.sw, v.k)}: name set ${k} prints ${JSON.stringify(got)}, expected ${JSON.stringify(swapped)}`);
          });
        }
      }
      const kept = Object.keys(result).length;
      console.log(`${fam.id}: ${all.length} variants, ${kept} kept, ${Object.values(result).filter((v) => v === '!CE').length} do not compile`);
    }
    families.push({
      id: fam.id, course: fam.course, section: fam.section || '', topic: fam.topic, difficulty: fam.difficulty || 1, question: fam.question || 'What does this print?',
      body: fam.body || [], main: fam.main, switches: fam.switches, params: fam.params || [], paramSets: (fam.params || []).length ? sets : [],
      names: fam.names || {}, explain: fam.explain, results: result,
    });
  }
}

if (check) {
  if (!existsSync(out)) { console.log('families.json is missing: run node tools/build-families.mjs'); process.exit(1); }
  const cur = JSON.parse(readFileSync(out, 'utf8'));
  const strip = (l) => JSON.stringify(l.map(({ results, ...rest }) => rest));
  if (strip(cur.families) !== strip(families)) { console.log('families.json is out of date: run node tools/build-families.mjs'); process.exit(1); }
  console.log(`families.json is up to date (${families.length} families, ${cur.families.reduce((n, x) => n + Object.keys(x.results).length, 0)} variants)`);
  process.exit(0);
}
rmSync(work, { recursive: true, force: true });
for (const p of problems) console.log('ERROR ' + p);
if (problems.length) process.exit(1);
writeFileSync(out, JSON.stringify({ families }, null, 1) + '\n');
const total = families.reduce((n, x) => n + Object.keys(x.results).length * Math.max(1, (Object.values(x.names)[0] || []).length), 0);
console.log(`wrote ${families.length} families, ${families.reduce((n, x) => n + Object.keys(x.results).length, 0)} verified variants (${total} counting name sets)`);
