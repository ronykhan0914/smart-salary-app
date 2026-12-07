/* Smart Salary Diagnostic Recorder — privacy-conscious client-side diagnostics.
 * Stores technical errors locally on this device. No automatic upload or account-data capture.
 */
(function () {
  'use strict';
  if (window.__SS_DIAGNOSTICS__) return;
  window.__SS_DIAGNOSTICS__ = true;

  var KEY = 'ss_diagnostic_events_v1';
  var SESSION_KEY = 'ss_diagnostic_session_v1';
  var MAX_EVENTS = 120;
  var MAX_TEXT = 1200;
  var startedAt = new Date().toISOString();
  var panel = null;
  var tapCount = 0;
  var tapTimer = null;

  function scrub(value) {
    var text = String(value == null ? '' : value);
    text = text.replace(/[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}/gi, '[email]');
    text = text.replace(/(?:\+?88)?01[3-9]\d{8}\b/g, '[phone]');
    text = text.replace(/\bBearer\s+[A-Za-z0-9._~+/-]+=*/gi, 'Bearer [redacted]');
    text = text.replace(/\beyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{5,}\b/g, '[token]');
    text = text.replace(/(password|passwd|token|authorization|secret)\s*[:=]\s*[^,\s}]+/gi, '$1=[redacted]');
    if (text.length > MAX_TEXT) text = text.slice(0, MAX_TEXT) + '…';
    return text;
  }

  function readEvents() {
    try {
      var value = JSON.parse(localStorage.getItem(KEY) || '[]');
      return Array.isArray(value) ? value : [];
    } catch (_) { return []; }
  }

  function record(type, detail) {
    try {
      var events = readEvents();
      events.push({
        at: new Date().toISOString(),
        type: scrub(type),
        detail: scrub(detail)
      });
      localStorage.setItem(KEY, JSON.stringify(events.slice(-MAX_EVENTS)));
    } catch (_) {
      // Diagnostic storage must never interrupt the app.
    }
  }

  function safePath() {
    return (location.pathname || '/').slice(0, 160);
  }

  function environment() {
    var nav = performance.getEntriesByType ? performance.getEntriesByType('navigation')[0] : null;
    var memory = performance.memory || null;
    var cap = window.Capacitor || null;
    return {
      app: 'Smart Salary',
      appVersion: (document.querySelector('meta[name="app-version"]') || {}).content || 'unknown',
      releaseTag: (document.querySelector('meta[name="app-release-tag"]') || {}).content || 'unknown',
      capturedAt: new Date().toISOString(),
      sessionStartedAt: startedAt,
      platform: cap && typeof cap.getPlatform === 'function' ? cap.getPlatform() : 'web',
      userAgent: navigator.userAgent || 'unknown',
      language: navigator.language || 'unknown',
      online: navigator.onLine,
      deviceMemoryGB: navigator.deviceMemory || 'not exposed by WebView',
      screen: { width: screen.width, height: screen.height, pixelRatio: window.devicePixelRatio || 1 },
      viewport: { width: innerWidth, height: innerHeight },
      currentPage: safePath(),
      visibility: document.visibilityState,
      connection: navigator.connection ? {
        effectiveType: navigator.connection.effectiveType || null,
        downlink: navigator.connection.downlink || null,
        rtt: navigator.connection.rtt || null
      } : 'not exposed',
      jsHeap: memory ? {
        usedMB: Math.round(memory.usedJSHeapSize / 1048576),
        totalMB: Math.round(memory.totalJSHeapSize / 1048576),
        limitMB: Math.round(memory.jsHeapSizeLimit / 1048576)
      } : 'not exposed by WebView',
      pageTiming: nav ? {
        domContentLoadedMs: Math.round(nav.domContentLoadedEventEnd),
        loadEventMs: Math.round(nav.loadEventEnd),
        transferSize: nav.transferSize || null
      } : null
    };
  }

  function makeReport() {
    return {
      reportType: 'Smart Salary local diagnostic report',
      note: 'Technical diagnostics only. An unclean session end is an indicator, not proof or a native crash stack trace.',
      environment: environment(),
      events: readEvents()
    };
  }

  function renderPanel() {
    if (panel) {
      panel.style.display = 'flex';
      refreshText();
      return;
    }
    panel = document.createElement('section');
    panel.id = 'ssDiagnosticPanel';
    panel.setAttribute('role', 'dialog');
    panel.setAttribute('aria-label', 'অ্যাপ ডায়াগনস্টিক রিপোর্ট');
    panel.style.cssText = 'position:fixed;inset:0;z-index:2147483647;background:rgba(0,0,0,.82);display:flex;align-items:center;justify-content:center;padding:12px;font:14px system-ui,sans-serif;color:#eafff2;';
    panel.innerHTML = '<div style="width:min(680px,100%);max-height:92dvh;display:flex;flex-direction:column;gap:10px;background:#0c2119;border:1px solid #4db58a;border-radius:18px;padding:14px;box-shadow:0 16px 60px #000;">' +
      '<div style="display:flex;align-items:center;justify-content:space-between;gap:8px;"><strong style="font-size:17px;">Smart Salary — Diagnostic</strong><button id="ssDiagClose" type="button" style="border:1px solid #4db58a;border-radius:10px;background:transparent;color:#eafff2;padding:7px 12px;">বন্ধ</button></div>' +
      '<p style="font-size:12px;line-height:1.5;color:#b7d5c1;">রিপোর্টটি এই ফোনেই সংরক্ষিত। কোনো তথ্য স্বয়ংক্রিয়ভাবে সার্ভারে পাঠানো হয় না। রিপোর্টে Android-এর Native crash stack trace নাও থাকতে পারে।</p>' +
      '<textarea id="ssDiagReport" readonly spellcheck="false" style="width:100%;min-height:38vh;flex:1;resize:vertical;background:#06130f;color:#d9fbe8;border:1px solid #39785f;border-radius:10px;padding:10px;font:11px/1.45 monospace;"></textarea>' +
      '<div style="display:flex;flex-wrap:wrap;gap:8px;"><button id="ssDiagRefresh" type="button" style="flex:1;padding:10px;border:0;border-radius:10px;background:#1d7652;color:white;">রিপোর্ট রিফ্রেশ</button><button id="ssDiagCopy" type="button" style="flex:1;padding:10px;border:0;border-radius:10px;background:#1d7652;color:white;">কপি করুন</button><button id="ssDiagDownload" type="button" style="flex:1;padding:10px;border:0;border-radius:10px;background:#1d7652;color:white;">JSON সেভ</button><button id="ssDiagClear" type="button" style="padding:10px;border:1px solid #b7d5c1;border-radius:10px;background:transparent;color:#eafff2;">লগ মুছুন</button></div>' +
      '<div id="ssDiagStatus" aria-live="polite" style="font-size:12px;color:#b7d5c1;"></div></div>';
    document.body.appendChild(panel);
    panel.querySelector('#ssDiagClose').addEventListener('click', function () { panel.style.display = 'none'; });
    panel.querySelector('#ssDiagRefresh').addEventListener('click', refreshText);
    panel.querySelector('#ssDiagCopy').addEventListener('click', copyReport);
    panel.querySelector('#ssDiagDownload').addEventListener('click', downloadReport);
    panel.querySelector('#ssDiagClear').addEventListener('click', function () {
      try { localStorage.removeItem(KEY); } catch (_) {}
      record('diagnostic-log-cleared', 'User cleared the local diagnostic event log');
      refreshText();
      setStatus('লগ পরিষ্কার হয়েছে।');
    });
    refreshText();
  }

  function refreshText() {
    if (!panel) return;
    var field = panel.querySelector('#ssDiagReport');
    if (field) field.value = JSON.stringify(makeReport(), null, 2);
  }

  function setStatus(message) {
    if (panel) panel.querySelector('#ssDiagStatus').textContent = message;
  }

  function copyReport() {
    var text = JSON.stringify(makeReport(), null, 2);
    var field = panel.querySelector('#ssDiagReport');
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(function () {
        setStatus('রিপোর্ট কপি হয়েছে।');
      }).catch(function () {
        field.focus(); field.select(); setStatus('রিপোর্ট নির্বাচন করা হয়েছে—Copy চাপুন।');
      });
    } else {
      field.focus(); field.select(); setStatus('রিপোর্ট নির্বাচন করা হয়েছে—Copy চাপুন।');
    }
  }

  function downloadReport() {
    try {
      var blob = new Blob([JSON.stringify(makeReport(), null, 2)], { type: 'application/json' });
      var url = URL.createObjectURL(blob);
      var a = document.createElement('a');
      a.href = url;
      a.download = 'smart-salary-diagnostic-' + new Date().toISOString().replace(/[:.]/g, '-') + '.json';
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(function () { URL.revokeObjectURL(url); }, 1500);
      setStatus('JSON রিপোর্ট সেভের অনুরোধ পাঠানো হয়েছে।');
    } catch (error) {
      setStatus('ফাইল সেভ হয়নি: ' + scrub(error && error.message));
    }
  }

  function attachTrigger() {
    var ids = ['appVersionCorner', 'splashVersion'];
    ids.forEach(function (id) {
      var el = document.getElementById(id);
      if (!el || el.dataset.ssDiagTrigger) return;
      el.dataset.ssDiagTrigger = '1';
      el.addEventListener('click', function () {
        tapCount += 1;
        clearTimeout(tapTimer);
        tapTimer = setTimeout(function () { tapCount = 0; }, 2200);
        if (tapCount >= 7) {
          tapCount = 0;
          record('diagnostic-panel-opened', 'Opened by version badge tap sequence');
          renderPanel();
        }
      });
    });
  }

  window.addEventListener('error', function (event) {
    if (event && event.target && event.target !== window) {
      var target = event.target;
      record('resource-load-error', (target.tagName || 'resource') + ' failed; page=' + safePath());
      return;
    }
    record('javascript-error', (event && event.message || 'Unknown error') +
      ' at ' + (event && event.filename ? event.filename.split('?')[0].split('/').pop() : 'unknown-file') +
      ':' + (event && event.lineno || 0) + ':' + (event && event.colno || 0));
  }, true);

  window.addEventListener('unhandledrejection', function (event) {
    var reason = event && event.reason;
    record('unhandled-promise-rejection', reason && (reason.stack || reason.message) || reason || 'Unknown rejection');
  });

  window.addEventListener('hashchange', function () { record('navigation', 'hash changed; page=' + safePath()); });
  document.addEventListener('visibilitychange', function () { record('visibility', document.visibilityState); });
  window.addEventListener('pagehide', function () {
    try {
      var session = JSON.parse(localStorage.getItem(SESSION_KEY) || '{}');
      session.cleanExit = true;
      session.endedAt = new Date().toISOString();
      localStorage.setItem(SESSION_KEY, JSON.stringify(session));
    } catch (_) {}
  });

  try {
    var previous = JSON.parse(localStorage.getItem(SESSION_KEY) || 'null');
    if (previous && previous.cleanExit === false) {
      record('previous-session-ended-uncleanly', 'Last session started at ' + (previous.startedAt || 'unknown') + ' without a recorded pagehide event. This does not prove a native crash.');
    }
    localStorage.setItem(SESSION_KEY, JSON.stringify({ startedAt: startedAt, cleanExit: false }));
  } catch (_) {}

  record('diagnostics-started', 'Recorder initialized; page=' + safePath());
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', attachTrigger, { once: true });
  } else {
    attachTrigger();
  }
  if (new URLSearchParams(location.search).get('diagnostics') === '1') {
    document.addEventListener('DOMContentLoaded', renderPanel, { once: true });
    if (document.readyState !== 'loading') renderPanel();
  }
})();