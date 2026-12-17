// Exports the lessons, quiz questions and recap cards of the site as one JSON file for the Android app
// (android-quiz/app/src/main/assets/content.json), so a fix to a quiz on the site also reaches the app.
//
// Chapters follow the themes of lessons-pdf/ (the roadmap phases, with the strings lesson as the optional last chapter).
// Every lesson becomes one or more path nodes of 5 to 8 items: its quiz questions in order, with its recap cards as
// the info slides in front. A chapter is "ready" when the app should show it; the others appear as "coming soon".
// Usage: node tools/export-android-content.mjs [--check]
import { mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync, existsSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import vm from 'node:vm';
import { loadRegistry, root as interactive } from './lib/registry.mjs';

const repo = resolve(fileURLToPath(new URL('..', import.meta.url)));
const out = join(repo, 'android-quiz', 'app', 'src', 'main', 'assets', 'content.json');
const check = process.argv.includes('--check');

const dataDir = join(interactive, 'assets', 'data');
const ctx = {};
ctx.window = ctx;
vm.createContext(ctx);
const run = (f) => vm.runInContext(readFileSync(join(dataDir, f), 'utf8'), ctx, { filename: f });
run('lessons.js');
ctx.CT.quizData = {};
for (const f of readdirSync(dataDir).filter((f) => /^quiz-.*\.js$/.test(f))) run(f);
run('mock-bank.js');
run('read-more.js');
run('puzzles.js');
const CT = ctx.CT;
const puzzleById = new Map(CT.puzzleData.map((p) => [p.id, p]));
const usedPuzzles = [];
const lessonById = new Map(CT.lessons.map((l) => [l.id, l]));

const decode = (s) => s.replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&amp;/g, '&');
/** The recap HTML uses only div, p, code, i and b; the app understands **bold** and `code`. */
function htmlToMarkup(html) {
  return decode(
    html
      .replace(/<\/p>\s*<p>/g, '\n\n')
      .replace(/<code>(.*?)<\/code>/gs, '`$1`')
      .replace(/<b>(.*?)<\/b>/gs, '**$1**')
      .replace(/<\/?(div|p|i)>/g, '')
  ).trim();
}

