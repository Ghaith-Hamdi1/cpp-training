import { esc, fmt, mdLite } from '../core/format.js';
import { highlight } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { KIND, RESULTS, supText } from './data.js';
import { P } from './store.js';
import { U, keys, head, tabs, side, status, term, run, ceText, runSource, codeView, codeTools, para } from './shell.js';

/* The lesson player: a session of steps (a note, a step-through, or an exercise: choice, build the code, fix the code,
   CppQuiz puzzle), with the app's rules: an exercise missed on the first try comes back once at the end of the lesson
   and goes to the review list. */

/** @typedef {{ crumb?: string, once?: boolean, give?: (t: string) => void, status: (extra?: string) => void }} Ctx */
/** @typedef {(s: any, ctx: Ctx, onResult: (ok: boolean) => void, next: () => void) => void} StepFn */

/** Brings the title back into view when a new step starts below the fold. */
export function toTop() { if (U.title.getBoundingClientRect().top < 0) U.title.scrollIntoView({ block: 'start' }); }
const foot = (/** @type {string} */ k, /** @type {string} */ buttons) => (k ? '<span class="k">' + k + '</span>' : '') + '<span class="grow"></span>' + buttons;

/**
 * Runs steps one by one. Missed exercises come back once at the end (not in a review), and go to the review list.
 * @param {any[]} steps @param {{ title: string, crumb: string, review?: boolean, noRetry?: boolean, finish: (scored: boolean[]) => void }} meta
 */
export function session(steps, meta) {
  /** @type {Map<string, boolean>} */
  const results = new Map();
  let retried = !!meta.noRetry, i = 0;
  head(meta.title, meta.crumb);
  /** @type {Ctx} */
  const ctx = { status: (extra) => status('', (extra ? extra + ' &middot; ' : '') + 'Step ' + Math.min(i + 1, steps.length) + ' of ' + steps.length) };
  function next() {
    i++;
    if (i >= steps.length && !retried) {
      retried = true;
      steps.filter((s) => s.id && results.get(s.id) === false && s.kind !== 'puzzle').forEach((s) => steps.push(Object.assign({}, s, { retry: true })));
    }
    if (i >= steps.length) meta.finish([...results.values()]); else show();
  }
  function result(/** @type {any} */ step, /** @type {boolean} */ firstTry) {
    if (step.retry || !step.id || results.has(step.id)) return;
    results.set(step.id, firstTry);
    P.record(step.id, firstTry, !!meta.review);
  }
  function show() {
    const s = steps[i];
    term();
    toTop();
    STEPS[s.kind](s, ctx, (ok) => result(s, ok), next);
  }
  show();
}

/** @type {StepFn} */
function explainStep(s, ctx, _r, next) {
  tabs(s.code ? 'example.cpp' : '');
  U.ed.hidden = !s.code;
  U.ed.innerHTML = s.code ? codeView(s.code) : '';
  if (s.code) codeTools(s.code, { allowed: () => true, view: (t) => { U.ed.innerHTML = codeView(t); } });
  side('Read', '<div class="md">' + para(s.text) + '</div>' + (s.code ? '<p class="kind">Press <b>Run</b> to try the example.</p>' : ''),
    foot('Enter', '<button class="btn" type="button">Continue</button>'));
  /** @type {HTMLElement} */ (U.sideF.querySelector('.btn')).addEventListener('click', next);
  ctx.status('Reading');
  keys.handler = (e) => { if (e.key === 'Enter') { e.preventDefault(); next(); } };
}

/**
 * The shared answer flow in the panel: Check, then right (Continue) or wrong (Try again / Show the answer).
 * check() returns true, false, null (nothing to check yet) or a promise of { ok, note }.
 * @param {{ check: () => any, reveal: () => void, reset: () => void, why: () => string, retry?: boolean, onDone?: (ok: boolean) => void, ctx: Ctx }} o
 * @param {(ok: boolean) => void} onResult @param {() => void} next
 */
