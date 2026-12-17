/* The data scripts in assets/data/ (classic scripts, also read by the Node tools) hang their tables on window.CT. */
interface Window { CT: any }
declare var CT: any;
