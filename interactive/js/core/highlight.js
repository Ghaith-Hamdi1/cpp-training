import { esc } from './format.js';

/** C++ syntax highlighting into <span class="tk-…"> tokens, and Compiler Explorer links. */
const KW = new Set(('alignas alignof and break case catch class const consteval constexpr constinit const_cast continue co_await co_return co_yield ' +
  'decltype default delete do dynamic_cast else enum explicit export extern false final for friend goto if inline mutable namespace new noexcept not ' +
  'nullptr operator or override private protected public register reinterpret_cast requires return sizeof static static_assert static_cast struct switch ' +
  'template this thread_local throw true try typedef typeid typename union using virtual volatile while concept').split(' '));
const BT = new Set('auto bool char char8_t char16_t char32_t double float int long short signed unsigned void wchar_t'.split(' '));
const TY = new Set(('size_t ptrdiff_t string string_view vector map unordered_map set unordered_set multimap multiset array deque list forward_list pair tuple optional variant any ' +
  'unique_ptr shared_ptr weak_ptr thread jthread mutex recursive_mutex shared_mutex atomic future promise packaged_task condition_variable lock_guard unique_lock scoped_lock ' +
  'function ostream istream cout cin cerr endl move forward ref size_type int8_t int16_t int32_t int64_t uint8_t uint16_t uint32_t uint64_t std queue stack priority_queue ' +
  'initializer_list exception runtime_error logic_error invalid_argument out_of_range chrono duration').split(' '));
const RE = /(\/\/[^\n]*|\/\*[\s\S]*?\*\/)|(#[ \t]*\w+[^\n]*)|("(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])+')|(\b0[xX][0-9a-fA-F']+\b|\b\d[\d']*(?:\.\d+)?(?:[eE][+-]?\d+)?[fFuUlL]*\b)|([A-Za-z_]\w*)/g;

export function highlight(src) {
  let out = '';
  let last = 0;
  let m;
  RE.lastIndex = 0;
  while ((m = RE.exec(src))) {
    out += esc(src.slice(last, m.index));
    last = RE.lastIndex;
    const t = m[0];
    let cls = '';
    if (m[1]) cls = 'cm';
    else if (m[2]) cls = 'pp';
    else if (m[3]) cls = 'st';
    else if (m[4]) cls = 'nu';
    else if (m[5]) cls = KW.has(t) ? 'kw' : BT.has(t) ? 'ty' : TY.has(t) ? 'ty2' : '';
    out += cls ? '<span class="tk-' + cls + '">' + esc(t) + '</span>' : esc(t);
  }
  return out + esc(src.slice(last));
}

/* Compiler Explorer link: runs the snippet when it has main(), otherwise just compiles it. */
export function godboltUrl(src) {
  const opts = '-std=c++20 -O1 -pthread';
  const hasMain = /\bmain\s*\(/.test(src);
  const state = { sessions: [{ id: 1, language: 'c++', source: src,
    compilers: [{ id: 'g132', options: opts }],
    executors: hasMain ? [{ compiler: { id: 'g132', options: opts }, stdin: '', stdout: true, wrap: true }] : [] }] };
  return 'https://godbolt.org/clientstate/' + encodeURIComponent(btoa(unescape(encodeURIComponent(JSON.stringify(state)))));
}
