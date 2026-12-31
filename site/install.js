/* the top of the page is the FM-1's update screen: the display counts, sixteen keys fill, the tubes warm up; then the light goes to step 2 */
(() => {
  const $ = i => document.getElementById(i), bar = $("bar"), st = $("status"), al = $("alert"), set = steps($("strip")); let was = "", sweep = -1;
  const show = () => {
    const done = /^Done/.test(st.textContent), v = done ? 100 : Math.floor(bar.value), bad = !!al.textContent, busy = v > 0 && !done, wait = !busy && !done && !bad;
    const a = bad ? "STOPPED" : done ? "DONE" : busy ? "UPDATING" : "READY", b = done ? "100%" : v > 0 ? v + "%" : bad ? "SEE BELOW" : "CONNECT FM-1", k = a + b;
    const other = done && !/original firmware/.test(st.textContent); $("other").hidden = !other; $("appkey").classList.toggle("on", other); $("go").classList.toggle("on", !done && !$("go").disabled);
    if (k !== was) { was = k; lcd($("lcd"), [a, b], 13); $("tubes").style.setProperty("--heat", v / 100); }
    if (wait) sweep = (sweep + 1) % 16; set(Math.floor(v * 16 / 100), wait && !matchMedia("(prefers-reduced-motion: reduce)").matches ? sweep : -1);
  };
  show(); setInterval(show, 200);
})();