function answerFlow({ check, reveal, reset, why, retry, onDone, ctx }, onResult, next) {
  const fb = document.createElement('div');
  fb.setAttribute('role', 'status');
  U.sideB.appendChild(fb);
  // in a quiz (ctx.once) there is one try, and Don't know shows the answer at once
  const once = !!(ctx && ctx.once);
  let tries = 0, over = false, wrongNow = false, busy = false;
  const setFoot = (/** @type {string} */ html, /** @type {string | undefined} */ k = undefined) => { U.sideF.hidden = false; U.sideF.innerHTML = foot(k == null ? 'Enter' : k, html); };
  const checkFoot = () => setFoot((once ? '<button class="btn ghost" type="button" data-a="dunno" title="Show the answer (D)">Don\'t know</button>' : '') + '<button class="btn" type="button" data-a="check">Check</button>');
  checkFoot();
  function finishWith(/** @type {boolean} */ ok, /** @type {string} */ label, /** @type {string | undefined} */ extra = undefined) {
    over = true;
    fb.className = 'fb ' + (ok ? 'ok' : 'no');
    fb.innerHTML = '<b class="' + (ok ? 'ok' : 'no') + '">' + label + '</b> ' + (extra || '') + why();
    setFoot('<button class="btn" type="button" data-a="next">Continue</button>');
    if (onDone) onDone(ok);
    fb.scrollIntoView({ block: 'nearest' });
    /** @type {HTMLElement} */ (U.sideF.querySelector('[data-a="next"]')).focus({ preventScroll: true });
  }
  function settle(/** @type {boolean} */ ok, /** @type {string | undefined} */ extra = undefined) {
    if (ok) { onResult(tries === 0); finishWith(true, retry ? 'Got it this time.' : 'Correct.', extra); }
    else if (once) { onResult(false); reveal(); finishWith(false, 'Not right.', extra); }
    else {
      tries++; wrongNow = true;
      fb.className = 'fb no';
      fb.innerHTML = '<b class="no">Not quite.</b> ' + (extra || 'Have another look, or show the answer.');
      setFoot('<button class="btn ghost" type="button" data-a="reveal">Show the answer</button><button class="btn" type="button" data-a="retry">Try again</button>', '');
    }
  }
  function doCheck() {
    if (over) { next(); return; }
    if (wrongNow || busy) return;
    const res = check();
    if (res === null) return;
    if (res && typeof res.then === 'function') {
      busy = true;
      setFoot('<button class="btn" type="button" disabled>Compiling...</button>', '');
      res.then((/** @type {any} */ r) => { busy = false; settle(r.ok, r.note); }, () => { busy = false; settle(false); });
    } else settle(res);
  }
  U.sideF.onclick = (e) => {
    const a = /** @type {HTMLElement} */ (e.target).dataset && /** @type {HTMLElement} */ (e.target).dataset.a;
    if (a === 'check' || a === 'next') doCheck();
    else if (a === 'retry') { wrongNow = false; fb.className = ''; fb.innerHTML = ''; reset(); checkFoot(); }
    else if (a === 'reveal') { wrongNow = false; onResult(false); reveal(); finishWith(false, 'The answer.'); }
    else if (a === 'dunno') dunno();
  };
  function dunno() {
    if (over || busy || !once) return;
    if (ctx.give) ctx.give('(don\'t know)');
    onResult(false); reveal(); finishWith(false, 'The answer.');
  }
  return { doCheck, dunno, isOver: () => over };
}

