/* Smart Salary Android payslip PNG export repair.
 * Startup screen and entry controls are intentionally untouched; the app's
 * original startApp flow remains authoritative.
 */
(function () {
  'use strict';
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
