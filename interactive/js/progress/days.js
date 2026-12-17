/** Calendar days in the browser's time zone, numbered as the app numbers them (domain/Progress.kt, Days). */
export const DAY = 864e5;
/** @param {number} t a time in ms */
export const dayOf = (t) => Math.floor((t - new Date(t).getTimezoneOffset() * 6e4) / DAY);
export const today = () => dayOf(Date.now());
