// Compiles and runs every code question of the app's courses marked "check": true, and fails when the marked
// answer is not what the program really does. Programs are built at -O0 and -O2 and must agree.
// Code without a main() is wrapped in one; common headers are always included.
// Usage: node tools/verify-android-content.mjs [course-file-filter]   (needs g++ on PATH, or CXX set)
import { readFileSync, readdirSync, writeFileSync, mkdirSync, rmSync, existsSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { tmpdir } from 'node:os';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';

const repo = resolve(fileURLToPath(new URL('..', import.meta.url)));
const dir = join(repo, 'android-quiz', 'content', 'courses');
const filter = process.argv[2] || '';
const CXX = process.env.CXX || 'g++';
const work = join(tmpdir(), 'cppquiz-verify');
mkdirSync(work, { recursive: true });

const HEADERS = ['iostream', 'string', 'vector', 'memory', 'utility', 'algorithm', 'numeric', 'map', 'set', 'unordered_map',
  'optional', 'variant', 'functional', 'string_view', 'array', 'type_traits', 'cstring', 'climits', 'cstdint', 'stdexcept',
  'list', 'deque', 'span', 'tuple', 'sstream', 'iterator', 'thread', 'mutex', 'atomic', 'future', 'concepts',
  'forward_list', 'stack', 'queue', 'unordered_set']
  .map((h) => `#include <${h}>`).join('\n');

function program(lines) {
  const code = lines.join('\n');
  return HEADERS + '\n' + (/\bint\s+main\s*\(/.test(code) ? code : `int main() {\n${code}\n}`) + '\n';
}

function build(src, opt) {
  const cpp = join(work, 't.cpp');
  const exe = join(work, `t${opt}.exe`);
  writeFileSync(cpp, src);
  const c = spawnSync(CXX, ['-std=c++20', '-w', `-O${opt}`, cpp, '-o', exe], { encoding: 'utf8' });
  if (c.status !== 0) return { ce: true, err: (c.stderr || '').split('\n').slice(0, 3).join(' ') };
  const r = spawnSync(exe, [], { encoding: 'utf8', timeout: 10000 });
  return { ce: false, out: r.stdout, code: r.status };
}

let checked = 0;
const failures = [];
const sources = readdirSync(dir).filter((f) => f.endsWith('.json') && f.includes(filter)).sort()
  .map((f) => JSON.parse(readFileSync(join(dir, f), 'utf8')));
// step-throughs for the lessons defined in the app (traces.json: node id -> list of trace steps)
const traceFile = join(dir, '..', 'traces.json');
if (!filter && existsSync(traceFile)) {
  sources.push({ sections: [{ lessons: Object.entries(JSON.parse(readFileSync(traceFile, 'utf8'))).map(([id, steps]) => ({ id, steps })) }] });
}
for (const course of sources) {
  for (const sec of course.sections) {
    for (const les of sec.lessons) {
      (les.steps || []).forEach((st, i) => {
        if (!st.check || !st.code) return;
        checked++;
        const id = `${les.id}:${i}`;
        if (st.t === 'fix') {
          // the program as shown must be broken (no compile, or not the expected output), and every accepted
          // line must fix it: it compiles and prints `out`, at -O0 and -O2
          const withLine = (l) => st.code.map((c, k) => (k === st.line - 1 ? c.match(/^\s*/)[0] + l : c));
          const broken = build(program(st.code), 0);
          if (!broken.ce && broken.out === st.out) failures.push(`${id}: the code as shown already works`);
          for (const acc of st.accept) {
            const src = program(withLine(acc));
            const a = build(src, 0);
            if (a.ce) { failures.push(`${id}: accepted "${acc}" does not compile: ${a.err}`); continue; }
            const b = build(src, 2);
            if (a.out !== st.out || b.out !== st.out) failures.push(`${id}: accepted "${acc}" prints ${JSON.stringify(a.out)} / ${JSON.stringify(b.out)}, expected ${JSON.stringify(st.out)}`);
          }
          return;
        }
        if (st.t === 'trace') {
          // a step-through must end with exactly what the program prints
          const want = st.frames.map((f) => f.print || '').join('');
          const a = build(program(st.code), 0);
          if (a.ce) failures.push(`${id}: does not compile: ${a.err}`);
          else if (a.out !== want) failures.push(`${id}: prints ${JSON.stringify(a.out)}, the trace shows ${JSON.stringify(want)}`);
          return;
        }
        const want = st.options[st.answer];
        const src = program(st.code);
        const a = build(src, 0);
        if (st.kind === 'compile' || /does not compile/i.test(want)) {
          if (!a.ce) failures.push(`${id}: expected a compile error, but it compiled`);
          return;
        }
        if (a.ce) { failures.push(`${id}: does not compile: ${a.err}`); return; }
        const b = build(src, 2);
        if (a.out !== b.out) failures.push(`${id}: -O0 and -O2 disagree: ${JSON.stringify(a.out)} vs ${JSON.stringify(b.out)}`);
        if (a.out !== want && a.out.trim() !== want.trim()) failures.push(`${id}: prints ${JSON.stringify(a.out)}, answer says ${JSON.stringify(want)}`);
        // every other option must differ from the real output, or the question has two right answers
        st.options.forEach((o, k) => { if (k !== st.answer && o.trim() === a.out.trim()) failures.push(`${id}: option ${k} is also right`); });
      });
    }
  }
}
rmSync(work, { recursive: true, force: true });
console.log(`${checked} programs checked, ${failures.length} failures`);
for (const f of failures) console.log('FAIL ' + f);
process.exit(failures.length ? 1 : 0);
