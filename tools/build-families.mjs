// Builds the truth tables of the endless-practice families (android-quiz/content/families/*.json) into
// android-quiz/app/src/main/assets/families.json.
//
// A family is one program with a few switches. Every combination of switch values is a variant; this tool
// compiles every variant with g++ and records what it really prints, or that it does not compile. Variants
// whose output differs between -O0 and -O2 are dropped as unreliable.
// Cosmetic names ({{Base}}, {{Derived}}, ...) come in sets; outputs are recorded for set 0, and the app swaps
// names in the code and the output together. One other set is compiled per family to check that the swap holds.
//
// Usage: node tools/build-families.mjs [--check]   (needs g++ on PATH, or CXX set; --check only compares JSON)
import { readFileSync, readdirSync, writeFileSync, mkdirSync, rmSync, existsSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { tmpdir } from 'node:os';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';

const repo = resolve(fileURLToPath(new URL('..', import.meta.url)));
const dir = join(repo, 'android-quiz', 'content', 'families');
const out = join(repo, 'android-quiz', 'app', 'src', 'main', 'assets', 'families.json');
const check = process.argv.includes('--check');
const CXX = process.env.CXX || 'g++';
const work = join(tmpdir(), 'cppquiz-families');

const HEADERS = ['iostream', 'string', 'vector', 'memory', 'utility', 'map', 'set', 'functional', 'stdexcept', 'optional', 'variant', 'algorithm', 'numeric', 'array', 'type_traits']
  .map((h) => `#include <${h}>`).join('\n');

function combos(switches) {
  let all = [[]];
  for (const s of switches) all = all.flatMap((c) => s.values.map((_, i) => [...c, i]));
  return all;
}

function fill(lines, fam, combo, names) {
  let text = lines.join('\n');
  fam.switches.forEach((s, k) => { text = text.split(`{{${s.name}}}`).join(s.values[combo[k]].v); });
  for (const [key, set] of Object.entries(fam.names || {})) text = text.split(`{{${key}}}`).join(set[names]);
  return text;
}

function compile(src, exe, opt) {
  const cpp = exe.replace(/\.exe$/, '.cpp');
  writeFileSync(cpp, src);
  const r = spawnSync(CXX, ['-std=c++20', '-w', `-O${opt}`, cpp, '-o', exe], { encoding: 'utf8' });
  return r.status === 0 ? null : (r.stderr || 'error');
}

function run(exe, arg) {
  const r = spawnSync(exe, arg === undefined ? [] : [String(arg)], { encoding: 'utf8', timeout: 10000 });
  return r.status === 0 ? r.stdout : null;
}

/** One translation unit holding every variant in its own namespace; main runs the variant named by argv[1]. */
function bundle(fam, list, names) {
  let src = HEADERS + '\n';
  list.forEach((c, i) => {
    src += `namespace v${i} {\n${fill(fam.body || [], fam, c, names)}\nvoid run() {\n${fill(fam.main, fam, c, names)}\n}\n}\n`;
  });
  src += 'int main(int argc, char** argv) {\n  int k = std::atoi(argv[1]);\n  switch (k) {\n';
  list.forEach((_, i) => { src += `    case ${i}: v${i}::run(); break;\n`; });
  return src + '  }\n}\n';
}

function single(fam, c, names) {
  return `${HEADERS}\n${fill(fam.body || [], fam, c, names)}\nint main() {\n${fill(fam.main, fam, c, names)}\n}\n`;
}

const families = [];
const problems = [];
if (!check) {
  rmSync(work, { recursive: true, force: true });
  mkdirSync(work, { recursive: true });
}
const files = readdirSync(dir).filter((f) => f.endsWith('.json')).sort();
for (const f of files) {
  for (const fam of JSON.parse(readFileSync(join(dir, f), 'utf8'))) {
    const all = combos(fam.switches);
    const result = {};
    if (!check) {
      // Find the variants that do not compile, one by one only when the bundle fails.
      let ok = all;
      let err = compile(bundle(fam, all, 0), join(work, `${fam.id}_b0.exe`), 0);
      if (err) {
        ok = [];
        for (const c of all) {
          if (compile(single(fam, c, 0), join(work, `${fam.id}_s.exe`), 0)) result[c.join('.')] = '!CE';
          else ok.push(c);
        }
        if (ok.length) err = compile(bundle(fam, ok, 0), join(work, `${fam.id}_b0.exe`), 0);
        if (err) { problems.push(`${fam.id}: bundle does not compile: ${err.slice(0, 300)}`); continue; }
      }
      if (ok.length) {
        const e2 = compile(bundle(fam, ok, 0), join(work, `${fam.id}_b2.exe`), 2);
        if (e2) { problems.push(`${fam.id}: -O2 build failed`); continue; }
        ok.forEach((c, i) => {
          const a = run(join(work, `${fam.id}_b0.exe`), i);
          const b = run(join(work, `${fam.id}_b2.exe`), i);
          if (a === null || b === null || a !== b) return; // crashes or optimization-dependent output: unreliable
          result[c.join('.')] = a;
        });
      }
      // The cosmetic swap must hold: compile another name set and compare with swapped outputs.
      const sets = Object.values(fam.names || {})[0]?.length || 1;
      if (sets > 1 && ok.length) {
        const k = 1 + (fam.id.length % (sets - 1));
        if (!compile(bundle(fam, ok, k), join(work, `${fam.id}_bk.exe`), 0)) {
          ok.forEach((c, i) => {
            const want = result[c.join('.')];
            if (want === undefined) return;
            let swapped = want;
            for (const set of Object.values(fam.names)) swapped = swapped.split(set[0]).join(`\u0000${set[k]}\u0001`);
            swapped = swapped.replace(/\u0000|\u0001/g, '');
            const got = run(join(work, `${fam.id}_bk.exe`), i);
            if (got !== swapped) problems.push(`${fam.id} ${c.join('.')}: name set ${k} prints ${JSON.stringify(got)}, expected ${JSON.stringify(swapped)}`);
          });
        }
      }
      const kept = Object.keys(result).length;
      console.log(`${fam.id}: ${all.length} variants, ${kept} kept, ${Object.values(result).filter((v) => v === '!CE').length} do not compile`);
    }
    families.push({
      id: fam.id, course: fam.course, section: fam.section || '', topic: fam.topic, difficulty: fam.difficulty || 1, question: fam.question || 'What does this print?',
      body: fam.body || [], main: fam.main, switches: fam.switches, names: fam.names || {}, explain: fam.explain, results: result,
    });
  }
}

if (check) {
  if (!existsSync(out)) { console.log('families.json is missing: run node tools/build-families.mjs'); process.exit(1); }
  const cur = JSON.parse(readFileSync(out, 'utf8'));
  const strip = (l) => JSON.stringify(l.map(({ results, ...rest }) => rest));
  if (strip(cur.families) !== strip(families)) { console.log('families.json is out of date: run node tools/build-families.mjs'); process.exit(1); }
  console.log(`families.json is up to date (${families.length} families)`);
  process.exit(0);
}
rmSync(work, { recursive: true, force: true });
for (const p of problems) console.log('ERROR ' + p);
if (problems.length) process.exit(1);
writeFileSync(out, JSON.stringify({ families }, null, 1) + '\n');
console.log(`wrote ${families.length} families, ${families.reduce((n, f) => n + Object.keys(f.results).length, 0)} verified variants`);
