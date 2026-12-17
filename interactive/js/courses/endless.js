import { esc, fmt } from '../core/format.js';
import { shuffle } from '../core/random.js';
import { A, ensure, ensureAll } from './data.js';
import { get, put, P } from './store.js';
import { U, keys, nav, head, tabs, side, status, term, run, ceText, codeView, codeTools, go, linkBtn } from './shell.js';
import { toTop } from './steps.js';

/* Endless practice, with the app's rules: one program, small changes. A family is a program with switches; each
   question differs from the last one of its family in one switch. Three lives; a streak multiplies the points. */

/** A family of generated questions. @param {any} f */
export function family(f) {
  const nameSets = (Object.values(f.names)[0] || [0]).length;
  // a combo is the switch choices, plus the index of the value set at the end for a family with random values
  const hasParams = (f.params || []).length > 0 && (f.paramSets || []).length > 0;
  const keyOf = (/** @type {number[]} */ combo) => hasParams ? combo.slice(0, -1).join('.') + '#' + combo[combo.length - 1] : combo.join('.');
  const subst = (/** @type {string} */ text, /** @type {number[]} */ combo, /** @type {number} */ set) => {
    let t = text;
    f.switches.forEach((/** @type {any} */ s, /** @type {number} */ k) => { t = t.split('{{' + s.name + '}}').join(s.values[combo[k]].v); });
    if (hasParams) { const vs = f.paramSets[combo[combo.length - 1]]; f.params.forEach((/** @type {any} */ p, /** @type {number} */ i) => { t = t.split('{{' + p.name + '}}').join(p.values[vs[i]]); }); }
    Object.entries(f.names).forEach(([key, list]) => { t = t.split('{{' + key + '}}').join(/** @type {string[]} */ (list)[set]); });
    return t;
  };
  return {
    f, nameSets,
    /** @returns {number[][]} */
    combos: () => Object.keys(f.results).map((k) => {
      const sw = k.split('#')[0].split('.').filter((x) => x !== '').map(Number);
      return k.includes('#') ? [...sw, Number(k.split('#')[1])] : sw;
    }),
    code: (/** @type {number[]} */ combo, /** @type {number} */ set) => {
      const b = subst(f.body.join('\n'), combo, set);
      const m = subst(f.main.join('\n'), combo, set).split('\n').map((l) => '    ' + l.replace(/^ {4}/, '')).join('\n');
      return (b.trim() ? b + '\n\n' : '') + 'int main() {\n' + m + '\n}';
    },
    /** @returns {string | null | undefined} */
    output: (/** @type {number[]} */ combo, /** @type {number} */ set) => {
      const r = f.results[keyOf(combo)];
      if (r == null || r === '!CE') return r;
      let o = r;
      Object.values(f.names).forEach((list) => { o = o.split(/** @type {string[]} */ (list)[0]).join('\u0000' + /** @type {string[]} */ (list)[set] + '\u0001'); });
      return o.replace(/[\u0000\u0001]/g, '');
    },
    say: (/** @type {number} */ k, /** @type {number[]} */ combo, /** @type {number} */ set) => k >= f.switches.length ? 'only the values in the program changed' : subst(f.switches[k].values[combo[k]].say, combo, set),
    explain: (/** @type {number} */ set) => { let e = f.explain; Object.entries(f.names).forEach(([key, list]) => { e = e.split('{{' + key + '}}').join(/** @type {string[]} */ (list)[set]); }); return e; },
  };
}
/** @typedef {ReturnType<typeof family>} Family */
export const showOutput = (/** @type {string} */ o) => o === '!CE' ? 'It does not compile' : o === '' ? '(prints nothing)' : o.replace(/\n/g, '↵');
const multiplier = (/** @type {number} */ streak) => 1 + Math.min(streak, 4) * 0.5;

/**
 * Picks generated questions from [fams] as the app does: a family weighted by past mistakes, then a neighbour of its
 * last combo (one switch different), never a variant seen before. The seen list and mistakes are kept in this browser.
 * @param {Family[]} fams
 */
