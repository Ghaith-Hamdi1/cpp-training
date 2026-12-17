// The browser the site's modules expect, as little of it as they use: window (= globalThis), localStorage, and
// <script> loading that runs files from interactive/. Import this first in every test file: static imports run in
// order, so the lesson registry (assets/data/lessons.js) is there before a site module reads it.
import { readFileSync } from 'node:fs';
import { join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import vm from 'node:vm';

process.env.TZ = 'UTC';                                  // day numbers as in the app's tests (Days(UTC))

export const site = resolve(fileURLToPath(new URL('../../interactive', import.meta.url)));

/** localStorage: items are own properties (so Object.keys(localStorage) lists them, as in a browser). */
class MemoryStorage {
  getItem(k) { return Object.prototype.hasOwnProperty.call(this, k) ? this[k] : null; }
  setItem(k, v) { this[k] = String(v); }
  removeItem(k) { delete this[k]; }
  clear() { Object.keys(this).forEach((k) => delete this[k]); }
  key(i) { return Object.keys(this)[i] ?? null; }
  get length() { return Object.keys(this).length; }
}

globalThis.window = globalThis;
globalThis.localStorage = new MemoryStorage();

/** Runs a classic script of the site (path relative to interactive/) in the global scope, as a <script> tag would. */
export function runScript(path) {
  vm.runInThisContext(readFileSync(join(site, path.split('?')[0]), 'utf8'), { filename: path });
}

// <script src> as core/registry.js loadScript() makes it: runs the file, then onload (or onerror if it is missing)
globalThis.document = {
  createElement: () => ({}),
  head: {
    appendChild(s) {
      setTimeout(() => {
        try { runScript(s.src); } catch (e) { if (s.onerror) s.onerror(e); return; }
        if (s.onload) s.onload();
      });
    },
  },
};

runScript('assets/data/lessons.js');
runScript('assets/data/app/index.js');

/** Clears every saved key, between tests. */
export const resetStorage = () => localStorage.clear();

/** A timestamp on day `day` (days since 1970) at noon UTC, like the app tests' NOW. */
export const DAY = 864e5;
export const at = (day, ms = 0) => day * DAY + 12 * 3600e3 + ms;
