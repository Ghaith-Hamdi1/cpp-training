import { $, $$ } from '../core/dom.js';
import { esc, fmt, clean, dedent, mdLite } from '../core/format.js';
import { highlight, godboltUrl } from '../core/highlight.js';
import { shuffle } from '../core/random.js';
import { store, unoff } from '../core/store.js';
import { TOPICS, topicOf, loadScript } from '../core/registry.js';

export function renderCodeBlocks() {
  $$('script[type="text/x-cpp"],script[type="text/x-out"]').forEach((s) => {
    const isOut = s.type === 'text/x-out';
    const txt = clean(s.textContent);
    const fig = document.createElement('figure');
    fig.className = 'code' + (isOut ? ' out' : '');
    const title = s.getAttribute('data-title');
    fig.innerHTML = (title || isOut ? '<figcaption>' + (title ? esc(title) : '') + '</figcaption>' : '') +
      '<pre><code>' + (isOut ? esc(txt) : highlight(txt)) + '</code></pre>' +
      (isOut ? '' : '<a class="run" target="_blank" rel="noopener" href="' + esc(godboltUrl(txt)) + '">' + (/main\s*\(/.test(txt) ? 'Run' : 'Try') + ' &#8599;</a>' +
        '<button class="copy" type="button">Copy</button>');
    const btn = $('.copy', fig);
    if (btn) {
      btn.addEventListener('click', () => {
        try {
          navigator.clipboard.writeText(txt).then(() => { btn.textContent = 'Copied'; setTimeout(() => { btn.textContent = 'Copy'; }, 1200); });
        } catch (e) { btn.textContent = 'Select + Ctrl+C'; }
      });
    }
    s.replaceWith(fig);
  });
}
