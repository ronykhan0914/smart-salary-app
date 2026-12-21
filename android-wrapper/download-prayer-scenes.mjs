import { mkdir, writeFile, stat } from 'node:fs/promises';
import path from 'node:path';

const scenes = [
  { key: 'fajr', author: 'Dario Jud', title: 'Sunrise illuminates a beautiful mountain lake landscape', page: 'https://unsplash.com/photos/sunrise-illuminates-a-beautiful-mountain-lake-landscape-ho8wv6inVJA', photo: 'photo-1745750747042-6610300e74ab' },
  { key: 'dhuhr', author: 'Dennis Zhang', title: 'A wide river flows through a grassy landscape with trees', page: 'https://unsplash.com/photos/a-wide-river-flows-through-a-grassy-landscape-with-trees-B8BFZMh0t9g', photo: 'photo-1754956042967-334f1a7572db' },
  { key: 'asr', author: 'Samuel Holland', title: 'Golden hour light on a distant forest and field', page: 'https://unsplash.com/photos/golden-hour-light-on-a-distant-forest-and-field-cfRA_jvwfZU', photo: 'photo-1777217847037-eab17cc9fba7' },
  { key: 'maghrib', author: 'Anna Goncharova', title: 'Sunset over the horizon', page: 'https://unsplash.com/photos/sunset-over-the-horizon-7T82oogMxpg', photo: 'photo-1459972852868-eb71408684ec' },
  { key: 'isha', author: 'Caleb Jack', title: 'Starry night sky above a forested mountain landscape', page: 'https://unsplash.com/photos/starry-night-sky-above-a-forested-mountain-landscape-TghGN--ibwc', photo: 'photo-1665334267636-28f783482cba' }
];

const output = path.resolve('android/app/src/main/assets/public/prayer-scenes');
await mkdir(output, { recursive: true });
for (const scene of scenes) {
  const url = `https://images.unsplash.com/${scene.photo}?fit=crop&fm=jpg&w=1080&h=1920&q=80`;
  const response = await fetch(url, { headers: { Accept: 'image/jpeg', 'User-Agent': 'SmartSalaryAndroidBuild/1.0' } });
  if (!response.ok) throw new Error(`Prayer scene ${scene.key} download failed: HTTP ${response.status}`);
  const type = response.headers.get('content-type') || '';
  if (!type.toLowerCase().includes('image/')) throw new Error(`Prayer scene ${scene.key} returned non-image content: ${type}`);
  const bytes = Buffer.from(await response.arrayBuffer());
  if (bytes.length < 20000) throw new Error(`Prayer scene ${scene.key} is unexpectedly small: ${bytes.length} bytes`);
  const destination = path.join(output, `${scene.key}.jpg`);
  await writeFile(destination, bytes);
  const saved = await stat(destination);
  if (saved.size !== bytes.length) throw new Error(`Prayer scene ${scene.key} failed disk verification`);
  console.log(`PASS: bundled ${scene.key} natural photo (${saved.size} bytes)`);
}
await writeFile(path.join(output, 'credits.json'), JSON.stringify({ license: 'Unsplash License', scenes }, null, 2) + '\n', 'utf8');
console.log('PASS: all five prayer-specific photographic backgrounds are bundled for offline alarm display.');
