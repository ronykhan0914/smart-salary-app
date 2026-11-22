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

const releaseTag = process.env.APP_RELEASE_TAG || 'v1.0.0';
const indexPath = resolve(web, 'index.html');
let html = await readFile(indexPath, 'utf8');

// Accept both the repository's placeholder and versioned source HTML files
// (for example the supplied v9.18 file, which already contains v1.0.125).
const placeholder = '__SMART_SALARY_RELEASE_TAG__';
if (html.includes(placeholder)) {
  html = html.replaceAll(placeholder, releaseTag);
} else {
  const meta = /(<meta\\s+name=["']app-release-tag["']\\s+content=["'])[^"']*(["']\\s*\\/?\\s*>)/i;
  if (!meta.test(html)) {
    throw new Error('App release tag meta element or placeholder is missing from index.html');
  }
  html = html.replace(meta, `$1${releaseTag}$2`);
}

await writeFile(indexPath, html, 'utf8');
console.log(`Embedded native APK release tag: ${releaseTag}`);
console.log('Local Android web bundle is ready (no remote server URL is required for app shell).');
