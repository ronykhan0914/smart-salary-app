/* Smart Salary Android final compatibility hook.
 * The original index.html contains the full PNG export implementation:
 * html2canvas with sanitized SVG fallback and NativeBackup Downloads/Gallery.
 * Do not replace it here; keeping one authoritative function avoids competing
 * exporters and preserves the app's existing office payslip rendering.
 * Startup UI and startApp entry flow are intentionally untouched.
 */
(function () {
  'use strict';
  if (typeof window.savePayslipPng !== 'function') {
    console.error('Smart Salary PNG exporter is missing from the bundled app page.');
  }
})();
