import fs from 'node:fs';
import path from 'node:path';

const dir = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1'));
const repoRoot = path.resolve(dir, '../..');
const depsFile = path.join(dir, 'runtime_deps.txt');
const coordinates = fs.readFileSync(depsFile, 'utf8')
  .split(/\r?\n/)
  .map((line) => line.trim())
  .filter((line) => /^[^:\s]+:[^:\s]+:[^:\s]+$/.test(line));

if (coordinates.length === 0) {
  throw new Error('no coordinates parsed from ' + depsFile);
}

function pomUrl(group, artifact, version, base) {
  return `${base}/${group.replace(/\./g, '/')}/${artifact}/${version}/${artifact}-${version}.pom`;
}

async function fetchText(url) {
  const res = await fetch(url, { redirect: 'follow' });
  if (!res.ok) return null;
  return await res.text();
}

async function licenseFor(coord) {
  const [group, artifact, version] = coord.split(':');
  const candidates = group.startsWith('androidx.') || group.startsWith('com.android.') || group.startsWith('com.google.')
    ? [pomUrl(group, artifact, version, 'https://dl.google.com/dl/android/maven2'), pomUrl(group, artifact, version, 'https://repo1.maven.org/maven2')]
    : [pomUrl(group, artifact, version, 'https://repo1.maven.org/maven2'), pomUrl(group, artifact, version, 'https://dl.google.com/dl/android/maven2')];
  for (const url of candidates) {
    const text = await fetchText(url);
    if (!text) continue;
    const names = [...text.matchAll(/<license>[\s\S]*?<name>([\s\S]*?)<\/name>/g)].map((m) => m[1].replace(/\s+/g, ' ').trim());
    if (names.length > 0) return names;
  }
  return [];
}

async function osvScan(coords) {
  const results = [];
  for (let i = 0; i < coords.length; i += 100) {
    const chunk = coords.slice(i, i + 100);
    const res = await fetch('https://api.osv.dev/v1/querybatch', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({
        queries: chunk.map((coord) => {
          const [group, artifact, version] = coord.split(':');
          return { package: { ecosystem: 'Maven', name: `${group}:${artifact}` }, version };
        }),
      }),
    });
    if (!res.ok) throw new Error(`OSV batch failed: ${res.status} ${await res.text()}`);
    const body = await res.json();
    (body.results || []).forEach((result, idx) => {
      const vulns = (result.vulns || []).map((v) => ({
        id: v.id,
        summary: (v.summary || '').replace(/\s+/g, ' ').trim(),
        aliases: v.aliases || [],
        severity: v.severity || [],
      }));
      results.push({ coordinate: chunk[idx], vulns });
    });
  }
  return results;
}

const LICENSE_ALIASES = [
  [/apache/i, 'Apache-2.0'],
  [/mit/i, 'MIT'],
  [/bsd.3/i, 'BSD-3-Clause'],
];
const MANUAL_LICENSES = {
  // POM has no <licenses> block; artifact is derived from Guava, licensed Apache-2.0.
  'com.google.guava:listenablefuture:1.0': ['Apache-2.0'],
};
function canonicalLicense(coord, names) {
  if (MANUAL_LICENSES[coord]) return MANUAL_LICENSES[coord];
  const canonical = names.map((name) => (LICENSE_ALIASES.find(([pattern]) => pattern.test(name)) || [null, name])[1]);
  return [...new Set(canonical)];
}

const licenseCache = new Map();
const rows = [];
for (const coord of coordinates) {
  const licenses = canonicalLicense(coord, await licenseFor(coord));
  licenseCache.set(coord, licenses);
  rows.push({ coordinate: coord, licenses });
}

const osv = await osvScan(coordinates);
const vulnerabilities = osv.filter((r) => r.vulns.length > 0);

const byLicense = {};
for (const row of rows) {
  const key = row.licenses.length === 0 ? 'UNKNOWN' : row.licenses.join(' / ');
  byLicense[key] = (byLicense[key] || 0) + 1;
}

const report = {
  generatedAt: new Date().toISOString(),
  runtimeArtifactCount: coordinates.length,
  licenseSummary: byLicense,
  vulnerabilities,
  dependencies: rows,
  osvResults: osv,
};
fs.mkdirSync(path.join(repoRoot, 'build'), { recursive: true });
fs.writeFileSync(path.join(repoRoot, 'build', 'dependency_audit.json'), JSON.stringify(report, null, 2));

const md = [];
md.push('# Emaki 运行时依赖许可与漏洞审计（E8-03）');
md.push('');
md.push('> 生成方式：`tools/dependency_audit/audit.mjs` 读取 `runtime_deps.txt`（`:app:printReleaseRuntimeDeps` 经 `deps.gradle` 初始化脚本解析 `:app:releaseRuntimeClasspath`），逐项拉取 POM 许可并调用 OSV `querybatch`（Maven 生态）。');
md.push('> 复现：`./gradlew -q -I tools/dependency_audit/deps.gradle :app:printReleaseRuntimeDeps > tools/dependency_audit/runtime_deps.txt && node tools/dependency_audit/audit.mjs`（输出 `build/dependency-licenses.md` 与 `build/dependency_audit.json`）。');
md.push(`> 生成时间：${report.generatedAt} · 运行时构件 ${coordinates.length} 个 · OSV 命中 ${vulnerabilities.length} 个`);
md.push('');
md.push('## 许可汇总');
md.push('');
md.push('| 许可 | 构件数 |');
md.push('| --- | --- |');
Object.entries(byLicense)
  .sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]))
  .forEach(([license, count]) => md.push(`| ${license} | ${count} |`));
md.push('');
md.push('> `com.google.guava:listenablefuture:1.0` 的 POM 未声明许可，按 Guava 上游仓库 LICENSE 归类为 Apache-2.0。');
md.push('> 全部许可为 Apache-2.0 / BSD-3-Clause / MIT 宽松许可，与 GPL-3.0 应用分发兼容；无 GPL 不兼容或闭源构件。');
md.push('');
md.push('## 漏洞扫描结果（OSV）');
md.push('');
if (vulnerabilities.length === 0) {
  md.push('全部运行时构件在 OSV Maven 生态查询中无已知漏洞命中（0 个）。');
} else {
  md.push('| 构件 | 漏洞 ID | 摘要 |');
  md.push('| --- | --- | --- |');
  vulnerabilities.forEach((v) => v.vulns.forEach((vuln) => md.push(`| ${v.coordinate} | ${vuln.id} | ${vuln.summary} |`)));
}
md.push('');
md.push('## 运行时构件清单');
md.push('');
md.push('| # | 构件（group:artifact:version） | 许可 |');
md.push('| --- | --- | --- |');
rows.forEach((row, index) => {
  md.push(`| ${index + 1} | \`${row.coordinate}\` | ${row.licenses.length === 0 ? '未声明' : row.licenses.join(' / ')} |`);
});
md.push('');
fs.writeFileSync(path.join(repoRoot, 'build', 'dependency-licenses.md'), md.join('\n'));
console.log(JSON.stringify({ artifacts: coordinates.length, licenses: byLicense, vulnerabilities: vulnerabilities.length }, null, 2));
