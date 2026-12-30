#!/usr/bin/env node
// Emaki E8-04 签名与覆盖升级验证：
//   1) 旧 debug-key 签名包（E8-03 release 冒烟副本）无法被正式签名 RC 覆盖（签名不同 → 系统拒绝，不混装）；
//   2) 同签名旧版本 0.9.9（versionCode 9999）→ 1.0.0-rc.1（versionCode 1000001）覆盖安装后数据保留
//      （引导同意状态、导入的下载任务仍存在，firstInstallTime 不变、lastUpdateTime 更新）。
//
// 环境变量：EMAKI_ADB、EMAKI_SERIAL、EMAKI_APK、EMAKI_PREV_APK、EMAKI_DEBUG_SIGNED_APK、EMAKI_SAMPLE、EMAKI_UPGRADE_OUT
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const ADB = process.env.EMAKI_ADB || 'adb';
const SERIAL = process.env.EMAKI_SERIAL || 'emulator-5554';
const PKG = 'com.emaki.app';
const DEBUG_PKG = 'com.emaki.app.debug';
const VERSION_PROPERTIES = (() => {
  const map = {};
  for (const line of fs.readFileSync(path.join(ROOT, 'version.properties'), 'utf8').split(/\r?\n/)) {
    const match = /^([A-Za-z]+)=(.*)$/.exec(line.trim());
    if (match) map[match[1]] = match[2].trim();
  }
  return map;
})();
const EXPECTED_VERSION = process.env.EMAKI_EXPECTED_VERSION || VERSION_PROPERTIES.versionName;
const EXPECTED_CODE = process.env.EMAKI_EXPECTED_CODE || VERSION_PROPERTIES.versionCode;
const RC_APK = path.resolve(
  ROOT,
  process.env.EMAKI_APK || `build/e8_04_rc/emaki-${EXPECTED_VERSION}-${EXPECTED_CODE}.apk`,
);
const PREV_APK = path.resolve(ROOT, process.env.EMAKI_PREV_APK || 'build/e8_04_rc/emaki-0.9.9-9999.apk');
const PREV_VERSION = process.env.EMAKI_PREV_VERSION || '0.9.9';
const PREV_CODE = process.env.EMAKI_PREV_CODE || '9999';
const OLD_SIGNED_APK = path.resolve(ROOT, process.env.EMAKI_DEBUG_SIGNED_APK || 'build/e8_03_release_signed.apk');
const SAMPLE = path.resolve(ROOT, process.env.EMAKI_SAMPLE || 'build/e8_04_rc/emaki_rc_smoke.cbz');
const SAMPLE_NAME = 'emaki_rc_smoke.cbz';
const OUT = path.resolve(ROOT, process.env.EMAKI_UPGRADE_OUT || 'build/e8_04_rc/upgrade');

fs.rmSync(OUT, { recursive: true, force: true });
fs.mkdirSync(OUT, { recursive: true });

let screen = { width: 900, height: 1600 };
const results = [];
const screenshots = [];
const evidence = {};
let stepIndex = 0;

function sleep(ms) {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
}

function runAdb(args, { timeout = 60000 } = {}) {
  return execFileSync(ADB, ['-s', SERIAL, ...args], {
    encoding: 'utf8',
    maxBuffer: 64 * 1024 * 1024,
    timeout,
    stdio: ['ignore', 'pipe', 'pipe'],
  });
}

function tryAdb(args, opts) {
  try {
    return { ok: true, output: runAdb(args, opts) };
  } catch (error) {
    const stdout = error && error.stdout ? String(error.stdout) : '';
    const stderr = error && error.stderr ? String(error.stderr) : '';
    const message = error && error.message ? String(error.message) : String(error);
    return { ok: false, output: `${stdout}\n${stderr}\n${message}`.trim() };
  }
}

function shell(cmd, timeout = 30000) {
  return runAdb(['shell', cmd], { timeout });
}

function shellNoFail(cmd, timeout = 30000) {
  const result = tryAdb(['shell', cmd], { timeout });
  return result.output;
}

