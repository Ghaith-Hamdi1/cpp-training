// The shared helpers: escaping, inline markup, dedent, the mini Markdown and the C++ highlighter.
import './env.mjs';
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { esc, fmt, dedent, clean, mdLite } from '../../interactive/js/core/format.js';
import { highlight, godboltUrl } from '../../interactive/js/core/highlight.js';
import { shuffle } from '../../interactive/js/core/random.js';

test('esc escapes the HTML specials and leaves the rest', () => {
  assert.equal(esc('<a href="x">&</a>'), '&lt;a href=&quot;x&quot;&gt;&amp;&lt;/a&gt;');
  assert.equal(esc("it's"), "it's");
  assert.equal(esc(42), '42');
});

test('fmt turns `code` and **bold** into tags, after escaping', () => {
  assert.equal(fmt('Use `std::vector<int>` **always**'), 'Use <code>std::vector&lt;int&gt;</code> <b>always</b>');
});

test('dedent removes the common indent, blank lines aside', () => {
  assert.equal(dedent('    int a;\n\n      int b;'), 'int a;\n\n  int b;');
  assert.equal(dedent('x\n  y'), 'x\n  y');
  assert.equal(clean('\n    int a;\n    return a;   \n\n'), 'int a;\nreturn a;');
});

test('mdLite: paragraphs, lists, quotes, code, links', () => {
  const h = mdLite('First *line*\ncontinued.\n\n- one\n- `two`\n\n> quoted\n\n```\nint x = 1;\n```\n[site](https://example.com)');
  assert.match(h, /<p>First <i>line<\/i> continued\.<\/p>/);
  assert.match(h, /<ul><li>one<\/li><li><code>two<\/code><\/li><\/ul>/);
  assert.match(h, /<blockquote><p>quoted<\/p><\/blockquote>/);
  assert.match(h, /<figure class="code"><pre><code><span class="tk-ty">int<\/span> x = <span class="tk-nu">1<\/span>;<\/code><\/pre><\/figure>/);
  assert.match(h, /<a href="https:\/\/example.com" target="_blank" rel="noopener">site<\/a>/);
  assert.doesNotMatch(mdLite('[x](javascript:alert(1))'), /<a /, 'only http(s) links');
});

test('highlight marks each token kind and escapes the code', () => {
  const h = highlight('#include <vector>\n// note\nconst std::string s = "a<b"; return 0x1F;');
  assert.match(h, /<span class="tk-pp">#include &lt;vector&gt;<\/span>/);
  assert.match(h, /<span class="tk-cm">\/\/ note<\/span>/);
  assert.match(h, /<span class="tk-kw">const<\/span> <span class="tk-ty2">std<\/span>::<span class="tk-ty2">string<\/span>/);
  assert.match(h, /<span class="tk-st">&quot;a&lt;b&quot;<\/span>/);
  assert.match(h, /<span class="tk-kw">return<\/span> <span class="tk-nu">0x1F<\/span>/);
  assert.equal(highlight('a < b && c'), 'a &lt; b &amp;&amp; c');
});

test('highlight keeps the text: stripping the tags gives the source back', () => {
  const src = 'template <typename T>\nauto f(T&& t) -> decltype(auto) { /* "x" */ return std::forward<T>(t); }\nchar c = \'\\n\';';
  const back = highlight(src).replace(/<[^>]+>/g, '').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&amp;/g, '&');
  assert.equal(back, src);
});

test('godboltUrl runs a program with main() and only compiles one without', () => {
  const state = (u) => JSON.parse(decodeURIComponent(escape(atob(decodeURIComponent(u.split('/clientstate/')[1])))));
  const run = state(godboltUrl('int main() { return 0; }'));
  assert.equal(run.sessions[0].executors.length, 1);
  assert.equal(run.sessions[0].compilers[0].id, 'g132');
  assert.equal(state(godboltUrl('int f();')).sessions[0].executors.length, 0);
  assert.equal(state(godboltUrl('// é')).sessions[0].source, '// é', 'non-ASCII survives');
});

test('no control characters in the site modules (a regex \\b once became a backspace, so main() was never seen)', async () => {
  const { readdirSync, readFileSync } = await import('node:fs');
  const dir = new URL('../../interactive/js/', import.meta.url);
  for (const f of readdirSync(dir, { recursive: true }).filter((n) => String(n).endsWith('.js'))) {
    assert.doesNotMatch(readFileSync(new URL(String(f).replace(/\\/g, '/'), dir), 'utf8'), /[\x00-\x08\x0b\x0c\x0e-\x1f]/, String(f));
  }
});

test('shuffle keeps every element', () => {
  const a = Array.from({ length: 50 }, (_, i) => i);
  assert.deepEqual(shuffle(a.slice()).sort((x, y) => x - y), a);
});
