#!/usr/bin/env node
// Emaki E8-04 RC 冒烟自动化（adb + uiautomator dump + screencap，不依赖 instrumentation）。
//
// 覆盖：干净安装 / 首启引导 / Compact 真实画廊 feed（经代理）/ 左侧抽屉导航与边界页 /
//       账号与 WebView 官方登录页 / 搜索真实结果 / 本地 CBZ 导入→任务队列 /
//       设置（导出对话框、完整备份 SAF 导出/恢复、存储、关于版本号、站点与网络）/
//       冷启动与热启动深链（含恶意链接拒绝）/ 进程死亡恢复 / 横屏 Expanded 双栏：
//       下载任务详情→离线阅读对开 / 设置与关于 / 200% 字体 / 冷启动耗时 / crash 扫描。
//       E9-05/D-48 起顶层导航为左侧抽屉（融合头部菜单按钮），不再有底部 tab /「更多」页。
//
// 真实站点流量需要 HTTPS 代理：设置 EMAKI_PROXY_PORT（例如 7890），脚本会建立
// `adb reverse tcp:<port> tcp:<port>` 并把设备的全局 http_proxy 指向 127.0.0.1:<port>
//（对应宿主机 127.0.0.1:<port> 的本地代理），结束时恢复设备代理与显示设置。
//
// 用法：EMAKI_PROXY_PORT=7890 node tools/release/rc_smoke.mjs
// 其它环境变量：EMAKI_ADB、EMAKI_SERIAL、EMAKI_APK、EMAKI_SAMPLE、EMAKI_SMOKE_OUT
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
const PROXY_PORT = (process.env.EMAKI_PROXY_PORT || '').trim();
const PROXY_ENABLED = PROXY_PORT.length > 0;
const SEARCH_QUERY = process.env.EMAKI_SEARCH_QUERY || 'landscape';
const OUT = path.resolve(ROOT, process.env.EMAKI_SMOKE_OUT || 'build/e8_04_rc/smoke');
const APK = path.resolve(
  ROOT,
  process.env.EMAKI_APK || `build/e8_04_rc/emaki-${EXPECTED_VERSION}-${EXPECTED_CODE}.apk`,
);
const SAMPLE = path.resolve(ROOT, process.env.EMAKI_SAMPLE || 'build/e8_04_rc/emaki_rc_smoke.cbz');
const SAMPLE_NAME = 'emaki_rc_smoke.cbz';
const HOST_SHARED_DIR = (process.env.EMAKI_SHARED_DIR || 'D:/Documents/MuMu共享文件夹').replace(/\\/g, '/');

fs.rmSync(OUT, { recursive: true, force: true });
fs.mkdirSync(OUT, { recursive: true });

let screen = { width: 900, height: 1600 };
const results = [];
const screenshots = [];
const coldStarts = [];
let stepIndex = 0;
let backupFileName = '';
let backupHostPath = '';

function sleep(ms) {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
}

function runAdb(args, { timeout = 60000, encoding = 'utf8' } = {}) {
  return execFileSync(ADB, ['-s', SERIAL, ...args], {
    encoding,
    maxBuffer: 128 * 1024 * 1024,
    timeout,
    stdio: ['ignore', 'pipe', 'pipe'],
  });
}

function adb(...args) {
  return runAdb(args);
}

function shell(cmd, timeout = 30000) {
  return runAdb(['shell', cmd], { timeout });
}

function shellNoFail(cmd, timeout = 30000) {
  try {
    return shell(cmd, timeout);
  } catch {
    return '';
  }
}

