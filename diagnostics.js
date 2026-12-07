/* Smart Salary Crash Diagnostics — privacy-conscious client-side collector */
(function () {
  'use strict';
  const KEY = 'ss_crash_diagnostics_v1';
  const MAX_EVENTS = 120;
  const MAX_TEXT = 1800;
  const startedAt = Date.now();

  function safeText(value) {
    return String(value == null ? '' : value)
      .replace(/https?:\/\/[^\s)]+/gi, '[URL]')
      .replace(/[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}/gi, '[EMAIL]')
      .replace(/\b\+?\d[\d\s().-]{7,}\d\b/g, '[PHONE]')
      .slice(0, MAX_TEXT);
  }
  function read() {
    try {
      const value = JSON.parse(localStorage.getItem(KEY) || '{}');
      if (!value || typeof value !== 'object') return { events: [], lastPage: 'unknown', session: null };
      if (!Array.isArray(value.events)) value.events = [];
      return value;
    } catch (_) {
      return { events: [], lastPage: 'unknown', session: null };
    }
  }
  let data = read();
  function persist() {
    try {
      data.updatedAt = new Date().toISOString();
      data.events = data.events.slice(-MAX_EVENTS);
      localStorage.setItem(KEY, JSON.stringify(data));
    } catch (_) { /* Diagnostic collection must never interrupt the app. */ }
  }
  function record(type, message, details) {
    try {
      data.events.push({
        at: new Date().toISOString(),
        type: safeText(type),
        page: safeText(data.lastPage || 'unknown'),
        message: safeText(message),
        details: details ? safeText(details) : ''
      });
      persist();
    } catch (_) {}
  }
  function deviceInfo() {
    const memory = performance && performance.memory ? {
      usedJSHeapSize: performance.memory.usedJSHeapSize,
      totalJSHeapSize: performance.memory.totalJSHeapSize,
      jsHeapSizeLimit: performance.memory.jsHeapSizeLimit
    } : null;
    const connection = navigator.connection || navigator.mozConnection || navigator.webkitConnection;
    return {
      appVersion: document.querySelector('meta[name="app-version"]')?.content || 'unknown',
      userAgent: navigator.userAgent || 'unknown',
      platform: navigator.platform || 'unknown',
      language: navigator.language || 'unknown',
      online: navigator.onLine,
      screen: { width: screen.width, height: screen.height, pixelRatio: window.devicePixelRatio || 1 },
      viewport: { width: window.innerWidth, height: window.innerHeight },
      deviceMemoryGB: navigator.deviceMemory || null,
      hardwareConcurrency: navigator.hardwareConcurrency || null,
      jsHeap: memory,
      connection: connection ? {
        effectiveType: connection.effectiveType || null,
        downlink: connection.downlink || null,
        rtt: connection.rtt || null,
        saveData: !!connection.saveData
      } : null,
      nativeShell: !!window.Capacitor?.isNativePlatform?.()
    };
  }

  // If the previous WebView vanished without pagehide, preserve a clue for the next launch.
  if (data.session && data.session.active === true) {
    const elapsed = Date.now() - Number(data.session.heartbeat || 0);
    if (elapsed > 15000) {
      record('possible-abrupt-exit',
        'আগের সেশন স্বাভাবিকভাবে বন্ধ হওয়ার সংকেত দেয়নি; Android process kill, WebView crash বা জোর করে বন্ধ হওয়ার সম্ভাবনা আছে। এটি একা নিশ্চিত crash প্রমাণ নয়।',
        'শেষ পৃষ্ঠা: ' + (data.session.page || data.lastPage || 'unknown') +
        '; শেষ heartbeat: ' + (data.session.heartbeat ? new Date(data.session.heartbeat).toISOString() : 'unknown'));
    }
  }

  data.session = { active: true, startedAt, heartbeat: Date.now(), page: data.lastPage || 'startup' };
  persist();

  window.SSDiagnostics = {
    setPage(page) {
      data.lastPage = safeText(page || 'unknown');
      if (data.session) data.session.page = data.lastPage;
      data.session.heartbeat = Date.now();
      persist();
    },
    record,
    report() {
      return {
        product: 'Smart Salary App',
        generatedAt: new Date().toISOString(),
        device: deviceInfo(),
        session: data.session,
        lastPage: data.lastPage || 'unknown',
        events: data.events.slice(-MAX_EVENTS)
      };
    },
    render() {
      const report = this.report();
      const esc = value => String(value == null ? '—' : value).replace(/[&<>"]/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[ch]));
      const last = report.events[report.events.length - 1];
      const errors = report.events.filter(e => /error|rejection|crash|abrupt/i.test(e.type)).length;
      const memory = report.device.jsHeap;
      return `<section class="card hero"><h4>🛠️ Crash Diagnostic</h4><p class="muted">অ্যাপের JavaScript/WebView ত্রুটি, শেষ খোলা পৃষ্ঠা এবং অস্বাভাবিকভাবে বন্ধ হওয়ার সম্ভাব্য চিহ্ন সংগ্রহ করা হচ্ছে। ব্যক্তিগত বেতন বা পাসওয়ার্ড সংগ্রহ করা হয় না।</p>
      <div class="row"><span>অ্যাপ সংস্করণ</span><b>${esc(report.device.appVersion)}</b></div>
      <div class="row"><span>শেষ খোলা পৃষ্ঠা</span><b>${esc(report.lastPage)}</b></div>
      <div class="row"><span>সংরক্ষিত Error / Warning</span><b>${esc(errors)}</b></div>
      <div class="row"><span>Android / WebView পরিচিতি</span><b style="max-width:62%;text-align:right;overflow-wrap:anywhere">${esc(report.device.userAgent)}</b></div>
      <div class="row"><span>স্ক্রিন</span><b>${esc(report.device.screen.width)} × ${esc(report.device.screen.height)}</b></div>
      <div class="row"><span>Device RAM hint</span><b>${esc(report.device.deviceMemoryGB ? report.device.deviceMemoryGB + ' GB' : 'ব্রাউজার তথ্য দেয়নি')}</b></div>
      <div class="row"><span>JS Heap</span><b>${memory ? esc(Math.round(memory.usedJSHeapSize / 1048576)) + ' / ' + esc(Math.round(memory.jsHeapSizeLimit / 1048576)) + ' MB' : 'সমর্থিত নয়'}</b></div>
      <div class="row"><span>ইন্টারনেট</span><b>${report.device.online ? 'সংযুক্ত' : 'বিচ্ছিন্ন'}</b></div>
      <p class="muted" style="margin-top:10px">${last ? 'সর্বশেষ নথি: ' + esc(last.type) + ' — ' + esc(last.message) : 'এখনো কোনো JavaScript/WebView Error ধরা পড়েনি।'}</p>
      <button class="loginbtn" type="button" onclick="window.SSDiagnostics.download()">Diagnostic Report ডাউনলোড</button>
      <button class="btn2" type="button" onclick="window.SSDiagnostics.share()">রিপোর্ট শেয়ার করুন</button>
      <button class="btn2" type="button" onclick="window.SSDiagnostics.copy()">রিপোর্ট কপি করুন</button>
      <button class="btn2" type="button" onclick="window.SSDiagnostics.clear()">Diagnostic Log মুছুন</button>
      <button class="btn2" type="button" onclick="show('settings')">সেটিংসে ফিরুন</button></section>`;
    },
    download() {
      const blob = new Blob([JSON.stringify(this.report(), null, 2)], { type: 'application/json;charset=utf-8' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'smart-salary-diagnostic-' + new Date().toISOString().replace(/[:.]/g, '-') + '.json';
      document.body.appendChild(a); a.click(); a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1500);
      record('report-exported', 'Diagnostic report exported');
    },
    async share() {
      const report = JSON.stringify(this.report(), null, 2);
      if (navigator.share) {
        try { await navigator.share({ title: 'Smart Salary Diagnostic Report', text: report }); return; }
        catch (error) { if (error && error.name === 'AbortError') return; }
      }
      await this.copy();
    },
    async copy() {
      const report = JSON.stringify(this.report(), null, 2);
      try {
        await navigator.clipboard.writeText(report);
        if (typeof note === 'function') note('Diagnostic Report কপি হয়েছে');
      } catch (_) {
        this.download();
        if (typeof note === 'function') note('কপি সুবিধা পাওয়া যায়নি; রিপোর্ট ডাউনলোড হয়েছে');
      }
    },
    clear() {
      if (!confirm('শুধু Diagnostic Log মুছবেন? অ্যাকাউন্ট বা বেতনের তথ্য মুছবে না।')) return;
      data.events = [];
      record('diagnostic-reset', 'Diagnostic log manually cleared');
      if (typeof show === 'function') show('diagnostics');
    }
  };

  window.addEventListener('error', event => {
    const target = event.target;
    if (target && target !== window && (target.src || target.href)) {
      record('resource-error', 'Resource failed to load', safeText(target.src || target.href));
      return;
    }
    record('javascript-error', event.message || 'Unknown JavaScript error',
      (event.filename || '') + ':' + (event.lineno || '') + ':' + (event.colno || '') + ' ' + (event.error?.stack || ''));
  }, true);
  window.addEventListener('unhandledrejection', event => {
    const reason = event.reason;
    record('unhandled-rejection', reason?.message || reason || 'Unhandled Promise rejection', reason?.stack || '');
  });
  window.addEventListener('pagehide', () => {
    if (data.session) {
      data.session.active = false;
      data.session.closedAt = new Date().toISOString();
      data.session.heartbeat = Date.now();
    }
    persist();
  });
  window.addEventListener('pageshow', () => {
    if (data.session) { data.session.active = true; data.session.heartbeat = Date.now(); }
    persist();
  });
  window.addEventListener('online', () => record('network', 'Internet connection restored'));
  window.addEventListener('offline', () => record('network', 'Internet connection lost'));

  const originalConsoleError = console.error.bind(console);
  console.error = function () {
    try { record('console-error', Array.from(arguments).map(x => x?.message || x).join(' ')); } catch (_) {}
    return originalConsoleError.apply(console, arguments);
  };

  setInterval(() => {
    if (data.session && data.session.active) {
      data.session.heartbeat = Date.now();
      data.session.page = data.lastPage || data.session.page || 'unknown';
      persist();
    }
  }, 12000);
  record('diagnostics-started', 'Crash diagnostic collector initialized');
})();