/** @type {StepFn} */
function quizStep(s, ctx, onResult, next) {
  const q = s.q;
  const order = shuffle(q.options.map((/** @type {string} */ t, /** @type {number} */ k) => ({ t, k })));
  let pick = -1;
  /** @type {ReturnType<typeof codeTools> | null} */
  let tools = null;
  tabs(q.code ? 'main.cpp' : '');
  U.ed.innerHTML = q.code ? codeView(q.code) : '';
  U.ed.hidden = !q.code;
  side((s.retry ? 'One more try &middot; ' : '') + esc(KIND[q.type] || 'Question'),
    '<p class="q">' + fmt(q.prompt) + '</p><div class="opts" role="group" aria-label="Answer choices">' + order.map((/** @type {any} */ o, /** @type {number} */ k) => '<button class="opt" type="button"><span class="k">' + (k + 1) + '</span><span>' +
      (q.type === 'OUTPUT' && !/\s/.test(o.t.trim()) ? '<code>' + esc(o.t) + '</code>' : fmt(o.t)) + '</span></button>').join('') + '</div>');
  const opts = /** @type {HTMLButtonElement[]} */ ([...U.sideB.querySelectorAll('.opt')]);
  const right = order.findIndex((/** @type {any} */ o) => o.k === q.answer);
  const flow = answerFlow({
    check: () => {
      if (pick < 0) return null;
      const ok = pick === right;
      if (ctx.give) ctx.give(order[pick].t);
      opts[pick].classList.remove('picked');
      opts[pick].classList.add(ok ? 'right' : 'wrong');
      if (ok) opts.forEach((b) => { b.disabled = true; });
      return ok;
    },
    reset: () => { if (pick >= 0) { opts[pick].classList.remove('wrong'); opts[pick].classList.add('out'); opts[pick].disabled = true; } pick = -1; },
    reveal: () => { opts.forEach((b, k) => { b.disabled = true; if (k === right) b.classList.add('right'); }); },
    why: () => '<div class="why-t">' + fmt(q.explanation) + '</div>', retry: s.retry, ctx,
    onDone: () => {
      const t = q.options[q.answer];
      if (q.raw != null) term(q.raw === '!CE' ? ceText : run(q.raw), q.raw === '!CE' ? 'build' : 'what it prints');
      else if (q.type === 'OUTPUT' && !/compile|undefined|unspecified/i.test(t)) term(run(t), 'what it prints');
      else if (/does not compile|compile error/i.test(t)) term(ceText, 'build');
      if (tools) tools.sync();
    },
  }, onResult, next);
  if (q.code) tools = codeTools(q.code, { allowed: () => flow.isOver(), view: (t) => { U.ed.innerHTML = codeView(t); } });
  const choose = (/** @type {number} */ k) => { if (flow.isOver() || !opts[k] || opts[k].disabled) return; pick = k; opts.forEach((b, j) => { b.classList.toggle('picked', j === k); b.setAttribute('aria-pressed', String(j === k)); }); };
  opts.forEach((b, k) => b.addEventListener('click', () => choose(k)));
  ctx.status('1 to ' + opts.length + ' to answer');
  keys.handler = (e) => {
    const n = parseInt(e.key, 10);
    if (n >= 1 && n <= opts.length) choose(n - 1);
    else if (e.key === 'Enter') { e.preventDefault(); flow.doCheck(); }
    else if ((e.key === 'd' || e.key === 'D') && ctx.once) flow.dunno();
  };
}

