/* Smart Salary final Android compatibility layer.
 * Single splash action, Bangladesh-season ambience, origin-clean payslip PNG.
 */
(function () {
  'use strict';

  const STYLE_ID = 'ss-final-runtime-repair-style';
  if (!document.getElementById(STYLE_ID)) {
    const style = document.createElement('style');
    style.id = STYLE_ID;
    style.textContent = `
      /* Keep one true start action; decorative play marks are not controls. */
      #splash .ss-obsolete-play-control { display:none!important; }
      #ssSeasonalWeatherLayer {
        position:fixed!important; inset:0!important; z-index:1!important;
        display:none; overflow:hidden!important; pointer-events:none!important;
        contain:layout paint!important; isolation:isolate!important;
        opacity:.19!important;
      }
      body.smart-app-active #ssSeasonalWeatherLayer { display:block!important; }
      #ssSeasonalWeatherLayer .ss-season-particle {
        position:absolute!important; left:-15vw; top:var(--ss-y);
        display:block; line-height:1; font-size:clamp(20px,5vw,44px);
        opacity:var(--ss-opacity,.62); pointer-events:none!important;
        filter:drop-shadow(0 2px 5px rgba(0,0,0,.25));
        will-change:transform;
        animation:ssSeasonDrift var(--ss-duration,24s) linear var(--ss-delay,0s) infinite;
      }
      #ssSeasonalWeatherLayer .ss-season-particle:nth-child(even) {
        animation-name:ssSeasonDriftReverse; font-size:clamp(18px,4.3vw,36px);
      }
      @keyframes ssSeasonDrift {
        0%{transform:translate3d(-15vw,0,0) rotate(-12deg)}
        50%{transform:translate3d(50vw,-15px,0) rotate(10deg)}
        100%{transform:translate3d(115vw,8px,0) rotate(-8deg)}
      }
      @keyframes ssSeasonDriftReverse {
        0%{transform:translate3d(115vw,8px,0) rotate(12deg)}
        50%{transform:translate3d(50vw,-12px,0) rotate(-10deg)}
        100%{transform:translate3d(-15vw,0,0) rotate(8deg)}
      }
      #app { position:relative!important; z-index:2!important; background:transparent!important; }
      #nav { position:relative!important; z-index:3!important; }
      #main,.page { background:transparent!important; }
      #main .card,#main .hero {
        background:linear-gradient(135deg,rgba(9,24,15,.84),rgba(5,14,9,.88))!important;
      }
      @media(prefers-reduced-motion:reduce) {
        #ssSeasonalWeatherLayer .ss-season-particle { animation:none!important; }
      }
      @media print { #ssSeasonalWeatherLayer { display:none!important; } }
    `;
    document.head.appendChild(style);
  }

  // The legacy layer was explicitly hidden with !important in an earlier patch.
  // Remove both old implementations and use one season-aware layer only.
  function seasonNow() {
    const d = new Date();
    const m = d.getMonth() + 1, day = d.getDate();
    if ((m === 4 && day >= 14) || m === 5 || (m === 6 && day < 15)) return 'grishmo';
    if ((m === 6 && day >= 15) || (m === 7) || (m === 8 && day < 16)) return 'borsha';
    if ((m === 8 && day >= 16) || m === 9 || (m === 10 && day < 16)) return 'sharat';
    if ((m === 10 && day >= 16) || m === 11 || (m === 12 && day < 16)) return 'hemonto';
    if ((m === 12 && day >= 16) || m === 1 || (m === 2 && day < 14)) return 'sheet';
    return 'boshonto';
  }
  const seasonScenes = {
    grishmo: ['☀️','🌤️','🌻','🌿','✨','🕊️','🌞','🍃','🌼','☁️','🌾','🦋'],
    borsha: ['🌧️','💧','☔','🌦️','🌿','🌈','☁️','💦','🌧️','🍃','🕊️','🌱'],
    sharat: ['☁️','🌤️','🌾','🌼','🦋','🍃','🌸','🕊️','✨','🌿','🌤️','🌻'],
    hemonto: ['🍂','🍁','🌾','🍃','🌰','🍂','🌻','🕊️','🌿','🍁','✨','🍄'],
    sheet: ['❄️','🌫️','🌬️','🌲','☁️','✨','🍂','🕊️','❄️','🌾','🌬️','🌿'],
    boshonto: ['🌸','🐦','🌼','🦋','🌿','🌷','🐝','🌱','🌺','🍃','🕊️','✨']
  };
  function mountSeasonLayer() {
    const oldA = document.getElementById('weatherAmbience');
    const oldB = document.getElementById('weatherLiveLayer');
    if (oldA) oldA.remove();
    if (oldB) oldB.remove();
    let layer = document.getElementById('ssSeasonalWeatherLayer');
    if (!layer) {
      layer = document.createElement('div');
      layer.id = 'ssSeasonalWeatherLayer';
      layer.setAttribute('aria-hidden', 'true');
      document.body.appendChild(layer);
    }
    const season = seasonNow();
    if (layer.dataset.season !== season || !layer.childElementCount) {
      layer.dataset.season = season;
      layer.replaceChildren();
      seasonScenes[season].forEach((symbol, i) => {
        const particle = document.createElement('span');
        particle.className = 'ss-season-particle';
        particle.textContent = symbol;
        particle.style.setProperty('--ss-y', (5 + ((i * 17) % 89)) + '%');
        particle.style.setProperty('--ss-duration', (21 + (i % 5) * 4) + 's');
        particle.style.setProperty('--ss-delay', (-i * 2.4) + 's');
        particle.style.setProperty('--ss-opacity', (i % 3 === 0 ? '.72' : '.48'));
        layer.appendChild(particle);
      });
    }
  }

  // Consolidate every splash control into one button, regardless of which
  // historical intro script attempted to insert it.
  function normalizeSplash() {
    const splash = document.getElementById('splash');
    if (!splash) return;
    const controls = Array.from(splash.querySelectorAll(
      'button, a[role="button"], .play-disc, .play-button, .play-btn, .start-button, .start-btn, [data-splash-play]'
    ));
    let keeper = splash.querySelector('#enterSplash') || splash.querySelector('button.enterbtn,button.fingerprint-enter') || controls.find(el => el.tagName === 'BUTTON');
    controls.forEach(el => {
      if (el === keeper) return;
      if (el.contains(keeper)) return;
      el.remove();
    });
    Array.from(splash.querySelectorAll('button')).forEach(el => { if (el !== keeper) el.remove(); });
    if (keeper && keeper.tagName === 'BUTTON') {
      keeper.id = 'enterSplash';
      keeper.classList.add('enterbtn', 'fingerprint-enter');
      keeper.type = 'button';
      keeper.setAttribute('aria-label', 'শুরু করুন — অ্যাপে প্রবেশ করুন');
      keeper.onclick = function (ev) {
        if (ev) { ev.preventDefault(); ev.stopPropagation(); }
        document.documentElement.classList.remove('splash-locked');
        document.body.classList.remove('splash-locked');
        try {
          if (typeof window.startApp !== 'function') throw new Error('অ্যাপ চালুর ফাংশন পাওয়া যায়নি');
          window.startApp();
        } catch (error) {
          console.error('Smart Salary start action failed:', error);
          splash.remove();
          const login = document.getElementById('login');
          const app = document.getElementById('app');
          const nav = document.getElementById('nav');
          if (app) app.classList.add('hidden');
          if (nav) nav.classList.add('hidden');
          if (login) { login.classList.remove('hidden','vanish'); login.style.setProperty('display','flex','important'); }
          try { if (typeof window.authTab === 'function') window.authTab('l'); } catch (_) {}
        }
      };
    }
  }

  // PNG export: the prior SVG fallback copied every stylesheet verbatim.
  // Remote @font-face / url() resources made its canvas non-origin-clean.
  // This renderer strips all external resources before the SVG is rasterized.
  async function savePayslipPng() {
    const box = document.getElementById('slipBox');
    if (!box) { if (typeof window.note === 'function') window.note('পে স্লিপ পাওয়া যায়নি'); return; }
    const button = document.querySelector('.office-slip-actions .save-action');
    const oldLabel = button ? button.innerText : '';
    if (button) { button.disabled = true; button.innerText = 'PNG তৈরি হচ্ছে…'; }

    const note = message => { if (typeof window.note === 'function') window.note(message); else console.log(message); };
    const cleanCss = css => String(css || '')
      .replace(/@import\s+(?:url\([^)]*\)|[^;]+);?/gi, '')
      .replace(/@font-face\s*\{[^}]*\}/gi, '')
      .replace(/url\(\s*(['"]?)(?:https?:|data:|blob:|file:|\/)[^)]*\)/gi, 'none')
      .replace(/url\([^)]*\)/gi, 'none')
      .replace(/image-set\([^)]*\)/gi, 'none')
      .replace(/-webkit-image-set\([^)]*\)/gi, 'none');
    const safeInline = el => {
      const style = el.style;
      ['background-image','border-image-source','list-style-image','mask-image','-webkit-mask-image','content'].forEach(prop => {
        const value = style.getPropertyValue(prop);
        if (value && /url\s*\(|image-set\s*\(/i.test(value)) style.setProperty(prop, 'none', 'important');
      });
      if (el.hasAttribute('src') && el.tagName === 'IMG') el.removeAttribute('src');
      ['href','xlink:href'].forEach(attr => {
        const value = el.getAttribute(attr);
        if (value && /^(?:https?:|blob:|file:|\/)/i.test(value)) el.removeAttribute(attr);
      });
    };

    try {
      const rect = box.getBoundingClientRect();
      const width = Math.ceil(rect.width);
      const height = Math.ceil(Math.max(box.scrollHeight, rect.height));
      if (width < 40 || height < 40) throw new Error('পে-স্লিপটি দৃশ্যমান নয়; আবার খুলে চেষ্টা করুন।');
      const clone = box.cloneNode(true);
      clone.style.setProperty('width', width + 'px', 'important');
      clone.style.setProperty('height', height + 'px', 'important');
      clone.style.setProperty('max-width', 'none', 'important');
      clone.style.setProperty('margin', '0', 'important');
      clone.style.setProperty('box-sizing', 'border-box', 'important');
      clone.querySelectorAll('img,video,canvas,iframe,object,embed').forEach(el => el.remove());
      [clone, ...clone.querySelectorAll('*')].forEach(safeInline);

      const styleTexts = Array.from(document.querySelectorAll('style')).map(el => cleanCss(el.textContent)).join('\n');
      const markup = '<div xmlns="http://www.w3.org/1999/xhtml" style="width:' + width + 'px;height:' + height + 'px;overflow:visible;background:#fff;color:#18251d;box-sizing:border-box"><style>' +
        styleTexts + '\n#slipBox{display:block!important;visibility:visible!important;position:static!important;transform:none!important;width:' + width + 'px!important;max-width:none!important;margin:0!important;box-shadow:none!important}#slipBox *{animation:none!important;transition:none!important}</style>' +
        clone.outerHTML + '</div>';
      const svg = '<svg xmlns="http://www.w3.org/2000/svg" xmlns:xhtml="http://www.w3.org/1999/xhtml" width="' + width + '" height="' + height + '" viewBox="0 0 ' + width + ' ' + height + '"><foreignObject x="0" y="0" width="100%" height="100%">' + markup + '</foreignObject></svg>';
      const blob = new Blob([svg], { type: 'image/svg+xml;charset=utf-8' });
      const objectUrl = URL.createObjectURL(blob);
      let dataUrl;
      try {
        const image = new Image();
        image.decoding = 'sync';
        await new Promise((resolve, reject) => {
          image.onload = resolve;
          image.onerror = () => reject(new Error('PNG রেন্ডার করা যায়নি; পে স্লিপের ডিজাইন পরীক্ষা করুন।'));
          image.src = objectUrl;
        });
        let scale = Math.min(1.7, 1800 / Math.max(width, height));
        const render = () => {
          const canvas = document.createElement('canvas');
          canvas.width = Math.max(1, Math.round(width * scale));
          canvas.height = Math.max(1, Math.round(height * scale));
          const context = canvas.getContext('2d', { alpha: false });
          if (!context) throw new Error('PNG canvas তৈরি করা যায়নি।');
          context.fillStyle = '#ffffff';
          context.fillRect(0, 0, canvas.width, canvas.height);
          context.drawImage(image, 0, 0, canvas.width, canvas.height);
          return canvas.toDataURL('image/png');
        };
        try { dataUrl = render(); }
        catch (error) {
          if (!/tainted|origin-clean|security/i.test(String(error && error.message))) throw error;
          scale = Math.min(1, 1200 / Math.max(width, height));
          dataUrl = render();
        }
      } finally { URL.revokeObjectURL(objectUrl); }

      if (!/^data:image\/png;base64,/.test(dataUrl)) throw new Error('PNG ফাইল তৈরি হয়নি।');
      const user = typeof getU === 'function' && typeof cur !== 'undefined' ? getU(cur) : null;
      const safeName = String(user && user.ename || 'Employee').replace(/[^A-Za-z0-9-]/g, '_');
      const fileName = 'Payslip-' + safeName + '-' + ((typeof slipYear !== 'undefined' && slipYear) || new Date().getFullYear()) + '-' +
        String((typeof slipMonth !== 'undefined' && slipMonth) || new Date().getMonth() + 1).padStart(2, '0') + '.png';
      const encoded = dataUrl.slice(dataUrl.indexOf(',') + 1);
      const capacitor = window.Capacitor;
      const nativePlatform = !!(capacitor && typeof capacitor.isNativePlatform === 'function' && capacitor.isNativePlatform());
      const native = capacitor && capacitor.Plugins && capacitor.Plugins.NativeBackup;
      if (nativePlatform) {
        if (!native) throw new Error('Android PNG সেভের NativeBackup সুবিধা APK-তে নেই।');
        let saved = null, lastError = null;
        if (native.savePngToDownloads) {
          try { saved = await native.savePngToDownloads({ fileName, data: encoded }); }
          catch (error) { lastError = error; }
        }
        if (!saved && native.savePngToGallery) {
          try { saved = await native.savePngToGallery({ fileName, data: encoded }); }
          catch (error) { lastError = error; }
        }
        if (!saved) throw lastError || new Error('Downloads বা Gallery-তে PNG সেভ করা যায়নি।');
        note('PNG সেভ হয়েছে: ' + (saved.folder || 'ফোনে') + '/' + (saved.fileName || fileName));
      } else {
        const link = document.createElement('a');
        link.href = dataUrl; link.download = fileName; link.style.display = 'none';
        document.body.appendChild(link); link.click(); link.remove();
        note('PNG ডাউনলোড শুরু হয়েছে। Downloads ফোল্ডার পরীক্ষা করুন।');
      }
    } catch (error) {
      console.error('Smart Salary PNG export failed:', error);
      note('PNG সেভ হয়নি: ' + (error && error.message || 'আবার চেষ্টা করুন'));
    } finally {
      if (button) { button.disabled = false; button.innerText = oldLabel || 'ডাউনলোড করুন'; }
    }
  }
  window.savePayslipPng = savePayslipPng;

  function boot() {
    mountSeasonLayer();
    normalizeSplash();
    const splash = document.getElementById('splash');
    if (splash && !splash.dataset.ssFinalSingleButton) {
      splash.dataset.ssFinalSingleButton = '1';
      new MutationObserver(normalizeSplash).observe(splash, { childList: true, subtree: true });
    }
    const root = document.documentElement;
    if (!root.dataset.ssFinalDocumentGuard) {
      root.dataset.ssFinalDocumentGuard = '1';
      new MutationObserver(() => {
        mountSeasonLayer();
        normalizeSplash();
      }).observe(root, { childList: true, subtree: true });
    }
    window.addEventListener('pageshow', mountSeasonLayer);
    document.addEventListener('visibilitychange', () => { if (!document.hidden) mountSeasonLayer(); });
    window.setInterval(() => {
      mountSeasonLayer();
      if (seasonNow() !== document.getElementById('ssSeasonalWeatherLayer')?.dataset.season) mountSeasonLayer();
    }, 60000);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot, { once: true });
  else boot();
})();
