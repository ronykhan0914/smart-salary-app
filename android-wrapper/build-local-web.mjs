import { cp, mkdir, readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

const root = resolve('..');
const web = resolve('web');
const assets = [
  'index.html',
  'terms.html',
  'privacy.html',
  'admin.html',
  'daily.html',
  'daily-amal.html',
  'namaz-module.js',
  'daily-quran-offline.json',
  'bangladesh-geo.json',
  'api-config.js',
  'manifest.webmanifest',
  'sw.js',
  'Ronykhan_Salaryapp_launcher_1.png',
  'Ronykhan_Salaryapp_launcher_2.png',
  'allahu-akbar.mp3'
];

await mkdir(web, { recursive: true });

const fontDir = resolve(web, 'assets/fonts');
await mkdir(fontDir, { recursive: true });
const fontSource = 'https://raw.githubusercontent.com/google/fonts/ff5f6bca9517e1875f133deba6cc680c1212a936/ofl/notosansbengali/';
const fontAssets = [['NotoSansBengali[wdth,wght].ttf','NotoSansBengali-VF.ttf'],['OFL.txt','OFL.txt']];
for (const [sourceName, outputName] of fontAssets) {
 let response;
 let lastError;
 for (let attempt = 1; attempt <= 5; attempt++) {
  try {
   response = await fetch(fontSource + encodeURIComponent(sourceName), { signal: AbortSignal.timeout(30000) });
   if (response.ok) break;
   lastError = new Error('HTTP ' + response.status);
   if (![408, 429, 500, 502, 503, 504].includes(response.status)) break;
  } catch (error) {
   lastError = error;
  }
  if (attempt < 5) {
   const delayMs = Math.min(2000 * (2 ** (attempt - 1)), 16000);
   console.warn(`Font download attempt ${attempt}/5 failed for ${sourceName}: ${lastError}; retrying in ${delayMs}ms.`);
   await new Promise(resolve => setTimeout(resolve, delayMs));
  }
 }
 if (!response?.ok) throw new Error('Unable to fetch licensed Noto Sans Bengali asset after retries: '+sourceName+' ('+(lastError?.message || response?.status || 'network error')+')');
 const data = Buffer.from(await response.arrayBuffer());
 if (outputName.endsWith('.ttf') && (data.length < 10000 || !data.subarray(0,4).equals(Buffer.from([0,1,0,0])))) throw new Error('Downloaded Noto Sans Bengali font failed TrueType validation.');
 if (outputName==='OFL.txt'&&!data.toString('utf8').includes('SIL OPEN FONT LICENSE Version 1.1')) throw new Error('Noto Sans Bengali SIL OFL 1.1 license text is missing or invalid.');
 await writeFile(resolve(fontDir,outputName),data);
 console.log('Bundled licensed Noto Sans Bengali asset: assets/fonts/'+outputName);
}

await cp(resolve('node_modules/html2canvas/dist/html2canvas.min.js'), resolve(web, 'html2canvas.min.js'));
console.log('Bundled: html2canvas.min.js (offline payslip PNG renderer)');
for (const asset of assets) {
  try {
    await cp(resolve(root, asset), resolve(web, asset));
    console.log(`Bundled: ${asset}`);
  } catch (error) {
    if (asset !== 'daily-quran-offline.json') throw error;
    await writeFile(resolve(web, asset), JSON.stringify({ok:true,days:0,items:[]}), 'utf8');
    console.warn('Offline Quran pack unavailable during this build; app retains its last cached reading and live archive fetch.');
  }
}

const appVersion = (process.env.APP_VERSION || (await readFile(resolve(root, 'VERSION'), 'utf8'))).trim();
if (!/^[0-9]+[.][0-9]+(?:[.][0-9]+)?$/.test(appVersion)) throw new Error(`Invalid VERSION file: ${appVersion}`);
const releaseTag = process.env.APP_RELEASE_TAG || `v${appVersion}.0`;
const indexPath = resolve(web, 'index.html');
const html = await readFile(indexPath, 'utf8');
const releaseTagPattern = /(<meta name="app-release-tag" content=")[^"]*(")/i;
if (!releaseTagPattern.test(html)) throw new Error('APK release tag meta tag is missing from index.html');
const versionedHtml = html
  .replace(releaseTagPattern, `$1${releaseTag}$2`)
  .replace(/(<meta name="app-version" content=")[^"]*(">)/, `$1${appVersion}$2`)
  .replace(/<title>[^<]*<\/title>/, `<title>স্মার্ট স্যালারি — ${appVersion}</title>`);
await writeFile(indexPath, versionedHtml, 'utf8');
console.log(`Embedded app version ${appVersion} and native APK release tag ${releaseTag}`);
console.log('Local Android web bundle is ready (no remote server URL is required for app shell).');
