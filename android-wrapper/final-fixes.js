/* Smart Salary final startup + payslip PNG repair.
 * Loaded locally in the Android WebView; no CDN/network dependency for PNG rendering.
 */
(function () {
  'use strict';
  const splash = document.getElementById('splash');
  const fingerprintSvg = '<svg viewBox="25 14 130 152" xmlns="http://www.w3.org/2000/svg" aria-hidden="true" focusable="false"><g fill="none" stroke="currentColor" stroke-width="4.4" stroke-linecap="round" stroke-linejoin="round"><path d="M90 20 C55 20 32 47 32 84 C32 117 39 143 55 164 M90 31 C62 31 43 53 43 84 C43 117 49 139 65 157 M90 42 C68 42 54 60 54 85 C54 112 60 135 75 151 M90 53 C76 53 65 67 65 86 C65 111 70 130 84 145 M90 64 C82 64 76 74 76 87 C76 108 81 125 92 138 M90 75 C87 75 87 82 87 89 C87 105 91 119 100 132 M90 20 C125 20 148 47 148 84 C148 117 141 143 125 164 M90 31 C118 31 137 53 137 84 C137 117 131 139 115 157 M90 42 C112 42 126 60 126 85 C126 112 120 135 105 151 M90 53 C104 53 115 67 115 86 C115 111 110 130 96 145 M90 64 C98 64 104 74 104 87 C104 108 99 125 88 138 M90 86 C90 105 86 122 78 137 M32 85 C29 111 34 143 48 164 M148 85 C151 111 146 143 132 164"/></g></svg>';
  function normalizeSplash() {
    if (!splash) return;
    let button = splash.querySelector('#enterSplash') || splash.querySelector('button.fingerprint-enter') || splash.querySelector('button.enterbtn') || splash.querySelector('button');
    splash.querySelectorAll('button').forEach((node) => { if (node !== button) node.remove(); });
    splash.querySelectorAll('.play-disc,.play-button,.play-btn,.play-control,.start-button,.start-control,.fingerprint-label,.enterbtn:not(button)').forEach((node) => node.remove());
    if (!button) { button = document.createElement('button'); splash.appendChild(button); }
    button.id = 'enterSplash';
    button.type = 'button';
    button.className = 'fingerprint-enter';
    button.setAttribute('aria-label', 'ফিঙ্গারপ্রিন্ট আইকনে স্পর্শ করে অ্যাপে প্রবেশ করুন');
    button.setAttribute('title', 'অ্যাপে প্রবেশ করুন');
    if (button.innerHTML !== fingerprintSvg) button.innerHTML = fingerprintSvg;
    if (!button.dataset.ssFingerprintHandler) {
      button.onclick = function (event) {
        event.preventDefault(); event.stopPropagation();
        if (typeof window.startApp === 'function') window.startApp();
      };
      button.dataset.ssFingerprintHandler = '1';
    }
  }
  if (splash) {
    normalizeSplash();
    const observer = new MutationObserver(normalizeSplash);
    observer.observe(splash, { childList: true, subtree: true });
    window.addEventListener('pageshow', normalizeSplash);
  }
  const splashStyle = document.createElement('style');
  splashStyle.id = 'ss-fingerprint-icon-only-final';
  splashStyle.textContent = [
    '#splash .fingerprint-enter,#splash #enterSplash{all:unset!important;position:absolute!important;left:50%!important;right:auto!important;top:auto!important;bottom:max(14px,env(safe-area-inset-bottom,0px) + 10px)!important;transform:translateX(-50%)!important;display:grid!important;place-items:center!important;width:88px!important;height:88px!important;min-width:88px!important;min-height:88px!important;max-width:88px!important;max-height:88px!important;padding:0!important;margin:0!important;border:0!important;outline:0!important;border-radius:0!important;background:transparent!important;box-shadow:none!important;color:#86efb0!important;cursor:pointer!important;z-index:2147483002!important;pointer-events:auto!important;touch-action:manipulation!important;-webkit-tap-highlight-color:transparent!important}',
    '#splash .fingerprint-enter svg,#splash #enterSplash svg{display:block!important;width:82px!important;height:82px!important;border:0!important;background:transparent!important;color:#8cf0b4!important;filter:drop-shadow(0 0 8px rgba(84,238,157,.65)) drop-shadow(0 0 22px rgba(84,238,157,.30))!important;animation:ss-fingerprint-breathe 2.2s ease-in-out infinite!important}',
    '#splash .fingerprint-enter span,#splash #enterSplash span,#splash .fingerprint-label,#splash .fingerprint-disc{display:none!important}',
    '#splash .fingerprint-enter:focus,#splash .fingerprint-enter:focus-visible,#splash #enterSplash:focus,#splash #enterSplash:focus-visible{outline:none!important;border:0!important;box-shadow:none!important}',
    '#splash .fingerprint-enter:active,#splash #enterSplash:active{transform:translateX(-50%) scale(.92)!important}',
    '@keyframes ss-fingerprint-breathe{0%,100%{opacity:.84;transform:scale(.96)}50%{opacity:1;transform:scale(1.04)}}',
    '@media(max-height:560px){#splash .fingerprint-enter,#splash #enterSplash{width:68px!important;height:68px!important;min-width:68px!important;min-height:68px!important;bottom:max(5px,env(safe-area-inset-bottom,0px) + 3px)!important}#splash .fingerprint-enter svg,#splash #enterSplash svg{width:64px!important;height:64px!important}}',
    '@media(prefers-reduced-motion:reduce){#splash .fingerprint-enter svg,#splash #enterSplash svg{animation:none!important}}'
  ].join('\n');
  document.head.appendChild(splashStyle);

  async function savePayslipPng() {
    const box = document.getElementById('slipBox');
    if (!box) { if (typeof note === 'function') note('পে স্লিপ পাওয়া যায়নি'); return; }
    const button = document.querySelector('.office-slip-actions .save-action');
    const oldLabel = button ? button.innerText : '';
    if (button) { button.disabled = true; button.innerText = 'PNG তৈরি হচ্ছে…'; }
    const tell = (message) => { if (typeof note === 'function') note(message); };
    const sanitizeValue = (property, value) => {
      if (!value) return value;
      if (/url\s*\(/i.test(value)) return 'none';
      if (/(?:color-mix|oklch|oklab|\blab\(|\blch\(|color\(\s*(?:display-p3|srgb|a98-rgb|prophoto-rgb))/i.test(value)) {
        if (/background|shadow|image/i.test(property)) return 'none';
        if (/border|outline/i.test(property)) return '1px solid #9aa89e';
        if (/color|fill|stroke/i.test(property)) return '#17231d';
        return 'initial';
      }
      return value;
    };
    try {
      if (typeof window.html2canvas !== 'function') throw new Error('লোকাল PNG রেন্ডারার APK-তে পাওয়া যায়নি');
      const rect = box.getBoundingClientRect();
      const width = Math.ceil(Math.max(rect.width, box.scrollWidth));
      const height = Math.ceil(Math.max(rect.height, box.scrollHeight));
      if (width < 40 || height < 40) throw new Error('পে স্লিপের দৃশ্যমান মাপ পাওয়া যায়নি');
      const scale = Math.max(.65, Math.min(2, 1800 / Math.max(width, height)));
      const canvas = await window.html2canvas(box, {
        backgroundColor: '#ffffff', scale, useCORS: false, allowTaint: false,
        logging: false, imageTimeout: 0, removeContainer: true, scrollX: 0, scrollY: 0,
        foreignObjectRendering: false,
        onclone: function (doc) {
          const clonedRoot = doc.getElementById('slipBox');
          if (!clonedRoot) throw new Error('পে স্লিপ কপি তৈরি হয়নি');
          const originals = [box, ...box.querySelectorAll('*')];
          const clones = [clonedRoot, ...clonedRoot.querySelectorAll('*')];
          const count = Math.min(originals.length, clones.length);
          for (let i = 0; i < count; i++) {
            const computed = window.getComputedStyle(originals[i]);
            const target = clones[i];
            for (let p = 0; p < computed.length; p++) {
              const property = computed[p];
              if (property.startsWith('--')) continue;
              const value = sanitizeValue(property, computed.getPropertyValue(property));
              if (value) target.style.setProperty(property, value);
            }
          }
          clonedRoot.style.width = width + 'px';
          clonedRoot.style.maxWidth = 'none';
          clonedRoot.style.minWidth = '0';
          clonedRoot.style.margin = '0';
          clonedRoot.style.boxSizing = 'border-box';
          clonedRoot.querySelectorAll('img,canvas,video,iframe,object,embed,svg image').forEach((node) => node.remove());
          doc.querySelectorAll('link[rel="stylesheet"],style').forEach((node) => node.remove());
          doc.documentElement.style.background = '#ffffff';
          doc.body.style.background = '#ffffff';
        }
      });
      if (!canvas || !canvas.width || !canvas.height) throw new Error('PNG ক্যানভাস তৈরি হয়নি');
      const dataUrl = canvas.toDataURL('image/png');
      if (!dataUrl.startsWith('data:image/png;base64,')) throw new Error('PNG ছবি তৈরি হয়নি');
      const employee = String((typeof getU === 'function' && cur ? (getU(cur)?.ename || 'Employee') : 'Employee')).replace(/[^A-Za-z0-9-]/g, '_');
      const year = Number(typeof slipYear !== 'undefined' ? slipYear : 0) || new Date().getFullYear();
      const month = String(Number(typeof slipMonth !== 'undefined' ? slipMonth : 0) || new Date().getMonth() + 1).padStart(2, '0');
      const fileName = 'Payslip-' + employee + '-' + year + '-' + month + '.png';
      const encoded = dataUrl.slice(dataUrl.indexOf(',') + 1);
      const capacitor = window.Capacitor;
      const native = capacitor?.Plugins?.NativeBackup;
      if (capacitor?.isNativePlatform?.()) {
        if (!native) throw new Error('এই APK-তে NativeBackup সংযোগ পাওয়া যায়নি');
        let saved = null, saveError = null;
        if (typeof native.savePngToDownloads === 'function') {
          try { saved = await native.savePngToDownloads({ fileName, data: encoded }); }
          catch (error) { saveError = error; }
        }
        if (!saved && typeof native.savePngToGallery === 'function') {
          try { saved = await native.savePngToGallery({ fileName, data: encoded }); }
          catch (error) { saveError = error || saveError; }
        }
        if (!saved) throw saveError || new Error('Android PNG সংরক্ষণ ব্যর্থ হয়েছে');
        tell('PNG সফলভাবে সেভ হয়েছে: ' + (saved.folder || 'ফোনে') + '/' + (saved.fileName || fileName));
        return;
      }
      const link = document.createElement('a');
      link.href = dataUrl; link.download = fileName; link.style.display = 'none';
      document.body.appendChild(link); link.click(); link.remove();
      tell('PNG ডাউনলোড শুরু হয়েছে। Downloads ফোল্ডার পরীক্ষা করুন।');
    } catch (error) {
      console.error('Smart Salary PNG export failed:', error);
      tell('PNG সেভ হয়নি: ' + (error?.message || 'আবার চেষ্টা করুন'));
    } finally {
      if (button) { button.disabled = false; button.innerText = oldLabel || 'ডাউনলোড করুন'; }
    }
  }
  window.savePayslipPng = savePayslipPng;
})();