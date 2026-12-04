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
await mkdir(resolve(web, 'vendor'), { recursive: true });
await cp(resolve('node_modules/html2canvas/dist/html2canvas.min.js'), resolve(web, 'vendor/html2canvas.min.js'));
await cp(resolve(root, 'android-wrapper/final-fixes.js'), resolve(web, 'final-fixes.js'));
console.log('Bundled local html2canvas renderer and final Android UI/export repair.');
for (const asset of assets) {
  await cp(resolve(root, asset), resolve(web, asset));
  console.log(`Bundled: ${asset}`);
}

const appVersion = (process.env.APP_VERSION || (await readFile(resolve(root, 'VERSION'), 'utf8'))).trim();
if (!/^[0-9]+[.][0-9]+(?:[.][0-9]+)?$/.test(appVersion)) throw new Error(`Invalid VERSION file: ${appVersion}`);
const releaseTag = process.env.APP_RELEASE_TAG || `v${appVersion}.0`;
const indexPath = resolve(web, 'index.html');
const html = await readFile(indexPath, 'utf8');
const releaseTagPattern = /(<meta name="app-release-tag" content=")[^"]*(")/i;
if (!releaseTagPattern.test(html)) throw new Error('APK release tag meta tag is missing from index.html');
let versionedHtml = html
  .replace(releaseTagPattern, `$1${releaseTag}$2`)
  .replace(/(<meta name="app-version" content=")[^"]*(">)/, `$1${appVersion}$2`)
  .replace(/<title>[^<]*<\/title>/, `<title>স্মার্ট স্যালারি — ${appVersion}</title>`);
const localRuntime = '<script src="./vendor/html2canvas.min.js"></script>\n<script src="./final-fixes.js"></script>\n';
if (!versionedHtml.includes('./vendor/html2canvas.min.js')) {
  const bodyClose = versionedHtml.toLowerCase().lastIndexOf('</body>');
  if (bodyClose < 0) throw new Error('index.html is missing its closing body tag');
  // Use the final document closing tag, not </body> text embedded in print HTML strings.
  versionedHtml = versionedHtml.slice(0, bodyClose) + localRuntime + versionedHtml.slice(bodyClose);
}
await writeFile(indexPath, versionedHtml, 'utf8');
console.log(`Embedded app version ${appVersion} and native APK release tag ${releaseTag}`);
console.log('Local Android web bundle is ready (no remote server URL is required for app shell).');
