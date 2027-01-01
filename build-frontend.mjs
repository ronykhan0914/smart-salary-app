import { mkdir, copyFile, readFile, writeFile } from 'node:fs/promises';

const files = [
  'index.html',
  'privacy.html',
  'terms.html',
  'admin.html',
  'daily.html',
  'daily-amal.html',
  'namaz-module.js',
  'performance-lite.js',
  'performance-lite.css',
  'api-config.js',
  'manifest.webmanifest',
  'sw.js',
  'Ronykhan_Salaryapp_launcher_1.png',
  'Ronykhan_Salaryapp_launcher_2.png',
  'allahu-akbar.mp3'
];

await mkdir('public', { recursive: true });
for (const file of files) {
  await copyFile(file, `public/${file}`);
  console.log(`Published asset: ${file}`);
}
const appVersion = (await readFile('VERSION', 'utf8')).trim();
if (!/^[0-9]+\.[0-9]+(?:\.[0-9]+)?$/.test(appVersion)) throw new Error('VERSION file contains an invalid app version');
const indexPath = 'public/index.html';
let indexHtml = await readFile(indexPath, 'utf8');
indexHtml = indexHtml
  .replace(/(<meta name="app-version" content=")[^"]*(">)/, '$1' + appVersion + '$2')
  .replace(/<title>[^<]*<\/title>/, '<title>স্মার্ট স্যালারি — ' + appVersion + '</title>');
await writeFile(indexPath, indexHtml, 'utf8');
console.log('Published Smart Salary version ' + appVersion + '; daily.html is included for notification deep links.');
console.log('Frontend-only build complete. Backend/database files are not copied.');