export function makeGen(fams) {
  const seen = new Set(get('seen', []));
  /** @type {Map<string, { combo: number[], code: string }>} */
  const last = new Map();
  /** @type {string | null} */
  let lastFamily = null;
  const mistakes = (/** @type {string} */ fid, /** @type {number} */ k) => /** @type {number} */ (get('miss:' + fid + ':' + k, 0));
  const addMistake = (/** @type {string} */ fid, /** @type {number} */ k, /** @type {number} */ d) => put('miss:' + fid + ':' + k, Math.max(0, mistakes(fid, k) + d));
  function next() {
    const pool = fams.filter((x) => x.f.id !== lastFamily || fams.length === 1);
    const weights = pool.map((x) => 1 + x.f.switches.reduce((/** @type {number} */ n, /** @type {any} */ _s, /** @type {number} */ k) => n + mistakes(x.f.id, k), 0) * 0.5);
    let r = Math.random() * weights.reduce((a, b) => a + b, 0);
    let fam = pool[pool.length - 1];
    for (let k = 0; k < pool.length; k++) { r -= weights[k]; if (r <= 0) { fam = pool[k]; break; } }
    lastFamily = fam.f.id;
    const combos = fam.combos();
    const prev = last.get(fam.f.id);
    const diff = (/** @type {number[]} */ a, /** @type {number[]} */ b) => a.filter((x, j) => x !== b[j]).length;
    const key = (/** @type {number[]} */ c, /** @type {number} */ s) => fam.f.id + '|' + c.join('.') + '|' + s;
    const sets = shuffle([...Array(fam.nameSets).keys()]);
    const cands = prev
      ? combos.filter((c) => diff(c, prev.combo) === 1).map((c) => {
        const k = c.findIndex((x, j) => x !== prev.combo[j]);
        return { c, w: (fam.output(c, 0) !== fam.output(prev.combo, 0) ? 2 : 0) + mistakes(fam.f.id, k) * 0.3 + Math.random() };
      }).sort((a, b) => b.w - a.w).map((x) => x.c)
      : shuffle(combos);
    /** @type {[number[], number] | null} */
    let pick = null;
    for (const c of [...cands, ...shuffle(combos)]) { for (const s of sets) if (!seen.has(key(c, s))) { pick = [c, s]; break; } if (pick) break; }
    const [combo, set] = pick || [combos[Math.floor(Math.random() * combos.length)], sets[0]];
    seen.add(key(combo, set)); put('seen', Array.from(seen));
    const answer = /** @type {string} */ (fam.output(combo, set));
    const others = shuffle([...new Set(combos.map((c) => fam.output(c, set)).filter((o) => o != null && o !== answer))]);
    const near = [...new Set(combos.filter((c) => diff(c, combo) === 1).map((c) => fam.output(c, set)).filter((o) => o != null && o !== answer))];
    const opts = /** @type {string[]} */ ([...new Set([...near, ...others])].slice(0, 3));
    if (opts.length < 3 && answer !== '!CE' && !opts.includes('!CE')) opts.push('!CE');
    const changed = prev ? combo.findIndex((x, j) => x !== prev.combo[j]) : -1;
    const src = fam.code(combo, set);
    last.set(fam.f.id, { combo, code: src });
    return { fam, combo, set, code: src, answer, options: shuffle([...opts, answer]), changed: changed >= 0 ? changed : null, prevCode: prev ? prev.code : null };
  }
  return { next, addMistake };
}

