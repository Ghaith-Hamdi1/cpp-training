/** The lesson registry (assets/data/lessons.js, a classic script that runs first) with each lesson's display number. */
export const TOPICS = window.CT.lessons.map((t, i) => Object.assign({ n: i + 1 }, t));

export function topicOf(id) { return TOPICS.find((t) => t.id === id); }

export function loadScript(src) {
  return new Promise((resolve, reject) => {
    const s = document.createElement('script');
    s.src = src; s.onload = resolve; s.onerror = () => reject(new Error('could not load ' + src));
    document.head.appendChild(s);
  });
}
