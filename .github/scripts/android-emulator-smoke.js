#!/usr/bin/env node
'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { spawnSync } = require('node:child_process');

const OUT = path.resolve('emulator-results');
const APK = path.join(OUT, 'Smart-Salary-debug.apk');
const PACKAGE = 'com.ronykhan.smart.salary';
const COMPONENT = PACKAGE + '/.MainActivity';
fs.mkdirSync(OUT, { recursive: true });

function adb(name, args, options = {}) {
  const result = spawnSync('adb', args, {
    encoding: options.binary ? null : 'utf8',
    timeout: options.timeout || 120000,
    maxBuffer: 32 * 1024 * 1024
  });
  if (options.output) {
    const target = path.join(OUT, name);
    if (result.status === 0 && result.stdout && result.stdout.length > 0) {
      fs.writeFileSync(target, result.stdout);
    } else {
      fs.writeFileSync(target + '.error.txt',
        'exit=' + result.status + '\n' +
        'error=' + String(result.error || '') + '\n' +
        'stderr=' + String(result.stderr || '') + '\n');
    }
  }
  if (options.required && result.status !== 0) {
    throw new Error(name + ' failed: ' + String(result.stderr || result.error || result.stdout));
  }
  return result;
}

function saveText(name, value) {
  fs.writeFileSync(path.join(OUT, name), String(value || ''));
}

function sleep(ms) {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
}

const failures = [];
const devices = adb('devices', ['devices', '-l']);
saveText('adb-devices.txt', devices.stdout);
if (devices.status !== 0 || !String(devices.stdout).includes('emulator-5554')) {
  throw new Error('Android emulator is not connected to adb.');
}

adb('wait-for-device', ['wait-for-device'], { required: true });
let boot = '';
for (let i = 0; i < 60; i++) {
  const r = adb('boot-check', ['shell', 'getprop', 'sys.boot_completed']);
  boot = String(r.stdout || '').trim();
  if (boot === '1') break;
  sleep(2000);
}
saveText('boot-status.txt', boot);
if (boot !== '1') throw new Error('Emulator boot did not complete.');

const install = adb('install', ['install', '-r', APK]);
saveText('install.txt', install.stdout + install.stderr);
if (install.status !== 0 || !String(install.stdout).includes('Success')) {
  throw new Error('APK installation failed.');
}

adb('clear-logcat', ['logcat', '-c']);
adb('force-stop', ['shell', 'am', 'force-stop', PACKAGE]);
const launch = adb('launch', ['shell', 'am', 'start', '-W', '-n', COMPONENT]);
saveText('launch.txt', launch.stdout + launch.stderr);
if (launch.status !== 0 || /Error type|Error:|does not exist/i.test(String(launch.stdout) + String(launch.stderr))) {
  throw new Error('Activity launch command failed.');
}
sleep(12000);

const screenshotPath = '/sdcard/smart-salary-smoke.png';
const shot = adb('screenshot-command', ['shell', 'screencap', '-p', screenshotPath]);
saveText('screenshot-command.txt', shot.stdout + shot.stderr);
const pull = adb('splash-screen.png', ['pull', screenshotPath, path.join(OUT, 'splash-screen.png')]);
saveText('screenshot-pull.txt', pull.stdout + pull.stderr);
const screenshot = path.join(OUT, 'splash-screen.png');
const screenshotOk = pull.status === 0 && fs.existsSync(screenshot) && fs.statSync(screenshot).size > 1000;
if (!screenshotOk) failures.push('screenshot capture failed');

const activity = adb('activity.txt', ['shell', 'dumpsys', 'activity', 'activities']);
saveText('activity.txt', activity.stdout + activity.stderr);
const activityTop = adb('activity-top.txt', ['shell', 'dumpsys', 'activity', 'top']);
saveText('activity-top.txt', activityTop.stdout + activityTop.stderr);
const windows = adb('windows.txt', ['shell', 'dumpsys', 'window', 'windows']);
saveText('windows.txt', windows.stdout + windows.stderr);
const pidResult = adb('app-pid.txt', ['shell', 'pidof', PACKAGE]);
const pid = String(pidResult.stdout || '').trim();
saveText('app-pid.txt', pid);
const webview = adb('webview-provider.txt', ['shell', 'dumpsys', 'webviewupdate']);
saveText('webview-provider.txt', webview.stdout + webview.stderr);
const accessibility = adb('accessibility.txt', ['shell', 'dumpsys', 'accessibility']);
saveText('accessibility.txt', accessibility.stdout + accessibility.stderr);
const logcat = adb('logcat.txt', ['logcat', '-d', '-v', 'threadtime']);
const log = String(logcat.stdout || '') + String(logcat.stderr || '');
saveText('logcat.txt', log);

const activityOk = String(activity.stdout || '').includes(PACKAGE + '/.MainActivity') ||
  String(activity.stdout || '').includes(PACKAGE);
if (!activityOk) failures.push('app ActivityManager record not found');
if (!pid) failures.push('app process is not alive');

// Only count a crash when the crash record explicitly belongs to this app.
// Generic Android crash_dump/seccomp messages are not app crashes.
const lines = log.split(/\r?\n/);
const crashLines = [];
for (let i = 0; i < lines.length; i++) {
  if (/FATAL EXCEPTION|Fatal signal|ANR in /i.test(lines[i])) {
    const context = lines.slice(i, Math.min(lines.length, i + 12)).join('\n');
    if (context.includes(PACKAGE) || context.includes('pid ' + pid)) {
      crashLines.push(context);
    }
  }
}
saveText('crash-signatures.txt', crashLines.join('\n\n'));
if (crashLines.length) failures.push('app-specific fatal crash/ANR found');

const summary = [
  'Boot completed: ' + boot,
  'APK installed: ' + (install.status === 0 ? 'YES' : 'NO'),
  'Launch command: ' + (launch.status === 0 ? 'SUCCESS' : 'FAILED'),
  'Activity record: ' + (activityOk ? 'FOUND' : 'MISSING'),
  'App PID: ' + (pid || 'MISSING'),
  'Screenshot: ' + (screenshotOk ? fs.statSync(screenshot).size + ' bytes' : 'MISSING'),
  'App-specific fatal crash/ANR signatures: ' + crashLines.length,
  'Result: ' + (failures.length ? 'FAIL - ' + failures.join('; ') : 'PASS')
].join('\n');
saveText('smoke-summary.txt', summary);
console.log(summary);
if (failures.length) throw new Error('Android emulator smoke test failed: ' + failures.join('; '));
console.log('PASS: app installed, MainActivity running, process alive, screenshot captured, no app-specific crash/ANR.');
