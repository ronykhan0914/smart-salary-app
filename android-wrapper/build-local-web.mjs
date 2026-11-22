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
const html = await readFile(indexPath, 'utf8');
if (!html.includes('__SMART_SALARY_RELEASE_TAG__')) throw new Error('APK release tag placeholder is missing from index.html');
await writeFile(indexPath, html.replaceAll('__SMART_SALARY_RELEASE_TAG__', releaseTag), 'utf8');
console.log(`Embedded native APK release tag: ${releaseTag}`);
console.log('Local Android web bundle is ready (no remote server URL is required for app shell).');