/** @type {StepFn} */
function buildStep(s, ctx, onResult, next) {
  const b = s.b;
  const tiles = shuffle([...b.answer, ...b.extra]);
  /** @type {number[]} */
  let picked = [];
  tabs('main.cpp');
  U.ed.innerHTML = codeView('// ' + b.prompt.replace(/[*`]/g, '') + '\n', { slot: 1 });
  const area = /** @type {HTMLElement} */ (U.ed.querySelector('.slot-box'));
  side((s.retry ? 'One more try &middot; ' : '') + 'Build the code', '<p class="q">' + fmt(b.prompt) + '</p><p class="kind">Pick the pieces in order. Pick a placed piece to take it back.</p>' +
    '<div class="tiles">' + tiles.map((t) => '<button class="tile" type="button">' + esc(t) + '</button>').join('') + '</div>');
  const btns = /** @type {HTMLButtonElement[]} */ ([...U.sideB.querySelectorAll('.tiles .tile')]);
  function draw() {
    area.innerHTML = picked.map((k, j) => '<button class="tile" type="button" data-j="' + j + '">' + esc(tiles[k]) + '</button>').join('');
    btns.forEach((x, k) => { x.disabled = picked.includes(k); });
  }
  const flow = answerFlow({
    check: () => { if (!picked.length) return null; if (ctx.give) ctx.give(picked.map((k) => tiles[k]).join(' ').replace(/ ;/g, ';')); const ok = picked.map((k) => tiles[k]).join('\u0000') === b.answer.join('\u0000'); area.className = 'slot-box ' + (ok ? 'right' : 'wrong'); return ok; },
    reset: () => { picked = []; area.className = 'slot-box'; draw(); },
    reveal: () => { area.className = 'slot-box'; area.innerHTML = highlight(b.answer.join(' ').replace(/ ;/g, ';')); btns.forEach((x) => { x.disabled = true; }); },
    why: () => '<div class="why-t">' + fmt(b.explanation) + '</div>', retry: s.retry, ctx,
  }, onResult, next);
  btns.forEach((x, k) => x.addEventListener('click', () => { if (!flow.isOver()) { picked.push(k); area.className = 'slot-box'; draw(); } }));
  area.addEventListener('click', (e) => { const j = /** @type {HTMLElement} */ (e.target).dataset.j; if (j != null && !flow.isOver()) { picked.splice(+j, 1); area.className = 'slot-box'; draw(); } });
  ctx.status('Backspace removes the last piece');
  keys.handler = (e) => {
    if (e.key === 'Backspace' && picked.length && !flow.isOver()) { e.preventDefault(); picked.pop(); area.className = 'slot-box'; draw(); }
    else if (e.key === 'Enter') { e.preventDefault(); flow.doCheck(); }
  };
}

/** Spacing that does not matter is ignored: a space survives only between two word characters (as in the app). @param {string} s */
export function normCode(s) {
  const t = s.trim().replace(/\s+/g, ' ');
  const w = (/** @type {string} */ c) => /\w/.test(c);
  let out = '';
  for (let k = 0; k < t.length; k++) if (t[k] !== ' ') out += t[k]; else if (k > 0 && k < t.length - 1 && w(t[k - 1]) && w(t[k + 1])) out += ' ';
  return out;
}

/** Fix the code: a known answer is right at once; anything else is compiled and run, and right when it prints the expected output. @type {StepFn} */
function fixStep(s, ctx, onResult, next) {
  const f = s.f;
  const lines = f.code.split('\n');
  const start = lines[f.line].trim();
  const indent = (lines[f.line].match(/^\s*/) || [''])[0];
  tabs('main.cpp');
  U.ed.innerHTML = codeView(f.code, { edit: { line: f.line } });
  const inp = /** @type {HTMLInputElement} */ (U.ed.querySelector('input'));
  inp.value = start;
  const withLine = () => lines.map((/** @type {string} */ l, /** @type {number} */ k) => (k === f.line ? indent + inp.value : l)).join('\n');
  U.tools.innerHTML = '<button type="button" class="btn sm" title="Compile and run your version (Ctrl+Enter)">&#9654; Run</button>';
  U.tools.onclick = (e) => { if (/** @type {HTMLElement} */ (e.target).closest('button')) runSource(withLine()); };
  keys.runner = () => runSource(withLine());
  side((s.retry ? 'One more try &middot; ' : '') + 'Fix the code', '<p class="q">' + fmt(f.prompt) + '</p><p class="kind">Edit line ' + (f.line + 1) +
    ' and press Enter. Any fix that compiles and prints the expected output counts; <b>Run</b> (Ctrl+Enter) tries it first.</p>');
  const flow = answerFlow({
    check: () => {
      inp.readOnly = true;
      if (ctx.give) ctx.give(inp.value.trim());
      if (f.accept.some((/** @type {string} */ a) => normCode(a) === normCode(inp.value))) {
        inp.className = 'right';
        if (f.out != null) term(run(f.out), 'what it prints');
        return true;
      }
      if (normCode(inp.value) === normCode(start)) { inp.className = 'wrong'; return false; }
      return runSource(withLine()).then((res) => {
        if (!res) { inp.className = 'wrong'; return { ok: false, note: 'Could not compile it (no connection), and it is not one of the known answers. ' }; }
        const ok = res.built && !res.timedOut && f.out != null && res.stdout.trimEnd() === f.out.trimEnd();
        inp.className = ok ? 'right' : 'wrong';
        return { ok, note: ok ? 'Your fix works: it compiles and prints the expected output. ' : (res.built ? 'It compiles, but prints something else: see the output. ' : 'It does not compile: see the output. ') };
      });
    },
    reset: () => { inp.className = ''; inp.readOnly = false; inp.focus(); },
    reveal: () => { inp.value = f.accept[0]; inp.className = ''; inp.readOnly = true; if (f.out != null) term(run(f.out), 'what it prints'); },
    why: () => '<div class="why-t">' + fmt(f.explanation) + '</div>', retry: s.retry, ctx,
  }, onResult, next);
  setTimeout(() => { inp.focus({ preventScroll: true }); inp.setSelectionRange(start.length, start.length); }, 30);
  ctx.status('Line ' + (f.line + 1));
  keys.handler = (e) => { if (e.key === 'Enter') { e.preventDefault(); flow.doCheck(); } };
}

/** @type {StepFn} */
function puzzleStep(s, ctx, onResult, next) {
  const p = s.p;
  /** @type {ReturnType<typeof codeTools> | null} */
  let tools = null;
  tabs('puzzle-' + p.id + '.cpp');
  U.ed.innerHTML = codeView(p.code);
  side('Challenge &middot; CppQuiz #' + p.id, '<p class="q">According to the C++ standard, what does this program do?</p><div class="modes">' + Object.keys(RESULTS).map((r) =>
    '<label><input type="radio" name="pz" value="' + r + '"' + (r === 'OK' ? ' checked' : '') + '> ' + RESULTS[r] +
    (r === 'OK' ? ' <input type="text" id="ac-out" spellcheck="false" autocomplete="off" aria-label="The output">' : '') + '</label>').join('') + '</div>' +
    '<p class="kind"><a href="#" id="ac-hint">Show a hint</a></p>');
  const out = /** @type {HTMLInputElement} */ (document.getElementById('ac-out'));
  const okRadio = /** @type {HTMLInputElement} */ (U.sideB.querySelector('input[value="OK"]'));
  out.addEventListener('focus', () => { okRadio.checked = true; });
  /** @type {HTMLElement} */ (document.getElementById('ac-hint')).addEventListener('click', (e) => { e.preventDefault(); /** @type {HTMLElement} */ (/** @type {HTMLElement} */ (e.target).parentNode).innerHTML = mdLite(supText(p.hint)); });
  const answerText = () => p.result === 'OK' ? 'It prints <code>' + esc(p.answer === '' ? '(nothing)' : p.answer) + '</code>.' : RESULTS[p.result] + '.';
  const flow = answerFlow({
    check: () => { const r = /** @type {HTMLInputElement} */ (U.sideB.querySelector('input[name="pz"]:checked')).value; if (ctx.give) ctx.give(r === 'OK' ? 'It prints: ' + out.value.trim() : RESULTS[r]); return r === p.result && (r !== 'OK' || out.value.trim() === p.answer.trim()); },
    reset: () => { out.focus(); },
    reveal: () => { U.sideB.querySelectorAll('.modes input').forEach((x) => { /** @type {HTMLInputElement} */ (x).disabled = true; }); },
    why: () => '<div class="why-t">' + answerText() + mdLite(supText(p.explanation)) + '</div>', retry: s.retry, ctx,
    onDone: () => {
      if (p.result === 'OK') term(run(p.answer), 'what it prints');
      else if (p.result === 'CE') term('<span class="err">error: the program is ill-formed</span>', 'build');
      else term('<span class="err">' + esc(RESULTS[p.result]) + ': no output you can rely on</span>', 'what it prints');
      if (tools) tools.sync();
    },
  }, onResult, next);
  tools = codeTools(p.code, { allowed: () => flow.isOver(), view: (t) => { U.ed.innerHTML = codeView(t); } });
  setTimeout(() => out.focus({ preventScroll: true }), 30);
  ctx.status('CppQuiz difficulty ' + p.difficulty);
  keys.handler = (e) => { if (e.key === 'Enter') { e.preventDefault(); flow.doCheck(); } };
}

/* ---------------- a step-through, as in a debugger: the paused line, the output so far, and memory ---------------- */
/** @type {StepFn} */
function traceStep(s, ctx, _r, next) {
  const t = s.t;
  /** @type {Array<{ name: string, labels: string[] }>} */
  const groups = [];
  t.frames.forEach((/** @type {any} */ f) => f.boxes.forEach((/** @type {any} */ b) => {
    let g = groups.find((x) => x.name === b.g);
    if (!g) groups.push(g = { name: b.g, labels: [] });
    if (!g.labels.includes(b.l)) g.labels.push(b.l);
  }));
  let k = 0;
  /** @type {any} */
  let typing = null;
  tabs('main.cpp');
  U.tools.innerHTML = '<button type="button" class="btn sm" title="Compile and run the whole program (Ctrl+Enter)">&#9654; Run</button>';
  U.tools.onclick = (e) => { if (/** @type {HTMLElement} */ (e.target).closest('button')) { clearInterval(typing); runSource(t.code); } };
  keys.runner = () => { clearInterval(typing); runSource(t.code); };
  side('Step through', '<p class="q">' + fmt(t.title) + '</p><div class="say" aria-live="polite"></div>' + (groups.length ? '<div class="watch" aria-label="Memory"></div>' : ''),
    foot('&rarr; or F10', '<button class="btn ghost" type="button" data-a="back">Step back</button><button class="btn" type="button" data-a="next">Step over</button>'));
  const say = /** @type {HTMLElement} */ (U.sideB.querySelector('.say'));
  const watch = /** @type {HTMLElement | null} */ (U.sideB.querySelector('.watch'));
  function draw(/** @type {boolean} */ forward) {
    const fr = t.frames[k];
    const prev = t.frames[k - 1];
    U.ed.innerHTML = codeView(t.code, { cur: fr.line - 1 });
    say.innerHTML = '<p>' + fmt(fr.say) + '</p>';
    say.style.animation = 'none'; void say.offsetWidth; say.style.animation = '';
    if (watch) drawWatch(fr, prev);
    clearInterval(typing);
    const before = prev ? prev.out : '';
    const cmd = '<span class="dim">$ ./main</span>\n';
    if (forward && fr.out.startsWith(before) && fr.out.length > before.length) {
      let n = before.length;
      typing = setInterval(() => { n++; term(cmd + esc(fr.out.slice(0, n)) + '<span class="cursor"></span>', 'step-through'); if (n >= fr.out.length) clearInterval(typing); }, 40);
    } else term(cmd + esc(fr.out) + '<span class="cursor"></span>', 'step-through');
    /** @type {HTMLButtonElement} */ (U.sideF.querySelector('[data-a="back"]')).disabled = k === 0;
    /** @type {HTMLElement} */ (U.sideF.querySelector('[data-a="next"]')).textContent = k === t.frames.length - 1 ? 'Continue' : 'Step over';
    ctx.status('Paused on line ' + fr.line + ' &middot; frame ' + (k + 1) + ' of ' + t.frames.length);
  }
  function drawWatch(/** @type {any} */ fr, /** @type {any} */ prev) {
    if (!watch) return;
    const now = new Map(fr.boxes.map((/** @type {any} */ b) => [b.g + ':' + b.l, b]));
    const was = new Map((prev ? prev.boxes : fr.boxes).map((/** @type {any} */ b) => [b.g + ':' + b.l, b]));
    const present = (/** @type {any} */ g) => g.labels.some((/** @type {string} */ l) => now.has(g.name + ':' + l));
    const stack = groups.filter((g) => g.name.endsWith(')')).reverse().filter(present);
    const other = groups.filter((g) => !g.name.endsWith(')')).filter(present);
    const col = (/** @type {any[]} */ gs) => '<div class="col">' + gs.map((g) => '<div class="grp"><div class="gn">' + esc(g.name) + '</div>' +
      g.labels.filter((/** @type {string} */ l) => now.has(g.name + ':' + l)).map((/** @type {string} */ l) => {
        const b = now.get(g.name + ':' + l);
        const changed = prev && (!was.has(g.name + ':' + l) || was.get(g.name + ':' + l).v !== b.v);
        return '<div class="var" data-id="' + esc(g.name + ':' + l) + '"><span class="l">' + esc(l) + '</span><span class="v' + (b.to ? ' ptr' : '') + (changed ? ' chg' : '') + '">' +
          esc(b.v === '' && b.to ? '●' : b.v) + '</span></div>';
      }).join('') + '</div>').join('') + '</div>';
    const cols = [stack, other].filter((gs) => gs.length);
    watch.innerHTML = cols.length ? '<div class="cols' + (cols.length < 2 ? ' one' : '') + '">' + cols.map(col).join('') + '</div><svg aria-hidden="true"></svg>' : '<p class="kind">Nothing in memory yet.</p>';
    requestAnimationFrame(() => arrows(fr, now));
  }
  function arrows(/** @type {any} */ fr, /** @type {Map<string, any>} */ now) {
    const svg = watch && watch.querySelector('svg');
    if (!svg || !watch) return;
    const base = watch.getBoundingClientRect();
    const varEl = (/** @type {string} */ id) => /** @type {HTMLElement | null} */ (watch.querySelector('.var[data-id="' + CSS.escape(id) + '"]'));
    let d = '';
    fr.boxes.forEach((/** @type {any} */ b) => {
      if (!b.to) return;
      const dst = b.to.includes(':') ? b.to : [...now.keys()].find((id) => id.endsWith(':' + b.to));
      const se = varEl(b.g + ':' + b.l), de = dst && varEl(dst);
      if (!se || !de) return;
      const sv = /** @type {HTMLElement} */ (se.querySelector('.v')).getBoundingClientRect(), dr = de.getBoundingClientRect();
      const x1 = sv.right - base.left, y1 = sv.top + sv.height / 2 - base.top;
      const fwd = dr.left > sv.right;
      const x2 = (fwd ? dr.left - 2 : /** @type {HTMLElement} */ (de.querySelector('.v')).getBoundingClientRect().right) - base.left, y2 = dr.top + dr.height / 2 - base.top;
      const bend = fwd ? Math.abs(x2 - x1) / 2 : 26;
      d += '<path d="M' + x1 + ',' + y1 + ' C' + (x1 + bend) + ',' + y1 + ' ' + (fwd ? x2 - bend : x2 + bend) + ',' + y2 + ' ' + x2 + ',' + y2 + '"/>';
      const dir = fwd ? 1 : -1, h = 6;
      d += '<path class="head" d="M' + x2 + ',' + y2 + ' L' + (x2 - dir * h) + ',' + (y2 - h * 0.6) + ' L' + (x2 - dir * h) + ',' + (y2 + h * 0.6) + 'Z"/>';
    });
    svg.innerHTML = d;
  }
  function step(/** @type {number} */ dlt) {
    if (dlt > 0 && k === t.frames.length - 1) { clearInterval(typing); window.removeEventListener('resize', redraw); next(); return; }
    k = Math.max(0, Math.min(t.frames.length - 1, k + dlt));
    draw(dlt > 0);
  }
  U.sideF.onclick = (e) => { const a = /** @type {HTMLElement} */ (e.target).dataset && /** @type {HTMLElement} */ (e.target).dataset.a; if (a === 'next') step(1); else if (a === 'back') step(-1); };
  keys.handler = (e) => {
    if ((e.key === 'F10' && e.shiftKey) || e.key === 'ArrowLeft') { e.preventDefault(); step(-1); }
    else if (e.key === 'F10' || e.key === 'ArrowRight' || e.key === 'Enter') { e.preventDefault(); step(1); }
  };
  const redraw = () => { if (watch && watch.isConnected) arrows(t.frames[k], new Map(t.frames[k].boxes.map((/** @type {any} */ b) => [b.g + ':' + b.l, b]))); };
  window.addEventListener('resize', redraw);
  draw(true);
}

/** @type {Record<string, StepFn>} */
export const STEPS = { explain: explainStep, trace: traceStep, quiz: quizStep, build: buildStep, fix: fixStep, puzzle: puzzleStep };