/** A run of endless practice on one course's families, or all ('all'). @param {string} scope */
export async function endlessView(scope) {
  nav('endless');
  head('Endless practice', 'App courses');
  await (scope === 'all' ? ensureAll() : ensure([scope]));
  const fams = A.families.filter((f) => scope === 'all' || f.course === scope).map(family);
  if (!fams.length) { go(''); return; }
  const gen = makeGen(fams);
  let lives = 3, score = 0, streak = 0, count = 0;
  const scopeName = scope === 'all' ? 'All topics' : (A.courses.find((c) => c.id === scope) || { title: scope }).title;
  const hud = () => '<span class="hud"><span class="hearts" aria-label="' + lives + ' lives left">' + '♥'.repeat(lives) + '<span class="lost">' + '♥'.repeat(3 - lives) + '</span></span><span>×' + multiplier(streak).toFixed(1) + '</span><span>Score ' + score + '</span></span>';

  function question() {
    const v = gen.next();
    count++;
    let pick = -1, answered = false;
    const pl = v.prevCode ? v.prevCode.split('\n') : null;
    const chg = new Set(pl ? v.code.split('\n').map((l, j) => (pl[j] !== l ? j : -1)).filter((j) => j >= 0) : []);
    head('Endless practice &middot; ' + esc(scopeName), 'App courses &rsaquo; ' + esc(v.fam.f.topic));
    toTop();
    tabs('endless-' + count + '.cpp');
    const view = (/** @type {string} */ t) => { U.ed.innerHTML = codeView(t, t === v.code ? { chg } : {}); };
    view(v.code);
    const tools = codeTools(v.code, { allowed: () => answered, view });
    side('Question ' + count, '<p class="q">' + fmt(v.fam.f.question) + '</p>' + (v.prevCode ? '<p class="kind">Highlighted lines changed since the last question from this program.</p>' : '') +
      '<div class="opts" role="group" aria-label="Answer choices">' + v.options.map((o, k) => '<button class="opt" type="button"><span class="k">' + (k + 1) + '</span><span>' +
        (o === '!CE' ? 'It does not compile' : '<code>' + esc(showOutput(o)) + '</code>') + '</span></button>').join('') + '</div><div role="status"></div>',
      '<span class="k">1 to 4, Enter</span><span class="grow"></span><button class="btn ghost" type="button" data-a="stop">Stop</button><button class="btn" type="button" data-a="go">Check</button>');
    term();
    status('', hud());
    const opts = /** @type {HTMLButtonElement[]} */ ([...U.sideB.querySelectorAll('.opt')]);
    const fb = /** @type {HTMLElement} */ (U.sideB.lastElementChild);
    const btn = /** @type {HTMLElement} */ (U.sideF.querySelector('[data-a="go"]'));
    const choose = (/** @type {number} */ k) => { if (answered || !opts[k]) return; pick = k; opts.forEach((b, j) => b.classList.toggle('picked', j === k)); };
    opts.forEach((b, k) => b.addEventListener('click', () => choose(k)));
    function submit() {
      if (answered) { if (lives <= 0) over(); else question(); return; }
      if (pick < 0) return;
      answered = true;
      tools.sync();
      const ok = v.options[pick] === v.answer;
      opts.forEach((b, k) => { b.disabled = true; b.classList.remove('picked'); if (v.options[k] === v.answer) b.classList.add('right'); });
      let gained = 0;
      if (ok) { gained = Math.round(100 * v.fam.f.difficulty * multiplier(streak)); score += gained; streak++; if (v.changed != null) gen.addMistake(v.fam.f.id, v.changed, -1); }
      else { opts[pick].classList.add('wrong'); streak = 0; lives--; gen.addMistake(v.fam.f.id, v.changed != null ? v.changed : Math.floor(Math.random() * v.combo.length), 2); }
      status('', hud());
      const what = v.changed != null ? '<p><b>What changed:</b> ' + fmt(v.fam.say(v.changed, v.combo, v.set)) + '.</p>' : '';
      fb.className = 'fb ' + (ok ? 'ok' : 'no');
      fb.innerHTML = '<b class="' + (ok ? 'ok">Correct. +' + gained : 'no">Not this time.') + '</b>' + what + '<p>' + fmt(v.fam.explain(v.set)) + '</p>';
      fb.scrollIntoView({ block: 'nearest' });
      if (v.answer === '!CE') term(ceText, 'build'); else term(run(v.answer), 'what it prints');
      btn.textContent = lives <= 0 ? 'See your score' : 'Next';
      btn.focus({ preventScroll: true });
    }
    U.sideF.onclick = (e) => { const a = /** @type {HTMLElement} */ (e.target).dataset && /** @type {HTMLElement} */ (e.target).dataset.a; if (a === 'go') submit(); else if (a === 'stop') over(); };
    keys.handler = (e) => {
      const n = parseInt(e.key, 10);
      if (n >= 1 && n <= opts.length) choose(n - 1);
      else if (e.key === 'Enter') { e.preventDefault(); submit(); }
    };
  }
  function over() {
    const best = /** @type {number} */ (get('best:' + scope, 0));
    const record = score > best;
    if (record) put('best:' + scope, score);
    P.addXp(score / 10);
    head('Endless practice &middot; ' + esc(scopeName), 'App courses');
    tabs();
    term();
    U.ed.innerHTML = '<div class="md center"><p class="kind">' + (record ? 'New high score' : 'Run over') + '</p><div class="big">' + score + '</div><p class="kind">' +
      count + ' questions &middot; best ' + Math.max(best, score) + ' &middot; +' + Math.round(score / 10) + ' XP</p></div>';
    side('Run over', '<p>' + (record ? 'A new personal best.' : 'Your best is ' + best + '.') + '</p>',
      linkBtn('#', 'Courses', true) + '<span class="grow"></span><button class="btn" type="button" data-a="again">Play again</button>');
    U.sideF.onclick = (e) => { if (/** @type {HTMLElement} */ (e.target).dataset && /** @type {HTMLElement} */ (e.target).dataset.a === 'again') endlessView(scope); };
    status('', 'Final score ' + score + ' &middot; Enter to play again');
    keys.handler = (e) => { if (e.key === 'Enter') endlessView(scope); };
  }
  question();
}
