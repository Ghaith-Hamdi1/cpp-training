/** Progress storage: localStorage under the cpptrain: prefix, JSON values, keys given without the prefix. */
export const store = {
  get(k, d) { try { const v = localStorage.getItem('cpptrain:' + k); return v == null ? d : JSON.parse(v); } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem('cpptrain:' + k, JSON.stringify(v)); } catch (e) { /* storage unavailable */ } },
  remove(k) { try { localStorage.removeItem('cpptrain:' + k); } catch (e) { /* storage unavailable */ } }
};
/* the study checklist remembers boxes the user unticked on purpose; finishing the lesson section or the quiz again overrides that */
export const unoff = (k) => { const o = store.get('checklist-off', []); const i = o.indexOf(k); if (i >= 0) { o.splice(i, 1); store.set('checklist-off', o); } };
