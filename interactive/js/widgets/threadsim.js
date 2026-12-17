import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';

/* ---------------- thread interleaving simulator ---------------- */
export function threadsim(sel, cfg) {
  const root = typeof sel === 'string' ? $(sel) : sel;
  root.className = 'widget threadsim';

  function parse(line) {
    let m;
    if (/^r\s*=\s*r\s*\+\s*1$/.test(line)) return { k: 'inc' };
    if ((m = /^r\s*=\s*(\w+)$/.exec(line))) return { k: 'load', v: m[1] };
    if ((m = /^(\w+)\s*=\s*r$/.exec(line))) return { k: 'store', v: m[1] };
    if ((m = /^(\w+)\.fetch_add\(1\)$/.exec(line))) return { k: 'fadd', v: m[1] };
    if ((m = /^(\w+)\.lock\(\)$/.exec(line))) return { k: 'lock', m: m[1] };
    if ((m = /^(\w+)\.unlock\(\)$/.exec(line))) return { k: 'unlock', m: m[1] };
    throw new Error('threadsim: cannot parse "' + line + '"');
  }
  const fresh = () => ({
    vars: Object.assign({}, cfg.vars),
    owner: {},
    last: '',
    th: cfg.threads.map((t) => ({ pc: 0, r: 0, src: t.prog, ops: t.prog.map(parse) }))
  });
  const blockedOn = (S, i) => {
    const t = S.th[i];
    if (t.pc >= t.ops.length) return null;
    const o = t.ops[t.pc];
    return o.k === 'lock' && S.owner[o.m] !== undefined ? o.m : null;
  };
  const can = (S, i) => S.th[i].pc < S.th[i].ops.length && blockedOn(S, i) === null;
  const finished = (S) => S.th.every((t) => t.pc >= t.ops.length);
  const stuck = (S) => !finished(S) && S.th.every((_, i) => !can(S, i));

  function exec(S, i) {
    const t = S.th[i];
    const o = t.ops[t.pc];
    let m = cfg.threads[i].name + ': ';
    if (o.k === 'load') { t.r = S.vars[o.v]; m += 'r = ' + o.v + ' (r is now ' + t.r + ')'; }
    else if (o.k === 'inc') { t.r += 1; m += 'r = r + 1 (r is now ' + t.r + ')'; }
    else if (o.k === 'store') { S.vars[o.v] = t.r; m += o.v + ' = r (' + o.v + ' is now ' + t.r + ')'; }
    else if (o.k === 'fadd') { S.vars[o.v] += 1; m += o.v + '.fetch_add(1) in ONE indivisible step (' + o.v + ' is now ' + S.vars[o.v] + ')'; }
    else if (o.k === 'lock') { S.owner[o.m] = i; m += o.m + '.lock() acquired'; }
    else if (o.k === 'unlock') { delete S.owner[o.m]; m += o.m + '.unlock() released'; }
    t.pc++;
    S.last = m;
  }
  function runRandom() {
    const s = fresh();
    for (let g = 0; g < 2000; g++) {
      const ready = s.th.map((_, i) => i).filter((i) => can(s, i));
      if (!ready.length) break;
      exec(s, ready[Math.floor(Math.random() * ready.length)]);
    }
    return s;
  }

  let S = fresh();
  let hist = null;

  function render() {
    const cols = S.th.map((t, i) => {
      const b = blockedOn(S, i);
      const ops = t.src.map((l, k) => {
        const cls = k < t.pc ? 'fin' : k === t.pc ? (b ? 'blocked' : 'next') : '';
        return '<div class="ts-op ' + cls + '">' + esc(l) + '</div>';
      }).join('');
      const ended = t.pc >= t.ops.length;
      return '<div class="ts-col"><h5><span>' + esc(cfg.threads[i].name) + '</span><span class="reg">r = ' + t.r + '</span></h5>' + ops +
        '<div style="margin-top:8px"><button class="btn sm" data-a="step" data-i="' + i + '" type="button"' + (can(S, i) ? '' : ' disabled') + '>Step ' + esc(cfg.threads[i].name) + '</button>' +
        (b ? ' <span class="reg">waiting for ' + esc(b) + '</span>' : ended ? ' <span class="reg">finished</span>' : '') + '</div></div>';
    }).join('');
    const vars = Object.keys(S.vars).map((k) => '<div class="cell' + (k === cfg.show ? ' chg' : '') + '"><div class="nm">shared ' + esc(k) + '</div><div class="vl">' + S.vars[k] + '</div></div>').join('');
    const muts = (cfg.mutexes || []).map((m) => '<div class="cell' + (S.owner[m] !== undefined ? ' dead' : '') + '"><div class="nm">mutex ' + esc(m) + '</div><div class="vl">' +
      (S.owner[m] !== undefined ? 'held by ' + esc(cfg.threads[S.owner[m]].name) : 'free') + '</div></div>').join('');
    let msg = S.last || cfg.help || 'Pick a thread and press its Step button to run one instruction.';
    let cls = '';
    if (stuck(S)) { msg = 'DEADLOCK: every unfinished thread is waiting for a mutex another thread holds. Nothing can ever run again.'; cls = ' bad'; }
    else if (finished(S)) {
      const v = S.vars[cfg.show];
      const ok = cfg.expect === undefined || v === cfg.expect;
      msg = 'All threads finished. ' + cfg.show + ' = ' + v + (cfg.expect === undefined ? '' : ok ? ' (correct)' : ' (expected ' + cfg.expect + ': an update was lost)');
      cls = ok ? ' good' : ' bad';
    }
    let h = '';
    if (hist) {
      const keys = Object.keys(hist.c).sort((a, b) => (a === 'deadlock') - (b === 'deadlock') || (+a) - (+b));
      h = '<div class="hist"><div>' + hist.n + ' random schedules:</div>' + keys.map((k) => {
        const pct = (hist.c[k] / hist.n) * 100;
        const c = k === 'deadlock' ? 'dl' : (cfg.expect !== undefined && +k === cfg.expect ? 'ok' : '');
        return '<div class="row"><span>' + esc(cfg.show) + ' = ' + esc(k) + '</span><span class="bar ' + c + '" style="width:' + Math.max(pct, 0.5) + '%"></span><span>' + pct.toFixed(0) + '%</span></div>';
      }).join('') + '</div>';
    }
    root.innerHTML = '<div class="w-head"><span class="tag">Simulator</span>' + esc(cfg.title || 'Thread interleaving') + '</div><div class="w-body"><div class="ts-cols">' + cols + '</div>' +
      '<div class="ts-state">' + vars + muts + '</div><div class="ts-msg' + cls + '" role="status">' + esc(msg) + '</div>' + h + '</div>' +
      '<div class="w-foot"><button class="btn sm ghost" data-a="reset" type="button">Reset</button><button class="btn sm ghost" data-a="run1" type="button">Finish randomly</button>' +
      '<button class="btn sm" data-a="run500" type="button">Run 500 random schedules</button><span class="info">The scheduler may switch threads between any two instructions.</span></div>';
  }
  root.addEventListener('click', (e) => {
    const b = e.target.closest('button[data-a]');
    if (!b) return;
    const a = b.dataset.a;
    if (a === 'step') exec(S, +b.dataset.i);
    else if (a === 'reset') { S = fresh(); hist = null; }
    else if (a === 'run1') { const done = runRandom(); S = done; }
    else if (a === 'run500') {
      const c = {};
      for (let k = 0; k < 500; k++) { const r = runRandom(); const key = stuck(r) ? 'deadlock' : String(r.vars[cfg.show]); c[key] = (c[key] || 0) + 1; }
      hist = { n: 500, c };
    }
    render();
    /* render() rebuilds the DOM; put keyboard focus back on the equivalent control */
    const again = a === 'step' ? $('button[data-a="step"][data-i="' + b.dataset.i + '"]', root) : $('button[data-a="' + a + '"]', root);
    if (again && !again.disabled) again.focus();
  });
  render();
}
