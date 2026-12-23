/* Detect constrained mobile devices before first paint. */
(function () {
  try {
    var root = document.documentElement;
    var ua = navigator.userAgent || "";
    var mobile = /Android|iPhone|iPad|iPod/i.test(ua);
    var nativeAndroid = /Android/i.test(ua) &&
      ((window.Capacitor && window.Capacitor.isNativePlatform && window.Capacitor.isNativePlatform()) || /; wv\)/i.test(ua));
    var ram = Number(navigator.deviceMemory) || 0;
    var cores = Number(navigator.hardwareConcurrency) || 0;
    var connection = navigator.connection || navigator.mozConnection || navigator.webkitConnection || {};
    var constrained = (ram > 0 && ram <= 4) || (cores > 0 && cores <= 4) ||
      (mobile && ram === 0 && cores === 0) || connection.saveData === true ||
      /^(slow-2g|2g)$/.test(connection.effectiveType || "");
    if ((mobile || nativeAndroid) && constrained) root.classList.add("ss-performance-lite");
    if (window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
      root.classList.add("ss-performance-lite", "ss-reduced-motion");
    }
  } catch (_) {}
})();
