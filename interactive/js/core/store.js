/** Progress storage: localStorage under the cpptrain: prefix, JSON values, keys given without the prefix. */
export const store = {
  get(k, d) { try { const v = localStorage.getItem('cpptrain:' + k); return v == null ? d : JSON.parse(v); } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem('cpptrain:' + k, JSON.stringify(v)); } catch (e) { /* storage unavailable */ } },
  remove(k) { try { localStorage.removeItem('cpptrain:' + k); } catch (e) { /* storage unavailable */ } }
};
