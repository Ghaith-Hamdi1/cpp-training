import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';

/* ---------------- search across all lessons ---------------- */
let searchDlg;
let searchFailed = false;
let loadIndex = () => {};
export function openSearch() {
  if (!searchDlg) {
    searchDlg = document.createElement('dialog');
    searchDlg.className = 'search';
    searchDlg.setAttribute('aria-label', 'Search the lessons');
    searchDlg.innerHTML = '<input type="search" placeholder="Search all lessons (e.g. mutex, rule of five)" aria-label="Search terms" autocomplete="off">' +
      '<div class="results" role="status" aria-live="polite"></div>';
    document.body.appendChild(searchDlg);
    searchDlg.addEventListener('click', (e) => { if (e.target === searchDlg) searchDlg.close(); });
    const input = $('input', searchDlg);
    const box = $('.results', searchDlg);
    const run = () => {
      const terms = input.value.toLowerCase().split(/\s+/).filter(Boolean);
      if (!terms.length) { box.textContent = ''; return; }
      if (!CT.searchIndex) { box.textContent = searchFailed ? 'The search index could not be loaded. Check your connection, then close and reopen search to retry.' : 'Loading the index...'; return; }
      const hits = [];
      CT.searchIndex.forEach((e) => {
        const hl = e.h.toLowerCase();
        const xl = e.x.toLowerCase();
        let score = 0;
        for (const t of terms) {
          const inH = hl.indexOf(t) >= 0;
          const n = xl.split(t).length - 1;
          if (!inH && !n) return;
          score += (inH ? 20 : 0) + Math.min(n, 10);
        }
        hits.push({ e, score, i: xl.indexOf(terms[0]) });
      });
      hits.sort((a, b) => b.score - a.score);
      box.innerHTML = hits.length ? hits.slice(0, 12).map((h) => {
        const x = h.e.x;
        const at = Math.max(0, h.i - 50);
        const snip = (at ? '...' : '') + x.slice(at, at + 130) + '...';
        return '<a href="' + h.e.f + '#' + h.e.id + '"><b>' + esc(h.e.h) + '</b><span>' + esc(h.e.n) + '</span><small>' + esc(snip) + '</small></a>';
      }).join('') : 'No matches.';
    };
    input.addEventListener('input', run);
    loadIndex = () => {
      if (CT.searchIndex) return;
      searchFailed = false;
      const sc = document.createElement('script');
      sc.src = 'assets/data/search-index.js';
      sc.onload = run;
      sc.onerror = () => { sc.remove(); searchFailed = true; run(); };   // offline with nothing cached
      document.head.appendChild(sc);
    };
    loadIndex();
  } else if (searchFailed) {
    loadIndex();                          // reopening after a failure retries the download
    $('input', searchDlg).dispatchEvent(new Event('input'));
  }
  if (!searchDlg.open) searchDlg.showModal();
  $('input', searchDlg).focus();
  $('input', searchDlg).select();
}