function decodeXml(value) {
  return value
    .replace(/&#10;/g, '\n')
    .replace(/&#9;/g, '\t')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&amp;/g, '&');
}

function dumpUi() {
  let xml = '';
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      shell('rm -f /data/local/tmp/window.xml; uiautomator dump /data/local/tmp/window.xml >/dev/null 2>&1', 15000);
    } catch {
      // MuMu's uiautomator occasionally reports a signal after writing the dump; read it anyway.
    }
    try {
      xml = adb('exec-out', 'cat', '/data/local/tmp/window.xml');
    } catch {
      xml = '';
    }
    if (xml && xml.includes('<hierarchy')) break;
    sleep(250);
  }
  if (!xml || !xml.includes('<hierarchy')) return [];
  const nodes = [];
  for (const match of xml.matchAll(/<node\b([^>]*)>/g)) {
    const attrs = {};
    for (const attr of match[1].matchAll(/([\w-]+)="([^"]*)"/g)) {
      attrs[attr[1]] = decodeXml(attr[2]);
    }
    const bounds = /\[(\d+),(\d+)\]\[(\d+),(\d+)\]/.exec(attrs.bounds || '');
    if (!bounds) continue;
    const [x1, y1, x2, y2] = bounds.slice(1).map(Number);
    nodes.push({
      text: attrs.text || '',
      desc: attrs['content-desc'] || '',
      className: attrs.class || '',
      clickable: attrs.clickable === 'true',
      scrollable: attrs.scrollable === 'true',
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

function visibleSummary(nodes) {
  const items = [];
  for (const node of nodes) {
    if (node.text) items.push(node.text);
    if (node.desc && node.desc !== node.text) items.push(`<${node.desc}>`);
  }
  return [...new Set(items)].join(' | ').slice(0, 4000);
}

function matchesValue(value, target, exact) {
  if (!value) return false;
  return exact ? value === target : value.includes(target);
}

function selectNode(nodes, target, opts = {}) {
  const { exact = false, where = 'any', field = 'any' } = opts;
  const h = screen.height;
  const w = screen.width;
  const hits = nodes.filter((node) => {
    const values = field === 'text' ? [node.text] : field === 'desc' ? [node.desc] : [node.text, node.desc];
    if (!values.some((value) => matchesValue(value, target, exact))) return false;
    if (where === 'top' && node.y > h * 0.28) return false;
    if (where === 'bottom' && node.y < h * 0.7) return false;
    if (where === 'rail' && node.x > w * 0.16) return false;
    if (where === 'center' && (node.y < h * 0.12 || node.y > h * 0.88 || node.x < w * 0.12 || node.x > w * 0.88)) {
      return false;
    }
    return true;
  });
  if (hits.length === 0) return null;
  const rank = (node) => {
    let score = 0;
    if (node.text === target) score += 4;
    if (node.desc === target) score += 3;
    if (node.clickable) score += 1;
    return score;
  };
  hits.sort((a, b) => rank(b) - rank(a));
  return hits[0];
}

function waitForNode(target, timeoutMs = 15000, opts = {}) {
  const deadline = Date.now() + timeoutMs;
  let nodes = [];
  while (Date.now() < deadline) {
    nodes = dumpUi();
    const node = selectNode(nodes, target, opts);
    if (node) return node;
    sleep(300);
  }
  throw new Error(`timeout waiting for "${target}" (${JSON.stringify(opts)})\nvisible: ${visibleSummary(nodes)}`);
}

const waitForText = (target, timeoutMs = 15000, opts = {}) => waitForNode(target, timeoutMs, opts);
const waitForDesc = (target, timeoutMs = 15000, opts = {}) =>
  waitForNode(target, timeoutMs, { ...opts, field: 'desc' });

function waitForAnyText(targets, timeoutMs = 15000, opts = {}) {
  const deadline = Date.now() + timeoutMs;
  let nodes = [];
  while (Date.now() < deadline) {
    nodes = dumpUi();
    for (const target of targets) {
      const node = selectNode(nodes, target, opts);
      if (node) return { target, node, nodes };
    }
    sleep(300);
  }
  throw new Error(`timeout waiting for any of [${targets.join(', ')}]\nvisible: ${visibleSummary(nodes)}`);
}

function tapNode(node) {
  shell(`input tap ${node.x} ${node.y}`);
  sleep(550);
}

function tapText(target, opts = {}, timeoutMs = 15000) {
  const node = waitForText(target, timeoutMs, opts);
  console.log(`  tap "${target}" @${node.x},${node.y}`);
  tapNode(node);
  return node;
}

function tapDesc(target, opts = {}, timeoutMs = 15000) {
  const node = waitForDesc(target, timeoutMs, opts);
  console.log(`  tap <${target}> @${node.x},${node.y}`);
  tapNode(node);
  return node;
}

function ensureText(target, opts = {}, maxSwipes = 3) {
  let node = selectNode(dumpUi(), target, opts);
  for (let i = 0; node === null && i < maxSwipes; i++) {
    swipeUp(1);
    node = selectNode(dumpUi(), target, opts);
  }
  if (node === null) {
    throw new Error(`text "${target}" not reachable after ${maxSwipes} swipes\nvisible: ${visibleSummary(dumpUi())}`);
  }
  return node;
}

function pressBack() {
  shell('input keyevent 4');
  sleep(700);
}

function swipeUp(times = 1) {
  for (let i = 0; i < times; i++) {
    const x = Math.round(screen.width * 0.5);
    const y1 = Math.round(screen.height * 0.76);
    const y2 = Math.round(screen.height * 0.32);
    shell(`input swipe ${x} ${y1} ${x} ${y2} 350`);
    sleep(550);
  }
}

function swipeDown(times = 1) {
  for (let i = 0; i < times; i++) {
    const x = Math.round(screen.width * 0.5);
    const y1 = Math.round(screen.height * 0.32);
    const y2 = Math.round(screen.height * 0.76);
    shell(`input swipe ${x} ${y1} ${x} ${y2} 350`);
    sleep(550);
  }
}

function scrollToTopUntil(predicate, maxSwipes = 4) {
  for (let i = 0; i < maxSwipes; i++) {
    const nodes = dumpUi();
    if (predicate(nodes)) return nodes;
    swipeDown(1);
  }
  return dumpUi();
}

function screenshot(name) {
  const remote = '/sdcard/emaki_rc_smoke.png';
  shell(`screencap -p ${remote}`);
  const data = runAdb(['exec-out', 'cat', remote], { encoding: 'buffer' });
  fs.writeFileSync(path.join(OUT, `${name}.png`), data);
  screenshots.push(`${name}.png`);
  console.log(`  screenshot ${name}.png (${data.length} bytes)`);
}

function assert(condition, message) {
  if (!condition) throw new Error(message);
}

function step(name, fn) {
  stepIndex += 1;
  const label = `${String(stepIndex).padStart(2, '0')}_${name}`;
  const started = Date.now();
  try {
    const detail = fn();
    results.push({ name, status: 'pass', durationMs: Date.now() - started, detail: detail || '' });
    console.log(`PASS ${label}${detail ? ` — ${detail}` : ''}`);
    return detail;
  } catch (error) {
    const message = error && error.message ? error.message : String(error);
    results.push({ name, status: 'fail', durationMs: Date.now() - started, error: message });
    console.error(`FAIL ${label}: ${message}`);
    try {
      screenshot(`FAIL_${name}`);
      const nodes = dumpUi();
      fs.writeFileSync(path.join(OUT, `FAIL_${name}_ui.txt`), visibleSummary(nodes));
    } catch {
      // best-effort diagnostics only
    }
    throw error;
  }
}

function amStart(args) {
  // am start exits non-zero when no activity resolves (e.g. rejected malicious deep links); the
  // output is still what we want to inspect, so never throw here.
  const output = shellNoFail(`am start -W ${args}`, 30000);
  const total = /TotalTime:\s*(\d+)/.exec(output);
  const wait = /WaitTime:\s*(\d+)/.exec(output);
  return {
    output: output.trim(),
    totalTimeMs: total ? Number(total[1]) : null,
    waitTimeMs: wait ? Number(wait[1]) : null,
  };
}

function launchMain() {
  return amStart(`-n ${PKG}/com.emaki.app.MainActivity`);
}

function forceStop() {
  shell(`am force-stop ${PKG}`);
  sleep(500);
}

function isInstalled(pkg) {
  const output = shell(`pm list packages ${pkg}`);
  return output
    .split(/\r?\n/)
    .map((line) => line.trim())
    .includes(`package:${pkg}`);
}

function packageVersion() {
  const output = shell(`dumpsys package ${PKG} | grep -m2 -E "versionName=|versionCode="`);
  return output.trim();
}

function findDrawerMenu(nodes = dumpUi()) {
  return nodes.find((node) => (node.desc || '').includes('打开导航抽屉'));
}

function drawerVisible(nodes = dumpUi()) {
  return nodes.some((node) => node.text === '浏览' || node.text === '书库' || node.text === '账户');
}

function openDrawer() {
  // Retry: a tap during a frame transition can be swallowed, so re-check the menu button until
  // the drawer content is actually on screen.
  const deadline = Date.now() + 12000;
  while (Date.now() < deadline) {
    if (drawerVisible()) return;
    const menu = findDrawerMenu();
    if (menu) {
      tapNode(menu);
    } else {
      // Fallback: edge swipe from the left (only top-level destinations expose the drawer).
      shell(`input swipe 4 ${Math.round(screen.height * 0.5)} ${Math.round(screen.width * 0.7)} ${Math.round(screen.height * 0.5)} 280`);
    }
    sleep(900);
  }
  throw new Error(`drawer did not open
visible: ${visibleSummary(dumpUi())}`);
}

function scrollDrawerTo(label, maxSwipes = 5) {
  let node = selectNode(dumpUi(), label, { exact: true });
  for (let i = 0; node === null && i < maxSwipes; i++) {
    const x = Math.min(Math.round(screen.width * 0.5), 300);
    shell(`input swipe ${x} ${Math.round(screen.height * 0.72)} ${x} ${Math.round(screen.height * 0.3)} 300`);
    sleep(600);
    node = selectNode(dumpUi(), label, { exact: true });
  }
  return node;
}

// E9-05/D-48: phones and wide-short windows use the left drawer (10 top-level entries) instead of
// the old bottom tabs + More page; goTab opens the fused header menu button and taps the entry.
function goTab(label) {
  openDrawer();
  const node = scrollDrawerTo(label, 5);
  assert(node, `drawer item "${label}" not reachable\nvisible: ${visibleSummary(dumpUi())}`);
  console.log(`  tap drawer "${label}" @${node.x},${node.y}`);
  tapNode(node);
  sleep(900);
}

function tapEditText(timeoutMs = 10000) {
  const deadline = Date.now() + timeoutMs;
  let nodes = [];
  while (Date.now() < deadline) {
    nodes = dumpUi();
    const edit = nodes.find((node) => node.className.includes('EditText'));
    if (edit) {
      shell(`input tap ${edit.x} ${edit.y}`);
      sleep(450);
      return edit;
    }
    sleep(300);
  }
  throw new Error(`EditText not found\nvisible: ${visibleSummary(nodes)}`);
}

function dismissReaderGuideIfShown() {
  const guide = selectNode(dumpUi(), '开始阅读', { exact: true });
  if (guide) {
    console.log('  dismiss reader guide');
    tapNode(guide);
    sleep(600);
  }
}

function pickFileInDocumentsUi(fileName) {
  const deadline = Date.now() + 30000;
  let triedDrawer = false;
  let triedDownloadsRoot = false;
  let triedDeviceRoot = false;
  let triedDownloadFolder = false;
  let triedSharedScroll = false;
  while (Date.now() < deadline) {
    const nodes = dumpUi();
    const file = nodes.find((node) => node.text === fileName || node.text.endsWith(fileName));
    if (file) {
      console.log(`  pick "${fileName}" @${file.x},${file.y}`);
      tapNode(file);
      sleep(1400);
      return true;
    }
    if (!triedSharedScroll && nodes.some((node) => node.text.includes('上的文件'))) {
      // The backup file saved into the MuMu shared root can sit below the six default folders.
      swipeUp(1);
      triedSharedScroll = true;
      continue;
    }
    // MuMu's picker is a custom "MuMu 共享文件" DocumentsUI. Its sidebar (最近 / 下载 / <设备>)
    // is hidden behind the "显示根目录" drawer button; the device Downloads root holds pushed files.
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
    if (!triedDeviceRoot) {
      const deviceRoot = nodes.find((node) => /^PJ\d+$/.test(node.text) || node.text === '内部存储');
      if (deviceRoot) {
        console.log(`  documentsui navigate via device root "${deviceRoot.text}"`);
        tapNode(deviceRoot);
        triedDeviceRoot = true;
        sleep(1000);
        continue;
      }
    }
    if (triedDeviceRoot && !triedDownloadFolder) {
      const downloadFolder = nodes.find((node) => node.text === 'Download' || node.text === 'Downloads');
      if (downloadFolder) {
        console.log('  documentsui open Download folder');
        tapNode(downloadFolder);
        triedDownloadFolder = true;
        sleep(1000);
        continue;
      }
    }
    sleep(500);
  }
  const nodes = dumpUi();
  throw new Error(`file ${fileName} not found in DocumentsUI\nvisible: ${visibleSummary(nodes)}`);
}

function restoreProxy() {
  if (!PROXY_ENABLED) return;
  shellNoFail('settings put global http_proxy :0');
  shellNoFail('settings delete global global_http_proxy_host');
  shellNoFail('settings delete global global_http_proxy_port');
  try {
    adb('reverse', '--remove', `tcp:${PROXY_PORT}`);
  } catch {
    // reverse may already be gone
  }
}

function main() {
  const deviceInfo = {
    model: shell('getprop ro.product.model').trim(),
    sdk: shell('getprop ro.build.version.sdk').trim(),
    release: shell('getprop ro.build.version.release').trim(),
    locale: shell('getprop persist.sys.locale').trim(),
  };
  console.log(`device: ${JSON.stringify(deviceInfo)}`);
  console.log(`apk: ${APK}`);
  console.log(`out: ${OUT}`);
  console.log(`proxy: ${PROXY_ENABLED ? `127.0.0.1:${PROXY_PORT} via adb reverse` : 'disabled'}`);

  step('prepare_device', () => {
    shellNoFail('input keyevent KEYCODE_WAKEUP');
    shellNoFail('wm dismiss-keyguard');
    shellNoFail('svc power stayon true');
    shell('settings put system accelerometer_rotation 0');
    shell('settings put system user_rotation 0');
    shell('settings put system font_scale 1.0');
    shell('wm size reset');
    shell('wm density 320');
    if (PROXY_ENABLED) {
      runAdb(['reverse', `tcp:${PROXY_PORT}`, `tcp:${PROXY_PORT}`]);
      shell(`settings put global http_proxy 127.0.0.1:${PROXY_PORT}`);
    }
    shellNoFail('rm -f /sdcard/Download/emaki-backup-*.json');
    try {
      if (fs.existsSync(HOST_SHARED_DIR)) {
        for (const name of fs.readdirSync(HOST_SHARED_DIR)) {
          if (/^emaki-backup-.*\.json$/.test(name)) fs.rmSync(path.join(HOST_SHARED_DIR, name), { force: true });
        }
      }
    } catch {
      // best-effort cleanup of stale smoke backups
    }
    sleep(1800);
    const wm = shell('wm size; wm density').replace(/\r/g, '').trim().replace(/\n/g, ' / ');
    const proxy = PROXY_ENABLED ? shell('settings get global http_proxy').trim() : 'disabled';
    return `${wm}; proxy=${proxy}`;
  });

  step('clean_install_rc', () => {
    shellNoFail(`am force-stop ${PKG}`);
    try {
      adb('uninstall', DEBUG_PKG);
    } catch {
      // debug package not installed
    }
    try {
      adb('uninstall', PKG);
    } catch {
      // rc package not installed
    }
    sleep(600);
    assert(!isInstalled(DEBUG_PKG), 'debug package should not be installed');
    assert(!isInstalled(PKG), 'release package should be uninstalled before clean install');
    const installOut = runAdb(['install', APK], { timeout: 120000 }).trim();
    assert(installOut.includes('Success'), `adb install failed: ${installOut}`);
    sleep(1000);
    const version = packageVersion();
    assert(version.includes(`versionName=${EXPECTED_VERSION}`), `unexpected version: ${version}`);
    assert(version.includes(`versionCode=${EXPECTED_CODE}`), `unexpected versionCode: ${version}`);
    shell('logcat -b all -c');
    const packages = shell('pm list packages | grep emaki').replace(/\r/g, '').trim().replace(/\n/g, ', ');
    return `installed ${version.replace(/\s+/g, ' ')}; packages: ${packages}`;
  });

  step('onboarding_and_real_gallery_feed', () => {
    const start = launchMain();
    assert(start.totalTimeMs !== null, `am start output: ${start.output}`);
    coldStarts.push({ phase: 'first-launch-with-onboarding', totalTimeMs: start.totalTimeMs, waitTimeMs: start.waitTimeMs });
    waitForText('欢迎来到 Emaki', 25000);
    screenshot('01_onboarding_consent');
    tapText('我已年满 18 周岁，并同意使用条款与隐私说明', { exact: false });
    tapText('同意并继续');
    waitForText('选择站点', 10000);
    assert(dumpUi().some((node) => node.text.includes('E-Hentai')), 'E-Hentai option missing');
    screenshot('02_onboarding_site');
    tapText('下一步', { exact: true });
    waitForText('选择外观', 10000);
    screenshot('03_onboarding_appearance');
    tapText('Paper', { exact: true });
    tapText('下一步', { exact: true });
    waitForText('隐私与安全', 10000);
    screenshot('04_onboarding_privacy');
    tapText('完成', { exact: true });
    waitForText('GALLERY · FOLIO', 20000, { where: 'top' });
    if (PROXY_ENABLED) {
      const feed = waitForAnyText(['@', '加载失败', '重试'], 60000);
      assert(
        feed.target !== '加载失败' && feed.target !== '重试',
        `gallery feed failed with proxy\nvisible: ${visibleSummary(feed.nodes)}`,
      );
      assert(
        feed.target === '@',
        `gallery feed did not show real content\nvisible: ${visibleSummary(feed.nodes)}`,
      );
      sleep(1500);
      screenshot('05_compact_gallery_real_feed');
      const texts = dumpUi().map((node) => node.text).filter(Boolean);
      const uploader = texts.find((text) => /^@.*·.*页/.test(text)) || '';
      assert(uploader, `gallery feed lacks card text\nvisible: ${visibleSummary(dumpUi())}`);
      return `real gallery feed loaded via proxy (${uploader})`;
    }
    const landing = waitForAnyText(['加载失败', '搜索标题、标签、作者', '重试'], 45000);
    sleep(500);
    screenshot('05_gallery_landing_state');
    return `no proxy: landing state "${landing.target}"`;
  });

  step('compact_drawer_tabs_and_secondary_pages', () => {
    goTab('订阅');
    waitForText('登录后管理订阅', 12000);
    screenshot('06_compact_subscriptions_signed_out');
    goTab('收藏');
    waitForText('登录后查看收藏夹', 12000);
    screenshot('07_compact_favorites_signed_out');
    goTab('下载');
    waitForText('暂无下载任务', 12000);
    screenshot('08_compact_downloads_empty');

    // D-48: the left drawer hosts browse / library / account groups with ten top-level entries,
    // including the new Bookmarks entry; the fused header menu button opens it.
    openDrawer();
    waitForText('书签', 8000, { exact: true });
    waitForText('账号', 8000, { exact: true });
    screenshot('09_compact_drawer');
    const drawerNodes = dumpUi();
    assert(drawerNodes.some((node) => node.text === '浏览'), 'drawer browse group missing');
    assert(
      ['订阅', '热门', '排行榜', '收藏', '历史', '书签'].every((label) =>
        drawerNodes.some((node) => node.text === label),
      ),
      `drawer entries missing\nvisible: ${visibleSummary(drawerNodes)}`,
    );

    tapText('热门', { exact: true }, 10000);
    sleep(900);
    waitForText('LIBRARY · POPULAR', 15000);
    if (PROXY_ENABLED) {
      const popular = waitForAnyText(['条', '@', '无法加载热门'], 50000);
      assert(popular.target !== '无法加载热门', `popular failed with proxy\nvisible: ${visibleSummary(popular.nodes)}`);
      sleep(1200);
    } else {
      sleep(800);
    }
    screenshot('10_compact_popular');

    goTab('排行榜');
    waitForText('LIBRARY · TOPLIST', 15000);
    if (PROXY_ENABLED) {
      const toplist = waitForAnyText(['共 ', '@', '无法加载', '重试'], 50000);
      assert(
        toplist.target === '共 ' || toplist.target === '@',
        `toplist did not load with proxy\nvisible: ${visibleSummary(toplist.nodes)}`,
      );
      sleep(1000);
    } else {
      sleep(800);
    }
    screenshot('11_compact_toplist');

    goTab('历史');
    waitForText('暂无阅读历史', 12000);
    screenshot('12_compact_history_empty');
    goTab('画廊');
    waitForText('GALLERY · FOLIO', 10000, { where: 'top' });
    return 'subscriptions/favorites/downloads/drawer(10 entries)/popular/toplist/history reached';
  });

  step('account_and_weblogin', () => {
    goTab('账号');
    waitForText('登录与会话', 15000);
    assert(dumpUi().some((node) => node.text.includes('手动导入 Cookie')), 'manual cookie import entry missing');
    screenshot('13_compact_account_signed_out');
    tapText('网页登录', { exact: false }, 10000);
    waitForText('ACCOUNT · WEB LOGIN', 15000);
    sleep(PROXY_ENABLED ? 25000 : 6000);
    const nodes = dumpUi();
    const summary = visibleSummary(nodes);
    assert(!summary.includes('登录页面加载失败'), `web login failed to load\nvisible: ${summary}`);
    assert(!summary.includes('无法打开网页登录'), `webView unavailable\nvisible: ${summary}`);
    screenshot('14_compact_weblogin');
    pressBack();
    waitForText('登录与会话', 12000);
    goTab('画廊');
    return PROXY_ENABLED
      ? 'account page + WebView official login page loaded via proxy (Cloudflare challenge shown by site; no credentials used)'
      : 'account page + WebView login container opened offline without crash';
  });

  step('search_real_results', () => {
    waitForText('GALLERY · FOLIO', 10000, { where: 'top' });
    tapEditText(10000);
    sleep(600);
    shell(`input text ${SEARCH_QUERY}`);
    sleep(500);
    screenshot('15_compact_search_input');
    tapDesc('搜索', { where: 'top', exact: true });
    waitForAnyText(['退出搜索', '没有找到匹配的画廊', '加载失败'], 20000);
    let state;
    if (PROXY_ENABLED) {
      state = waitForAnyText(['共 ', '没有找到匹配的画廊', '加载失败'], 50000);
      assert(state.target !== '加载失败', `search failed with proxy\nvisible: ${visibleSummary(state.nodes)}`);
    } else {
      state = waitForAnyText(['加载失败', '没有找到匹配的画廊', '共 '], 30000);
    }
    sleep(800);
    screenshot('16_compact_search_result');
    for (let i = 0; i < 3; i++) {
      const exit = selectNode(dumpUi(), '退出搜索', { exact: true });
      if (!exit) break;
      tapNode(exit);
      sleep(1000);
    }
    assert(!selectNode(dumpUi(), '退出搜索', { exact: true }), 'search results did not exit');
    waitForText('GALLERY · FOLIO', 10000, { where: 'top' });
    return `search "${SEARCH_QUERY}" reached "${state.target}"`;
  });

  step('import_cbz_to_queue', () => {
    runAdb(['push', SAMPLE, `/sdcard/Download/${SAMPLE_NAME}`], { timeout: 60000 });
    shellNoFail(`am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/${SAMPLE_NAME}`);
    goTab('下载');
    waitForText('暂无下载任务', 10000);
    tapDesc('更多', { where: 'top', exact: true });
    waitForText('下载操作', 10000);
    screenshot('17_compact_downloads_more_sheet');
    tapText('导入本地/归档', { exact: true });
    sleep(1600);
    pickFileInDocumentsUi(SAMPLE_NAME);
    waitForAnyText(['已导入', 'Emaki RC Smoke', '正在导入本地归档'], 25000);
    waitForText('Emaki RC Smoke', 25000);
    sleep(1200);
    screenshot('18_compact_downloads_imported');
    const listNodes = dumpUi();
    assert(
      listNodes.some(
        (node) =>
          node.text.includes('已完成 · 216') ||
          node.desc.includes('任务已完成') ||
          node.text.includes('3 页'),
      ),
      `imported task card not marked completed\nvisible: ${visibleSummary(listNodes)}`,
    );
    // Task detail + offline reading is an Expanded-only pane in the E6-04 baseline scope; it is
    // exercised in the landscape step below. Compact keeps the imported task in the shared queue.
    return 'local CBZ imported; task card listed as completed (Compact has no detail pane by E6-04 scope)';
  });

  step('settings_advanced_backup_about', () => {
    goTab('设置');
    waitForAnyText(['搜索设置', 'EHVIEWER · SETTINGS', '通用'], 12000);
    screenshot('19_compact_settings_home');
    tapText('高级设置', { exact: false }, 10000);
    waitForText('导出设置', 10000);
    screenshot('20_compact_settings_advanced');

    tapText('导出设置', { exact: true });
    waitForText('复制到剪贴板', 8000);
    const exportNodes = dumpUi();
    assert(exportNodes.some((node) => node.text.includes('不含 Cookie')), 'export dialog description missing');
    screenshot('21_compact_settings_export_dialog');
    tapText('关闭', { exact: true }, 8000);
    sleep(500);

    // Full backup via SAF CreateDocument. MuMu's stock Downloads provider (MediaProvider) fails to
    // write app-created documents on this emulator (0-byte file + quota IOException); resetting the
    // picker's last location makes CreateDocument open the "MuMu 共享文件" provider, which works.
    shellNoFail('pm clear com.android.documentsui');
    ensureText('备份到文件', { exact: true });
    tapText('备份到文件', { exact: true }, 10000);
    sleep(1800);
    screenshot('22_compact_backup_create_document');
    const saveNodes = dumpUi();
    const saveButton =
      saveNodes.find((node) => node.text === 'SAVE' || node.text === '保存' || node.desc === 'Save' || node.desc === '保存') ||
      saveNodes.find((node) => /save/i.test(node.text) || /save/i.test(node.desc));
    if (saveButton) {
      console.log(`  documentsui save via "${saveButton.text || saveButton.desc}"`);
      tapNode(saveButton);
      sleep(1800);
    } else {
      shell('input keyevent 66');
      sleep(1800);
    }
    const afterSave = waitForAnyText(['备份已导出到所选文件。', '导出备份失败，未写入文件。'], 15000);
    assert(afterSave.target === '备份已导出到所选文件。', `backup export did not confirm: "${afterSave.target}"`);
    screenshot('23_compact_backup_exported');
    const backupPath = (() => {
      // MuMu's DocumentsUI is a host-shared file picker; the file lands in the shared folder.
      try {
        if (fs.existsSync(HOST_SHARED_DIR)) {
          const candidates = fs
            .readdirSync(HOST_SHARED_DIR)
            .filter((name) => /^emaki-backup-.*\.json$/.test(name))
            .sort();
          if (candidates.length > 0) return `${HOST_SHARED_DIR}/${candidates[candidates.length - 1]}`;
        }
      } catch {
        // fall through to device-side discovery
      }
      const listed = shellNoFail(
        "find /sdcard/Download /sdcard/Documents /sdcard/Android/data -maxdepth 2 -name 'emaki-backup-*.json' 2>/dev/null",
      )
        .replace(/\r/g, '')
        .trim();
      const first = listed
        .split(/\n/)
        .filter(Boolean)
        .sort()
        .pop();
      if (first) return first;
      const downloadList = shell('ls -t /sdcard/Download').replace(/\r/g, '').trim().split(/\n/).filter(Boolean);
      const name =
        downloadList.find((candidate) => /emaki.*\.json$/i.test(candidate)) ||
        downloadList.find((candidate) => candidate.endsWith('.json')) ||
        '';
      return name ? `/sdcard/Download/${name}` : '';
    })();
    assert(backupPath, 'backup file not found in MuMu shared folder or /sdcard/Download');
    backupHostPath = backupPath.startsWith(HOST_SHARED_DIR) ? backupPath : '';
    backupFileName = backupPath.split('/').pop();
    const backupHead = backupHostPath
      ? fs.readFileSync(backupHostPath, 'utf8').slice(0, 220)
      : shell(`head -c 220 '${backupPath}'`);
    assert(backupHead.includes('emaki.backup'), `backup file does not look like emaki.backup: ${backupHead}`);

    // Restore the same backup file: picker → confirm dialog → merge notice.
    ensureText('从备份文件恢复', { exact: true });
    tapText('从备份文件恢复', { exact: true }, 10000);
    sleep(1800);
    pickFileInDocumentsUi(backupFileName);
    waitForText('校验并恢复', 12000);
    screenshot('24_compact_backup_restore_confirm');
    tapText('校验并恢复', { exact: true });
    const restored = waitForAnyText(['备份已恢复：', '恢复失败', '校验和不匹配', '不是有效的 Emaki 备份文件'], 15000);
    assert(restored.target.startsWith('备份已恢复：'), `backup restore failed: ${restored.target}`);
    screenshot('25_compact_backup_restored');

    // Storage card + clear-cache confirm (view only, then cancel).
    swipeUp(3);
    screenshot('26_compact_settings_advanced_storage');
    const bottomNodes = dumpUi();
    assert(
      bottomNodes.some(
        (node) => node.text.includes('占用统计') || node.text.includes('存储管理') || node.text.includes('清理孤儿下载文件'),
      ),
      `storage section not reachable by scrolling\nvisible: ${visibleSummary(bottomNodes)}`,
    );
    if (selectNode(dumpUi(), '清空缓存', { exact: true })) {
      tapText('清空缓存', { exact: true });
      waitForAnyText(['清空缓存？'], 8000);
      if (dumpUi().some((node) => node.text === '取消')) {
        screenshot('27_compact_clear_cache_confirm');
        tapText('取消', { exact: true });
        sleep(500);
      }
    }

    pressBack();
    sleep(800);
    waitForAnyText(['搜索设置', '通用', '关于 Emaki'], 10000);
    if (!dumpUi().some((node) => node.text === '关于 Emaki')) {
      goTab('设置');
    }
    ensureText('关于 Emaki', { exact: false });
    tapText('关于 Emaki', { exact: false }, 10000);
    waitForText('版本号', 12000);
    const aboutNodes = scrollToTopUntil(
      (nodes) =>
        nodes.some((node) => node.text.includes(EXPECTED_VERSION)) &&
        nodes.some((node) => node.text.includes(EXPECTED_CODE)) &&
        nodes.some((node) => node.text.includes('Release')),
    );
    assert(
      aboutNodes.some((node) => node.text.includes(EXPECTED_VERSION)),
      `about page missing version ${EXPECTED_VERSION}\nvisible: ${visibleSummary(aboutNodes)}`,
    );
    assert(aboutNodes.some((node) => node.text.includes(EXPECTED_CODE)), 'about page missing versionCode');
    assert(aboutNodes.some((node) => node.text.includes('Release')), 'about page missing Release build type');
    screenshot('28_compact_settings_about');
    swipeUp(2);
    screenshot('29_compact_settings_about_licenses');

    pressBack();
    sleep(800);
    // Settings home groups network controls under the 网络与主机 row (E7-02 IA; 站点与网络 is a
    // section kicker on home, not a row — tap the real row instead).
    if (!dumpUi().some((node) => node.text === '网络与主机')) {
      goTab('设置');
    }
    ensureText('网络与主机', { exact: true });
    tapText('网络与主机', { exact: true }, 10000);
    waitForAnyText(['代理模式', '连接诊断', '站点、图片源、DoH、Hosts、代理与连接诊断；修改后按新策略重建客户端。'], 10000);
    sleep(PROXY_ENABLED ? 3000 : 800);
    screenshot('30_compact_settings_site_network');
    // Network & hosts is a pushed settings subpage (back button, no drawer menu): leave it first.
    pressBack();
    sleep(700);
    goTab('画廊');
    return `export dialog, SAF backup/restore (${backupFileName}), storage card, about=${EXPECTED_VERSION}+${EXPECTED_CODE} (Release), site/network visited`;
  });

  step('cold_deep_link_and_malicious_links', () => {
    forceStop();
    const link = 'https://e-hentai.org/g/123456/abcdef1234/';
    const start = amStart(`-a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "${link}" -p ${PKG}`);
    assert(/Status:\s*ok/i.test(start.output) || /Activity:/.test(start.output), `deep link did not start activity: ${start.output}`);
    const state = waitForAnyText(['画廊详情', '加载失败', '重试', '画廊不可用', '需要登录'], 35000);
    sleep(1500);
    screenshot('31_compact_cold_deeplink');
    const badLinks = [
      'https://e-hentai.org@evil.example/g/123456/abcdef1234/',
      'https://e-hentai.org:8443/g/123456/abcdef1234/',
      'https://evil.example/g/123456/abcdef1234/',
    ];
    for (const bad of badLinks) {
      const out = amStart(`-a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "${bad}" -p ${PKG}`);
      sleep(900);
      assert(!/FATAL EXCEPTION/.test(shellNoFail('logcat -d -b crash | tail -40')), `crash after malicious link ${bad}`);
      assert(
        /com\.emaki\.app/.test(shellNoFail('dumpsys window | grep -m1 mCurrentFocus')),
        `app lost focus after ${bad}: ${out.output}`,
      );
    }
    screenshot('32_compact_after_malicious_links');
    pressBack();
    sleep(800);
    if (!dumpUi().some((node) => node.text === '画廊')) {
      pressBack();
      sleep(700);
    }
    return `cold deep link opened detail state "${state.target}"; ${badLinks.length} rejected links kept app alive`;
  });

  step('hot_deep_link_via_onnewintent', () => {
    const link = 'https://e-hentai.org/g/223344/aabbccdd11/';
    amStart(`-a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "${link}" -p ${PKG}`);
    sleep(1200);
    const state = waitForAnyText(['画廊详情', '加载失败', '重试', '画廊不可用', '需要登录'], 35000);
    sleep(1000);
    screenshot('33_compact_hot_deeplink');
    pressBack();
    sleep(800);
    return `onNewIntent deep link pushed detail route while app was running (state "${state.target}")`;
  });

  step('process_death_recovery', () => {
    goTab('设置');
    waitForAnyText(['搜索设置', '通用'], 10000);
    forceStop();
    const start = launchMain();
    coldStarts.push({ phase: 'relaunch-after-force-stop', totalTimeMs: start.totalTimeMs, waitTimeMs: start.waitTimeMs });
    waitForText('GALLERY · FOLIO', 20000, { where: 'top' });
    sleep(1500);
    const nodes = dumpUi();
    assert(!nodes.some((node) => node.text.includes('欢迎来到 Emaki')), 'onboarding shown again after process death');
    screenshot('34_compact_relaunch_after_force_stop');
    goTab('下载');
    waitForText('Emaki RC Smoke', 12000);
    screenshot('35_compact_downloads_persisted_after_force_stop');
    return 'relaunch skipped onboarding and restored imported download task from Room/files';
  });

  step('expanded_landscape_dual_pane_and_spread', () => {
    shell('settings put system user_rotation 1');
    // Pin 240dpi instead of `wm density reset`: MuMu's physical density is 320, which would make
    // 1600×900 px a 800×450dp Medium window; 240dpi yields the 1066×600dp Expanded viewport
    // (wide-short: two-pane content with the left drawer instead of a rail).
    shell('wm density 240');
    sleep(2600);
    const landscapeNodes = dumpUi();
    const dims = `${screen.width}x${screen.height}`;
    assert(screen.width > screen.height, `expected landscape display, got ${dims}\nvisible: ${visibleSummary(landscapeNodes)}`);
    waitForText('Emaki RC Smoke', 15000);
    waitForText('阅读', 15000, { exact: true });
    screenshot('36_expanded_downloads_detail');
    tapText('阅读', { exact: true });
    waitForAnyText(['离线阅读 · 已下载全部 3 页', '阅读手势', '1 / 3', '正在加载第 1 页…'], 20000);
    sleep(900);
    dismissReaderGuideIfShown();
    let firstSpread = true;
    try {
      waitForText('1 / 3', 6000);
    } catch {
      firstSpread = false;
    }
    screenshot('37_expanded_reader_spread_page1');
    let spreadAdvanced = false;
    try {
      shell(`input tap ${Math.round(screen.width * 0.12)} ${Math.round(screen.height * 0.5)}`);
      sleep(1000);
      waitForText('2–3 / 3', 7000);
      spreadAdvanced = true;
    } catch {
      spreadAdvanced = false;
    }
    screenshot('38_expanded_reader_spread_next');
    pressBack();
    sleep(900);

    // Wide-short landscape (1066×600dp) keeps the two-pane settings layout but uses the left
    // drawer instead of a rail (D-47/D-48), so navigate through the fused header menu button.
    goTab('设置');
    waitForAnyText(['搜索设置', 'EHVIEWER · SETTINGS', '通用'], 12000);
    screenshot('39_expanded_settings_dual_pane');
    const settingsNodes = dumpUi();
    assert(settingsNodes.some((node) => node.text === '高级设置'), 'expanded settings categories missing');
    // Language switch regression (rc.1 crashed with "No ActivityResultRegistryOwner" whenever a
    // non-system in-app language was active, because LocalContext was unwrapped for owners):
    // switch to English while Settings is composed, verify Settings survives, then switch back.
    tapText('通用', { exact: true }, 10000);
    sleep(800);
    for (let i = 0; i < 3; i++) {
      if (dumpUi().some((node) => node.text === 'English')) break;
      shell(
        `input swipe ${Math.round(screen.width * 0.7)} ${Math.round(screen.height * 0.75)} ` +
          `${Math.round(screen.width * 0.7)} ${Math.round(screen.height * 0.25)} 300`,
      );
      sleep(700);
    }
    tapText('English', { exact: true }, 10000);
    sleep(1300);
    waitForAnyText(['General', 'Advanced', 'About Emaki', 'Settings'], 10000);
    screenshot('39b_expanded_settings_english');
    tapText('简体中文', { exact: true }, 10000);
    sleep(1300);
    waitForAnyText(['通用', '高级设置', '关于 Emaki'], 10000);
    tapText('高级设置', { exact: true }, 10000);
    waitForText('导出设置', 10000);
    screenshot('40_expanded_settings_advanced');
    tapText('关于 Emaki', { exact: false }, 10000);
    waitForText('版本号', 12000);
    const expandedAboutNodes = scrollToTopUntil((nodes) => nodes.some((node) => node.text.includes(EXPECTED_VERSION)));
    assert(expandedAboutNodes.some((node) => node.text.includes(EXPECTED_VERSION)), 'expanded about missing version');
    screenshot('41_expanded_settings_about');

    shell('settings put system user_rotation 0');
    shell('wm density 320');
    sleep(2400);
    return `landscape ${dims}: downloads detail, offline reader spread (firstSpread=${firstSpread}, advanced=${spreadAdvanced}), dual-pane settings/language-switch(EN↔ZH_CN)/advanced/about`;
  });

  step('font_scale_200_percent', () => {
    shell('settings put system font_scale 2.0');
    sleep(2400);
    // Leave the pushed About page until a top-level destination (drawer menu button visible).
    for (let i = 0; i < 3; i++) {
      if (findDrawerMenu()) break;
      pressBack();
      sleep(700);
    }
    if (!selectNode(dumpUi(), '搜索设置', { exact: false }) && !selectNode(dumpUi(), '通用', { exact: true })) {
      goTab('设置');
    }
    waitForAnyText(['搜索设置', '通用'], 12000);
    screenshot('42_font200_settings_home');
    ensureText('关于 Emaki', { exact: false }, 3);
    tapText('关于 Emaki', { exact: false }, 10000);
    waitForText('版本号', 12000);
    screenshot('43_font200_settings_about');
    shell('settings put system font_scale 1.0');
    sleep(1600);
    for (let i = 0; i < 3; i++) {
      if (findDrawerMenu()) break;
      pressBack();
      sleep(700);
    }
    goTab('画廊');
    waitForText('GALLERY · FOLIO', 12000, { where: 'top' });
    return '200% font rendered settings/about without crash';
  });

  step('cold_start_measurements', () => {
    shell('settings put system font_scale 1.0');
    const runs = [];
    for (let i = 0; i < 3; i++) {
      forceStop();
      const start = launchMain();
      assert(start.totalTimeMs !== null, `am start output: ${start.output}`);
      runs.push({ totalTimeMs: start.totalTimeMs, waitTimeMs: start.waitTimeMs });
      sleep(1500);
    }
    const sorted = runs.map((run) => run.totalTimeMs).sort((a, b) => a - b);
    coldStarts.push({ phase: 'rc-cold-start', runs, medianMs: sorted[1] });
    waitForText('GALLERY · FOLIO', 15000, { where: 'top' });
    return `runs=${runs.map((run) => run.totalTimeMs).join('/')} ms, median=${sorted[1]} ms`;
  });

  step('crash_scan', () => {
    const crash = shell('logcat -d -b crash');
    const full = shell('logcat -d');
    fs.writeFileSync(path.join(OUT, 'logcat_crash.txt'), crash);
    fs.writeFileSync(path.join(OUT, 'logcat_full.txt'), full);
    const appFatal = /FATAL EXCEPTION[\s\S]{0,400}Process: com\.emaki\.app/.test(full);
    assert(!appFatal, `FATAL EXCEPTION for com.emaki.app found in logcat (see ${path.join(OUT, 'logcat_crash.txt')})`);
    const anyFatal = /FATAL EXCEPTION/.test(crash) || /FATAL EXCEPTION/.test(full);
    if (anyFatal) console.log('  note: FATAL EXCEPTION lines exist for other processes; com.emaki.app clean');
    const anr = /ANR in com\.emaki\.app/.test(full);
    assert(!anr, 'ANR in com.emaki.app found in logcat');
    const ours = full
      .split(/\r?\n/)
      .filter((line) => /com\.emaki/.test(line) && /ClassNotFound|NoSuchMethod|NoSuchField|VerifyError|IllegalAccessError/.test(line));
    assert(ours.length === 0, `R8 runtime errors: ${ours.join(' | ')}`);
    return `com.emaki.app FATAL 0, ANR 0, R8 runtime error lines 0 (other-process FATAL lines present=${anyFatal})`;
  });

  step('cleanup_device', () => {
    restoreProxy();
    shellNoFail('settings put system font_scale 1.0');
    shellNoFail('settings put system user_rotation 0');
    shellNoFail('settings put system accelerometer_rotation 1');
    shellNoFail('wm density reset');
    shellNoFail('wm size reset');
    shellNoFail(`pm clear ${PKG}`);
    shellNoFail(`rm -f /sdcard/Download/${SAMPLE_NAME}`);
    if (backupFileName) shellNoFail(`rm -f /sdcard/Download/${backupFileName}`);
    if (backupHostPath) {
      try {
        fs.rmSync(backupHostPath, { force: true });
      } catch {
        // best-effort host cleanup
      }
    }
    sleep(800);
    return 'device proxy/display/font restored; app data cleared; smoke files removed from /sdcard/Download';
  });
}

const startedAt = new Date().toISOString();
let failure = null;
try {
  main();
} catch (error) {
  failure = error;
}
const finishedAt = new Date().toISOString();
restoreProxy();
const summary = {
  status: failure ? 'fail' : 'pass',
  startedAt,
  finishedAt,
  serial: SERIAL,
  apk: APK,
  version: EXPECTED_VERSION,
  versionCode: EXPECTED_CODE,
  proxy: PROXY_ENABLED ? `127.0.0.1:${PROXY_PORT} (adb reverse)` : null,
  device: {
    model: (() => { try { return shell('getprop ro.product.model').trim(); } catch { return ''; } })(),
    sdk: (() => { try { return shell('getprop ro.build.version.sdk').trim(); } catch { return ''; } })(),
    release: (() => { try { return shell('getprop ro.build.version.release').trim(); } catch { return ''; } })(),
  },
  results,
  coldStarts,
  screenshots,
  error: failure ? String(failure.message || failure) : null,
};
fs.writeFileSync(path.join(OUT, 'summary.json'), JSON.stringify(summary, null, 2));
console.log(`\n=== ${summary.status.toUpperCase()} === ${results.filter((r) => r.status === 'pass').length}/${results.length} steps, ${screenshots.length} screenshots`);
if (failure) {
  console.error(failure.stack || failure);
  process.exit(1);
}