function decodeXml(value) {
  return value
    .replace(/&#10;/g, '\n')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&amp;/g, '&');
}

function dumpUi() {
  let xml = '';
  for (let attempt = 0; attempt < 2; attempt++) {
    shellNoFail('rm -f /data/local/tmp/window.xml; uiautomator dump /data/local/tmp/window.xml >/dev/null 2>&1', 15000);
    const cat = tryAdb(['exec-out', 'cat', '/data/local/tmp/window.xml']);
    xml = cat.ok ? cat.output : '';
    if (xml.includes('<hierarchy')) break;
    sleep(250);
  }
  if (!xml.includes('<hierarchy')) return [];
  const nodes = [];
  for (const match of xml.matchAll(/<node\b([^>]*)>/g)) {
    const attrs = {};
    for (const attr of match[1].matchAll(/([\w-]+)="([^"]*)"/g)) attrs[attr[1]] = decodeXml(attr[2]);
    const bounds = /\[(\d+),(\d+)\]\[(\d+),(\d+)\]/.exec(attrs.bounds || '');
    if (!bounds) continue;
    const [x1, y1, x2, y2] = bounds.slice(1).map(Number);
    nodes.push({
      text: attrs.text || '',
      desc: attrs['content-desc'] || '',
      bounds: [x1, y1, x2, y2],
      x: Math.round((x1 + x2) / 2),
      y: Math.round((y1 + y2) / 2),
    });
  }
  if (nodes.length > 0) {
    const root = nodes.reduce((best, node) => {
      const area = (node.bounds[2] - node.bounds[0]) * (node.bounds[3] - node.bounds[1]);
      const bestArea = (best.bounds[2] - best.bounds[0]) * (best.bounds[3] - best.bounds[1]);
      return area > bestArea ? node : best;
    }, nodes[0]);
    screen = { width: root.bounds[2] - root.bounds[0], height: root.bounds[3] - root.bounds[1] };
  }
  return nodes;
}

function summary(nodes) {
  const items = [];
  for (const node of nodes) {
    if (node.text) items.push(node.text);
    if (node.desc && node.desc !== node.text) items.push(`<${node.desc}>`);
  }
  return [...new Set(items)].join(' | ').slice(0, 4000);
}

function selectNode(nodes, target, opts = {}) {
  const { exact = false, where = 'any', field = 'any' } = opts;
  const hits = nodes.filter((node) => {
    const values = field === 'text' ? [node.text] : field === 'desc' ? [node.desc] : [node.text, node.desc];
    if (!values.some((value) => (exact ? value === target : value.includes(target)))) return false;
    if (where === 'top' && node.y > screen.height * 0.28) return false;
    if (where === 'bottom' && node.y < screen.height * 0.7) return false;
    if (where === 'center' && (node.y < screen.height * 0.12 || node.y > screen.height * 0.88)) return false;
    return true;
  });
  if (hits.length === 0) return null;
  hits.sort((a, b) => {
    const rank = (node) => (node.text === target ? 4 : 0) + (node.desc === target ? 3 : 0);
    return rank(b) - rank(a);
  });
  return hits[0];
}

function waitFor(target, timeoutMs = 15000, opts = {}) {
  const deadline = Date.now() + timeoutMs;
  let nodes = [];
  while (Date.now() < deadline) {
    nodes = dumpUi();
    const node = selectNode(nodes, target, opts);
    if (node) return node;
    sleep(300);
  }
  throw new Error(`timeout waiting for "${target}"\nvisible: ${summary(nodes)}`);
}

function waitForAny(targets, timeoutMs = 15000, opts = {}) {
  const deadline = Date.now() + timeoutMs;
  let nodes = [];
  while (Date.now() < deadline) {
    nodes = dumpUi();
    for (const target of targets) {
      const node = selectNode(nodes, target, opts);
      if (node) return node;
    }
    sleep(300);
  }
  throw new Error(`timeout waiting for any of [${targets.join(', ')}]\nvisible: ${summary(nodes)}`);
}

function tapNode(node) {
  shellNoFail(`input tap ${node.x} ${node.y}`);
  sleep(600);
}

function tapText(target, opts = {}, timeoutMs = 15000) {
  const node = waitFor(target, timeoutMs, opts);
  console.log(`  tap "${target}" @${node.x},${node.y}`);
  tapNode(node);
  return node;
}

function screenshot(name) {
  const remote = '/sdcard/emaki_upgrade.png';
  shellNoFail(`screencap -p ${remote}`);
  const data = execFileSync(ADB, ['-s', SERIAL, 'exec-out', 'cat', remote], { maxBuffer: 64 * 1024 * 1024, timeout: 30000 });
  fs.writeFileSync(path.join(OUT, `${name}.png`), data);
  screenshots.push(`${name}.png`);
  console.log(`  screenshot ${name}.png (${data.length} bytes)`);
}

function assert(condition, message) {
  if (!condition) throw new Error(message);
}

function step(name, fn) {
  stepIndex += 1;
  const started = Date.now();
  try {
    const detail = fn();
    results.push({ name, status: 'pass', durationMs: Date.now() - started, detail: detail || '' });
    console.log(`PASS ${String(stepIndex).padStart(2, '0')}_${name}${detail ? ` — ${detail}` : ''}`);
  } catch (error) {
    const message = error && error.message ? error.message : String(error);
    results.push({ name, status: 'fail', durationMs: Date.now() - started, error: message });
    console.error(`FAIL ${String(stepIndex).padStart(2, '0')}_${name}: ${message}`);
    try {
      screenshot(`FAIL_${name}`);
      fs.writeFileSync(path.join(OUT, `FAIL_${name}_ui.txt`), summary(dumpUi()));
    } catch {
      // best-effort diagnostics
    }
    throw error;
  }
}

function uninstall(pkg) {
  tryAdb(['uninstall', pkg], { timeout: 60000 });
}

function isInstalled(pkg) {
  return shellNoFail(`pm list packages ${pkg}`)
    .split(/\r?\n/)
    .map((line) => line.trim())
    .includes(`package:${pkg}`);
}

function packageInfo() {
  const output = shell(`dumpsys package ${PKG} | grep -E "versionName=|versionCode=|firstInstallTime=|lastUpdateTime="`);
  const lines = output.split(/\r?\n/);
  const afterEquals = (key) => {
    const line = lines.find((candidate) => candidate.includes(`${key}=`));
    return line ? line.slice(line.indexOf(`${key}=`) + key.length + 1).trim() : '';
  };
  const versionName = (/versionName=([^\s]+)/.exec(output) || [])[1] || '';
  const versionCode = (/versionCode=(\d+)/.exec(output) || [])[1] || '';
  return {
    versionName,
    versionCode,
    firstInstallTime: afterEquals('firstInstallTime'),
    lastUpdateTime: afterEquals('lastUpdateTime'),
    raw: output.trim(),
  };
}

function findDrawerMenu(nodes = dumpUi()) {
  return nodes.find((node) => (node.desc || '').includes('打开导航抽屉'));
}

function drawerVisible(nodes = dumpUi()) {
  return nodes.some((node) => node.text === '浏览' || node.text === '书库' || node.text === '账户');
}

function openDrawer() {
  const deadline = Date.now() + 12000;
  while (Date.now() < deadline) {
    if (drawerVisible()) return;
    const menu = findDrawerMenu();
    if (menu) {
      tapNode(menu);
    } else {
      shellNoFail(`input swipe 4 ${Math.round(screen.height * 0.5)} ${Math.round(screen.width * 0.7)} ${Math.round(screen.height * 0.5)} 280`);
    }
    sleep(900);
  }
  throw new Error(`drawer did not open
visible: ${summary(dumpUi())}`);
}

// E9-05/D-48: top-level navigation moved from bottom tabs to the left drawer.
function goTab(label) {
  openDrawer();
  let node = selectNode(dumpUi(), label, { exact: true });
  for (let i = 0; node === null && i < 5; i++) {
    const x = Math.min(Math.round(screen.width * 0.5), 300);
    shellNoFail(`input swipe ${x} ${Math.round(screen.height * 0.72)} ${x} ${Math.round(screen.height * 0.3)} 300`);
    sleep(600);
    node = selectNode(dumpUi(), label, { exact: true });
  }
  assert(node, `drawer item "${label}" not reachable\nvisible: ${summary(dumpUi())}`);
  console.log(`  tap drawer "${label}" @${node.x},${node.y}`);
  tapNode(node);
  sleep(900);
}

function pickFile(fileName) {
  const deadline = Date.now() + 30000;
  let triedDrawer = false;
  let triedDownloadsRoot = false;
  while (Date.now() < deadline) {
    const nodes = dumpUi();
    const file = nodes.find((node) => node.text === fileName || node.text.endsWith(fileName));
    if (file) {
      console.log(`  pick "${fileName}" @${file.x},${file.y}`);
      tapNode(file);
      sleep(1400);
      return;
    }
    const hasSidebar = nodes.some((node) => node.text === '最近' || /^PJ\d+$/.test(node.text) || node.text === '内部存储');
    if (!hasSidebar && !triedDrawer) {
      const drawer = nodes.find((node) => /显示根目录|show roots|根目录/i.test(node.desc));
      if (drawer) {
        console.log('  documentsui open roots drawer');
        tapNode(drawer);
        triedDrawer = true;
        sleep(900);
        continue;
      }
    }
    if (!triedDownloadsRoot) {
      const downloadsRoot = nodes.find((node) => node.text === '下载' && node.x < screen.width * 0.6);
      if (downloadsRoot) {
        console.log('  documentsui navigate via sidebar "下载"');
        tapNode(downloadsRoot);
        triedDownloadsRoot = true;
        sleep(1000);
        continue;
      }
    }
    sleep(500);
  }
  throw new Error(`file ${fileName} not found in DocumentsUI\nvisible: ${summary(dumpUi())}`);
}

function completeOnboarding() {
  waitFor('欢迎来到 Emaki', 25000);
  tapText('我已年满 18 周岁，并同意使用条款与隐私说明', { exact: false });
  tapText('同意并继续');
  waitFor('选择站点', 10000);
  tapText('下一步', { exact: true });
  waitFor('选择外观', 10000);
  tapText('Paper', { exact: true });
  tapText('下一步', { exact: true });
  waitFor('隐私与安全', 10000);
  tapText('完成', { exact: true });
  waitFor('GALLERY · FOLIO', 20000, { where: 'top' });
}

function main() {
  console.log(`rc apk: ${RC_APK}`);
  console.log(`prev apk: ${PREV_APK}`);
  console.log(`old signed apk (debug key): ${OLD_SIGNED_APK}`);
  console.log(`out: ${OUT}`);

  step('prepare_device', () => {
    shellNoFail('input keyevent KEYCODE_WAKEUP');
    shellNoFail('wm dismiss-keyguard');
    shellNoFail('svc power stayon true');
    shellNoFail('settings put global http_proxy :0');
    tryAdb(['reverse', '--remove', 'tcp:7890']);
    shell('settings put system accelerometer_rotation 0');
    shell('settings put system user_rotation 0');
    shell('settings put system font_scale 1.0');
    shell('wm size reset');
    shell('wm density 320');
    sleep(1800);
    return 'portrait 450dp Compact, proxy cleared';
  });

  step('reject_foreign_signature_overwrite', () => {
    uninstall(PKG);
    uninstall(DEBUG_PKG);
    sleep(500);
    const oldInstall = tryAdb(['install', OLD_SIGNED_APK], { timeout: 120000 });
    assert(oldInstall.ok && oldInstall.output.includes('Success'), `failed to install E8-03 debug-key signed APK: ${oldInstall.output}`);
    evidence.oldSignedPackage = packageInfo();
    const overwrite = tryAdb(['install', '-r', RC_APK], { timeout: 120000 });
    evidence.foreignOverwriteOutput = overwrite.output.trim();
    // adb may exit 0 while still reporting Failure[...] on streamed installs; judge by the output.
    assert(
      /INSTALL_FAILED_UPDATE_INCOMPATIBLE|signatures do not match/i.test(overwrite.output),
      `expected RC to be rejected over a debug-key signed build, got: ${overwrite.output}`,
    );
    assert(isInstalled(PKG), 'old package should remain installed after rejected overwrite');
    const after = packageInfo();
    assert(after.versionName !== EXPECTED_VERSION, `old package was replaced unexpectedly: ${after.versionName}`);
    screenshot('01_foreign_signature_rejected');
    return `E8-03 debug-key signed build (${evidence.oldSignedPackage.versionName}/${evidence.oldSignedPackage.versionCode}) kept; RC overwrite rejected: ${evidence.foreignOverwriteOutput.split('\n').pop()}`;
  });

  step('previous_version_seed_data', () => {
    uninstall(PKG);
    sleep(500);
    const install = tryAdb(['install', PREV_APK], { timeout: 120000 });
    assert(install.ok && install.output.includes('Success'), `failed to install previous APK: ${install.output}`);
    sleep(800);
    const before = packageInfo();
    evidence.beforeUpgrade = before;
    assert(
      before.versionName === PREV_VERSION && before.versionCode === PREV_CODE,
      `unexpected previous version (expected ${PREV_VERSION}/${PREV_CODE}): ${before.raw}`,
    );
    runAdb(['push', SAMPLE, `/sdcard/Download/${SAMPLE_NAME}`], { timeout: 60000 });
    shellNoFail('logcat -b all -c');
    shellNoFail(`am force-stop ${PKG}`);
    shellNoFail(`am start -W -n ${PKG}/com.emaki.app.MainActivity`);
    completeOnboarding();
    sleep(1200);
    goTab('下载');
    waitFor('暂无下载任务', 12000);
    tapText('更多', { where: 'top', exact: true, field: 'desc' });
    waitFor('下载操作', 10000);
    tapText('导入本地/归档', { exact: true });
    sleep(1600);
    pickFile(SAMPLE_NAME);
    waitFor('Emaki RC Smoke', 25000);
    sleep(1200);
    screenshot('02_prev_version_with_imported_task');
    shellNoFail(`am force-stop ${PKG}`);
    return `${PREV_VERSION}/${PREV_CODE} onboarded + imported "${'Emaki RC Smoke'}" (firstInstall=${before.firstInstallTime})`;
  });

  step('same_signature_upgrade_preserves_data', () => {
    const upgrade = tryAdb(['install', '-r', RC_APK], { timeout: 120000 });
    evidence.upgradeOutput = upgrade.output.trim();
    assert(upgrade.ok && upgrade.output.includes('Success'), `upgrade install failed: ${upgrade.output}`);
    sleep(800);
    const after = packageInfo();
    evidence.afterUpgrade = after;
    assert(after.versionName === EXPECTED_VERSION && after.versionCode === EXPECTED_CODE, `unexpected upgraded version: ${after.raw}`);
    assert(
      after.firstInstallTime === evidence.beforeUpgrade.firstInstallTime,
      `firstInstallTime changed: ${evidence.beforeUpgrade.firstInstallTime} -> ${after.firstInstallTime}`,
    );
    assert(
      after.lastUpdateTime !== evidence.beforeUpgrade.lastUpdateTime,
      `lastUpdateTime did not change: ${after.lastUpdateTime}`,
    );
    shellNoFail(`am start -W -n ${PKG}/com.emaki.app.MainActivity`);
    waitFor('GALLERY · FOLIO', 20000, { where: 'top' });
    sleep(1500);
    const landing = dumpUi();
    assert(!landing.some((node) => node.text.includes('欢迎来到 Emaki')), 'onboarding re-appeared after upgrade (consent not preserved)');
    screenshot('03_upgraded_relaunch_skips_onboarding');
    goTab('下载');
    waitFor('Emaki RC Smoke', 12000);
    screenshot('04_upgraded_downloads_task_persisted');
    return `upgraded to ${after.versionName}/${after.versionCode}; firstInstallTime unchanged (${after.firstInstallTime}), lastUpdateTime updated; consent + imported task preserved`;
  });

  step('cleanup_device', () => {
    shellNoFail(`pm clear ${PKG}`);
    shellNoFail(`rm -f /sdcard/Download/${SAMPLE_NAME}`);
    shellNoFail('settings put system accelerometer_rotation 1');
    shellNoFail('settings put system user_rotation 0');
    shellNoFail('wm density reset');
    shellNoFail('wm size reset');
    sleep(600);
    return 'device restored; RC remains installed with cleared data';
  });
}

const startedAt = new Date().toISOString();
let failure = null;
try {
  main();
} catch (error) {
  failure = error;
}
const summaryDoc = {
  status: failure ? 'fail' : 'pass',
  startedAt,
  finishedAt: new Date().toISOString(),
  serial: SERIAL,
  rcApk: RC_APK,
  prevApk: PREV_APK,
  results,
  evidence,
  screenshots,
  error: failure ? String(failure.message || failure) : null,
};
fs.writeFileSync(path.join(OUT, 'summary.json'), JSON.stringify(summaryDoc, null, 2));
console.log(`\n=== ${summaryDoc.status.toUpperCase()} === ${results.filter((r) => r.status === 'pass').length}/${results.length} steps`);
if (failure) {
  console.error(failure.stack || failure);
  process.exit(1);
}
