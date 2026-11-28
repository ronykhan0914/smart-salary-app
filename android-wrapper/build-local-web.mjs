import { cp, mkdir, readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

const root = resolve('..');
const web = resolve('web');
const assets = [
  'index.html',
  'admin.html',
  'daily.html',
  'api-config.js',
  'manifest.webmanifest',
  'sw.js',
  'Ronykhan_Salaryapp_launcher_1.png',
  'Ronykhan_Salaryapp_launcher_2.png',
  'allahu-akbar.mp3'
];

await mkdir(web, { recursive: true });
for (const asset of assets) {
  await cp(resolve(root, asset), resolve(web, asset));
  console.log(`Bundled: ${asset}`);
}

const appVersion = (process.env.APP_VERSION || (await readFile(resolve(root, 'VERSION'), 'utf8'))).trim();
if (!/^[0-9]+[.][0-9]+(?:[.][0-9]+)?$/.test(appVersion)) throw new Error(`Invalid VERSION file: ${appVersion}`);
const releaseTag = process.env.APP_RELEASE_TAG || `v${appVersion}.0`;
const indexPath = resolve(web, 'index.html');
const html = await readFile(indexPath, 'utf8');
if (!html.includes('__SMART_SALARY_RELEASE_TAG__')) throw new Error('APK release tag placeholder is missing from index.html');
const versionedHtml = html
  .replaceAll('__SMART_SALARY_RELEASE_TAG__', releaseTag)
  .replace(/(<meta name="app-version" content=")[^"]*(">)/, `$1${appVersion}$2`)
  .replace(/<title>[^<]*<\/title>/, `<title>স্মার্ট স্যালারি — ${appVersion}</title>`)
  .replace(/(<span id="splashVersionText">)[^<]*(<\/span>)/, `$1v${appVersion}$2`);
if (!versionedHtml.includes(`content="${releaseTag}"`) ||
    !versionedHtml.includes(`content="${appVersion}"`) ||
    !versionedHtml.includes(`<span id="splashVersionText">v${appVersion}</span>`)) {
  throw new Error('The current release version was not fully embedded in the app UI.');
}
await writeFile(indexPath, versionedHtml, 'utf8');
console.log(`Embedded app version ${appVersion} and native APK release tag ${releaseTag}`);
console.log('Local Android web bundle is ready (no remote server URL is required for app shell).');