function questionType(q) {
  const text = q.q;
  if (q.code) {
    // "What is wrong ..." must not count as an output question, so the bug words are tested first.
    if (/\b(wrong|bug|mistake|fix|problem|fails?)\b/i.test(text) && !/\b(print|prints|output|outputs)\b/i.test(text)) return 'BUG';
    if (/\b(print|prints|output|outputs|displays?)\b|value of|what is `|result of|which overload/i.test(text)) return 'OUTPUT';
    return 'CONCEPT';
  }
  if (q.opts.length === 2 && /^true$/i.test(q.opts[0]) && /^false$/i.test(q.opts[1])) return 'TRUE_FALSE';
  return 'CONCEPT';
}

const problems = [];
const cardList = [];
const questions = [];
const chapters = [];
const counts = { lessons: 0, questions: 0, cards: 0 };
// Lessons written for the app only (tools/data/android-extra-lessons.json), added after a chapter's site lessons.
const extras = JSON.parse(readFileSync(join(repo, 'tools', 'data', 'android-extra-lessons.json'), 'utf8'));
const usedSections = new Set();

const builds = [];
const fixes = [];
const NL = String.fromCharCode(10);
// ---- Courses -------------------------------------------------------------------------------------------------
// Authored courses (android-quiz/content/courses/*.json) come first; the rest are imported from the site quizzes
// (tools/data/android-imported-courses.json) without the questions listed under "drop".
const courseDir = join(repo, 'android-quiz', 'content', 'courses');
const authored = readdirSync(courseDir).filter((f) => f.endsWith('.json')).sort()
  .map((f) => JSON.parse(readFileSync(join(courseDir, f), 'utf8')));
const imported = JSON.parse(readFileSync(join(repo, 'tools', 'data', 'android-imported-courses.json'), 'utf8'));
const drop = new Set(imported.drop);
const courses = [];
const BOSS_INTRO = 'Ready for a challenge? These puzzles follow the C++ standard to the letter. Decide what the program does, and type the output when it prints something.';
const KIND = { output: 'OUTPUT', concept: 'CONCEPT', bug: 'BUG', compile: 'COMPILE' };

/**
 * A step-through. Authored as { t: 'trace', title, code: [lines], frames: [{ line, say, mem?, print? }] } where mem is
 * { group: [[label, value, pointsTo?], ...] } (kept from the previous frame when left out) and print is the text that
 * frame adds to the output. Exported with full memory and the output so far in every frame.
 */
function traceOf(st, id, problems) {
  let mem = {};
  let out = '';
  const frames = st.frames.map((f, k) => {
    if (f.mem) mem = f.mem;
    out += f.print || '';
    if (!(f.line >= 1 && f.line <= st.code.length)) problems.push(`${id}: frame ${k} points at line ${f.line}`);
    const boxes = Object.entries(mem).flatMap(([g, rows]) => rows.map(([l, v, to]) => ({ g, l, v: v ?? '', ...(to ? { to } : {}) })));
    for (const b of boxes) {
      if (b.to && !boxes.some((o) => (b.to.includes(':') ? `${o.g}:${o.l}` === b.to : o.l === b.to))) problems.push(`${id}: frame ${k}: ${b.l} points at missing ${b.to}`);
    }
    return { line: f.line, say: f.say, boxes, out };
  });
  return { title: st.title, code: st.code.join('\n'), frames };
}

function bossNode(id, title, ids) {
  const ok = ids.filter((p) => {
    if (puzzleById.has(p)) return true;
    problems.push(`boss puzzle ${p} of ${id} does not exist`);
    return false;
  });
  for (const p of ok) if (!usedPuzzles.includes(puzzleById.get(p))) usedPuzzles.push(puzzleById.get(p));
  return { id, title, intro: [BOSS_INTRO], cards: [], items: ok.map((p) => `pz:${p}`), boss: true };
}

for (const course of authored) {
  const chapterIds = [];
  course.sections.forEach((sec, si) => {
    const nodes = [];
    for (const les of sec.lessons) {
      counts.lessons++;
      if (les.boss) { nodes.push(bossNode(les.id, les.title, les.boss)); continue; }
      const steps = [];
      const items = [];
      les.steps.forEach((st, i) => {
        const id = `${les.id}:${i}`;
        if (st.t === 'explain') {
          steps.push({ info: st.text, code: st.code ? st.code.join('\n') : undefined });
        } else if (st.t === 'fix') {
          // fix the code: one line of the program is typed in; any of the accepted lines is right
          const line = st.line - 1;
          if (!(line >= 0 && line < st.code.length)) problems.push(`${id}: fix line ${st.line} is outside the code`);
          if (!st.accept || !st.accept.length) problems.push(`${id}: fix needs accepted answers`);
          if (!st.why) problems.push(`${id}: no explanation`);
          fixes.push({ id, topic: les.title, prompt: st.q, code: st.code.join(NL), line, accept: st.accept, out: st.out, explanation: st.why, ...(st.hint ? { hint: st.hint } : {}) });
          steps.push({ item: id }); items.push(id);
        } else if (st.t === 'trace') {
          steps.push({ trace: traceOf(st, id, problems) });
        } else if (st.t === 'build') {
          builds.push({ id, topic: les.title, prompt: st.q, answer: st.answer, extra: st.extra, explanation: st.why });
          if (new Set([...st.answer, ...st.extra]).size !== st.answer.length + st.extra.length) problems.push(`${id}: build tiles must be unique`);
          steps.push({ item: id }); items.push(id);
        } else {
          const tf = st.t === 'tf';
          const options = tf ? ['True', 'False'] : st.options;
          const answer = tf ? (st.answer ? 0 : 1) : st.answer;
          if (!tf && (options.length < 2 || answer < 0 || answer >= options.length)) problems.push(`${id}: bad options or answer index`);
          if (!st.why) problems.push(`${id}: no explanation`);
          questions.push({
            id, type: tf ? 'TRUE_FALSE' : (KIND[st.kind] || 'CONCEPT'), topic: les.title, prompt: st.q,
            code: st.code ? st.code.join('\n') : undefined, options, answer, explanation: st.why,
          });
          counts.questions++;
          steps.push({ item: id }); items.push(id);
        }
      });
      nodes.push({ id: les.id, title: les.title, intro: [], cards: [], items, steps });
    }
    chapters.push({ id: sec.id, course: course.id, title: `${si + 1}. ${sec.title}`, desc: sec.desc || '', ready: true, nodes });
    chapterIds.push(sec.id);
  });
  courses.push({ id: course.id, title: course.title, blurb: course.blurb, chapters: chapterIds });
}

// Hand-written build exercises for the imported lessons (tools/data/android-builds.json).
const legacyBuilds = JSON.parse(readFileSync(join(repo, 'tools', 'data', 'android-builds.json'), 'utf8'));

for (const ic of imported.courses) {
  if (authored.some((c) => c.id === ic.id)) continue; // rewritten for the app
  const chapterIds = [];
  const sectionLessons = [...ic.lessons.map((l) => ({ site: l })), ...(ic.extra || []).map((e) => ({ extra: e }))];
  sectionLessons.forEach((entry, si) => {
    const nodes = [];
    let title;
    let secId;
    if (entry.site) {
      const lessonId = entry.site;
      const lesson = lessonById.get(lessonId);
      const quiz = CT.quizData[lessonId];
      if (!lesson || !quiz) { problems.push(`lesson ${lessonId}: missing registry entry or quiz`); return; }
      counts.lessons++;
      title = lesson.title;
      secId = `s-${lessonId}`;
      const ids = [];
      quiz.questions.forEach((q, i) => {
        const id = `${lessonId}:${i}`;
        if (drop.has(id)) return;
        if (q.opts.length < 2 || q.a < 0 || q.a >= q.opts.length) problems.push(`${id}: bad options or answer index`);
        questions.push({
          id, type: questionType(q), topic: lesson.title, prompt: q.q.trim(),
          code: q.code ? q.code.replace(/^\n/, '').replace(/\s+$/, '') : undefined,
          options: q.opts.map((o) => o.trim()), answer: q.a, explanation: (q.why || '').trim(), sec: q.sec,
        });
        if (q.sec) usedSections.add(`${lessonId}:${q.sec}`);
        counts.questions++;
        ids.push(id);
      });
      const parts = Math.max(1, Math.ceil(ids.length / 8));
      const lessonCards = CT.mockBank.filter((c) => c.topic === lessonId);
      for (const c of lessonCards) cardList.push({ id: c.id, lesson: lessonId, q: htmlToMarkup(c.q), a: htmlToMarkup(c.a) });
      const cards = lessonCards.map((c) => `**${htmlToMarkup(c.q)}**\n\n${htmlToMarkup(c.a)}`);
      counts.cards += cards.length;
      let qi = 0;
      let ci = 0;
      for (let p = 0; p < parts; p++) {
        const take = Math.floor(ids.length / parts) + (p < ids.length % parts ? 1 : 0);
        const cardTake = Math.floor(cards.length / parts) + (p < cards.length % parts ? 1 : 0);
        nodes.push({
          id: `${lessonId}:n${p}`,
          title: parts > 1 ? `${lesson.title} (${p + 1}/${parts})` : lesson.title,
          intro: cards.slice(ci, ci + cardTake),
          cards: lessonCards.slice(ci, ci + cardTake).map((c) => c.id),
          items: ids.slice(qi, qi + take),
        });
        qi += take;
        ci += cardTake;
      }
    } else {
      const ex = extras.find((e) => e.id === entry.extra);
      counts.lessons++;
      title = ex.title;
      secId = `s-${ex.id}`;
      const ids = ex.questions.map((q, i) => {
        const id = `${ex.id}:${i}`;
        questions.push({ id, type: q.type, topic: ex.title, prompt: q.prompt, code: q.code, options: q.options, answer: q.answer, explanation: q.explanation });
        counts.questions++;
        return id;
      });
      nodes.push({ id: `${ex.id}:n0`, title: ex.title, intro: ex.intro, cards: [], items: ids });
    }
    for (const b of legacyBuilds) {
      const node = nodes.find((n) => n.id === b.node);
      if (!node) continue;
      node.items.splice(Math.ceil(node.items.length / 2), 0, b.id);
      builds.push({ id: b.id, topic: b.topic, prompt: b.prompt, answer: b.answer, extra: b.extra, explanation: b.explanation });
    }
    chapters.push({ id: secId, course: ic.id, title: `${si + 1}. ${title}`, desc: '', ready: true, nodes });
    chapterIds.push(secId);
  });
  if (ic.boss && chapterIds.length) {
    chapters[chapters.length - 1].nodes.push(bossNode(`${ic.id}:boss`, 'Boss puzzles', ic.boss));
  }
  courses.push({ id: ic.id, title: ic.title, blurb: ic.blurb, chapters: chapterIds });
}

// Course order: the learning path, basics first.
const ORDER = ['fundamentals', 'classes', 'library', 'raii', 'modern', 'concurrency', 'interview', 'further'];
courses.sort((x, y) => (ORDER.indexOf(x.id) + 1 || 99) - (ORDER.indexOf(y.id) + 1 || 99));

// Lint: long code lines and leftovers the app cannot show.
for (const q of questions) {
  if (q.code) {
    const longest = Math.max(...q.code.split('\n').map((l) => l.length));
    if (longest > 60) problems.push(`${q.id}: code line of ${longest} characters (the app shrinks the font to fit)`);
  }
  for (const t of [q.prompt, q.explanation, ...q.options]) {
    if (/<(p|div|code|b|i)>/.test(t)) problems.push(`${q.id}: HTML left in text`);
  }
}

// "Go deeper" notes: the book sections behind the lesson sections that the questions come from.
const sections = {};
for (const key of usedSections) {
  const [lessonId, sec] = key.split(':');
  const note = CT.readMore.lessons[lessonId] && CT.readMore.lessons[lessonId][sec];
  if (note && note.r.length) sections[key] = { t: note.t, r: note.r };
}
const readMore = { books: CT.readMore.books, sections };

// Step-throughs for lessons that are defined in the app itself (the virtual chapter), by node id.
const traces = {};
const traceFile = join(repo, 'android-quiz', 'content', 'traces.json');
if (existsSync(traceFile)) {
  for (const [node, list] of Object.entries(JSON.parse(readFileSync(traceFile, 'utf8')))) {
    traces[node] = list.map((st, i) => traceOf(st, `${node}:trace${i}`, problems));
  }
}
const json = JSON.stringify({ chapters, questions, builds, fixes, cards: cardList, readMore, courses, traces }, null, 1) + '\n';

// The puzzles of the boss nodes, with the licence that goes with them. The leading #include lines are dropped
// from the code, since the app shows only the part that matters.
const puzzlesOut = join(dirname(out), 'puzzles.json');
const puzzlesJson = JSON.stringify({
  license: {
    name: 'CC BY-SA 4.0',
    url: 'https://creativecommons.org/licenses/by-sa/4.0/',
    credit: 'These questions come from CppQuiz.org by Anders Schau Knatten and contributors.',
    source: 'https://github.com/knatten/cppquiz23',
    changes: 'Reformatted into this data file; the leading #include lines are not shown. The text is otherwise unchanged.',
  },
  puzzles: usedPuzzles.map((p) => ({
    id: p.id,
    difficulty: p.d,
    result: p.r,
    answer: p.a,
    code: p.code.replace(/^(#include[^\n]*\n)+\s*/, '').trimEnd(),
    hint: p.hint,
    explanation: p.ex,
  })),
}, null, 1) + '\n';
// The same courses for the website (interactive/courses.html), split so a page loads only what it shows:
// app/index.js sets CT.app to the course list and the lesson outline (enough for the course pages and progress), and
// app/<course>.js adds one course's lessons, exercises, challenge puzzles and endless practice families (from
// families.json, built by tools/build-families.mjs) to CT.appParts. js/courses/data.js loads them.
const webDir = join(repo, 'interactive', 'assets', 'data', 'app');
const familiesFile = join(dirname(out), 'families.json');
const allFamilies = existsSync(familiesFile) ? JSON.parse(readFileSync(familiesFile, 'utf8')).families : [];
const webPuzzles = JSON.parse(puzzlesJson);
const HEAD = '/* GENERATED by tools/export-android-content.mjs from android-quiz/content: do not edit by hand */' + NL + 'window.CT = window.CT || {};' + NL;
const itemExists = new Set([...questions, ...builds, ...fixes].map((x) => x.id).concat(webPuzzles.puzzles.map((p) => 'pz:' + p.id)));
const lightNode = (n) => {
  const raw = n.steps && n.steps.length ? n.steps : [...n.intro.map((t) => ({ info: t })), ...n.items.map((i) => ({ item: i }))];
  const o = { id: n.id, title: n.title, items: n.items, ex: raw.filter((st) => st.item && itemExists.has(st.item)).length };
  if (n.boss) o.boss = true;
  if (raw.some((st) => st.trace)) o.trace = true;
  return o;
};
const webFiles = new Map();
webFiles.set('index.js', HEAD + 'window.CT.app = ' + JSON.stringify({
  courses,
  chapters: chapters.map((c) => Object.assign({}, c, { nodes: c.nodes.map(lightNode) })),
  endless: [...new Set(allFamilies.map((f) => f.course))],
  license: webPuzzles.license,
}) + ';' + NL);
for (const c of courses) {
  const chs = chapters.filter((ch) => ch.course === c.id);
  const ids = new Set(chs.flatMap((ch) => ch.nodes.flatMap((n) => n.items)));
  webFiles.set(c.id + '.js', HEAD + 'window.CT.appParts = window.CT.appParts || {};' + NL + 'window.CT.appParts[' + JSON.stringify(c.id) + '] = ' + JSON.stringify({
    chapters: chs,
    questions: questions.filter((x) => ids.has(x.id)),
    builds: builds.filter((x) => ids.has(x.id)),
    fixes: fixes.filter((x) => ids.has(x.id)),
    puzzles: webPuzzles.puzzles.filter((p) => ids.has('pz:' + p.id)),
    families: allFamilies.filter((f) => f.course === c.id),
  }) + ';' + NL);
}
const nodeCount = chapters.reduce((n, c) => n + c.nodes.length, 0);
console.log(`${counts.lessons} lessons, ${nodeCount} nodes, ${counts.questions} questions, ${builds.length} build exercises, ${courses.length} courses, ${Object.keys(sections).length} reading notes, ${counts.cards} recap cards`);
const fatal = problems.filter((p) => !/the app shrinks the font/.test(p));
for (const p of problems) console.log((fatal.includes(p) ? 'ERROR ' : 'note  ') + p);
if (fatal.length) process.exit(1);

const norm = (f) => (existsSync(f) ? readFileSync(f, 'utf8').replace(/\r\n/g, '\n') : null);
if (check) {
  const webStale = [...webFiles].some(([f, text]) => norm(join(webDir, f)) !== text) ||
    (existsSync(webDir) && readdirSync(webDir).some((f) => !webFiles.has(f)));
  if (norm(out) !== json || norm(puzzlesOut) !== puzzlesJson || webStale) {
    console.log('content.json, puzzles.json or the web course data (interactive/assets/data/app/) is out of date: run node tools/export-android-content.mjs');
    process.exit(1);
  }
  console.log('content.json and puzzles.json are up to date');
} else {
  mkdirSync(dirname(out), { recursive: true });
  writeFileSync(out, json);
  writeFileSync(puzzlesOut, puzzlesJson);
  mkdirSync(webDir, { recursive: true });
  for (const f of readdirSync(webDir)) if (!webFiles.has(f)) rmSync(join(webDir, f));
  for (const [f, text] of webFiles) writeFileSync(join(webDir, f), text);
  console.log('wrote ' + out + ' and puzzles.json (' + usedPuzzles.length + ' puzzles)');
}
