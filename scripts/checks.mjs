// The checks GitHub runs, one job for each part of Dakiya (.github/checks.json), and the same ones here:
//
//   node scripts/checks.mjs list                    the checks and how many tests each has
//   node scripts/checks.mjs run <app> <check>       one of them, such as: run server ldap
//   node scripts/checks.mjs plan                    for GitHub: the list, as job matrices
//   node scripts/checks.mjs report <folder>         for GitHub: one table from every check's results
//
// The same script serves both of Dakiya's repositories: dakiya (server, web) and dakiya-android (android).
//
// A check fails when a test fails, and also when one of its tests did not run (no browser, no LDAP server):
// a tick must mean it was tried.
import { spawnSync } from 'node:child_process';
import { appendFileSync, existsSync, mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, relative } from 'node:path';

const ROOT = join(import.meta.dirname, '..');
const OUT = process.env.CHECK_RESULTS ?? join(tmpdir(), 'dakiya-checks');
const checks = JSON.parse(readFileSync(join(ROOT, '.github/checks.json'), 'utf8'));
const KINDS = checks.apps;
const ANDROID_TESTS = 'app/src/test/java/email/dakiya/android';

const stop = (message) => {
  console.error(message);
  process.exit(1);
};
const short = (name) => name.replace(/^gateway > /, '');

/** Every test of one app: its name, and the file it is in. Tests that would be skipped here are listed too. */
function testsOf(kind) {
  const dir = join(ROOT, KINDS[kind].dir);
  if (kind === 'android') {
    return readdirSync(join(dir, ANDROID_TESTS), { recursive: true })
      .filter((f) => f.endsWith('Test.kt'))
      .map((f) => ({ name: f.replace(/\.kt$/, '').replaceAll('/', '.'), file: join(KINDS.android.dir, ANDROID_TESTS, f) }));
  }
  mkdirSync(OUT, { recursive: true });
  const file = join(OUT, `tests-${kind}-${process.pid}.json`);
  // The browser tests leave themselves out without a built web app and a browser: say there is one, so they are listed.
  const env = { ...process.env, DAKIYA_TEST_WEB: ROOT, DAKIYA_TEST_CHROME: process.execPath, DAKIYA_LISTING: '1' };
  const run = spawnSync('npx', ['vitest', 'list', '--no-static-parse', `--json=${file}`], { cwd: dir, env, stdio: ['ignore', 'ignore', 'pipe'], encoding: 'utf8' });
  if (run.status !== 0) stop(`${run.stderr}\nThe tests of ${KINDS[kind].dir} could not be listed.`);
  const found = JSON.parse(readFileSync(file, 'utf8')).map((t) => ({ name: t.name, file: relative(ROOT, t.file) }));
  rmSync(file);
  return found;
}

/** Which check each test belongs to. An entry no test answers to stops everything: a renamed test must not move unseen. */
function sorted(kind) {
  const mine = checks[kind];
  const entries = mine.flatMap((c) => c.tests.map((start) => ({ start, id: c.id }))).sort((a, b) => b.start.length - a.start.length);
  const rest = mine.find((c) => c.rest).id;
  const used = new Set();
  const byCheck = new Map(mine.map((c) => [c.id, []]));
  for (const test of testsOf(kind)) {
    const entry = entries.find((e) => short(test.name).startsWith(e.start));
    if (entry) used.add(entry);
    byCheck.get(entry?.id ?? rest).push(test);
  }
  return { byCheck, unused: entries.filter((e) => !used.has(e)) };
}

const matrixEntry = (c) => ({ id: c.id, name: c.name, needs: c.needs ?? '' });

function list(asPlan) {
  const problems = [];
  for (const kind of Object.keys(KINDS)) {
    const { byCheck, unused } = sorted(kind);
    for (const e of unused) problems.push(`.github/checks.json: no ${kind} test starts with "${e.start}" (check "${e.id}"). Was it renamed or removed?`);
    for (const c of checks[kind]) {
      const n = byCheck.get(c.id).length;
      if (!asPlan) console.log(`${kind.padEnd(8)} ${c.id.padEnd(15)} ${String(n).padStart(4)}  ${c.name}`);
    }
    // A check with no tests of its own (the rest, when all are named) would be an empty job.
    if (asPlan) appendFileSync(process.env.GITHUB_OUTPUT ?? '/dev/stdout', `${kind}=${JSON.stringify(checks[kind].filter((c) => byCheck.get(c.id).length).map(matrixEntry))}\n`);
  }
  for (const p of problems) console.log(process.env.GITHUB_ACTIONS ? `::error file=.github/checks.json::${p}` : p);
  if (problems.length) process.exit(1);
}

/** Runs one check with vitest; what each of its tests came to. */
function runVitest(kind, tests) {
  const dir = join(ROOT, KINDS[kind].dir);
  const file = join(OUT, `vitest-${kind}-${process.pid}.json`);
  const files = [...new Set(tests.map((t) => relative(KINDS[kind].dir, t.file)))];
  const exact = (name) => name.split(' > ').map((part) => part.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('(?: >)? ');
  // The replies sent during the run are checked against the shared types last (app.test.ts), whichever tests sent them.
  const last = 'the replies sent in these tests > are as the shared types say, as the web app expects them, and every refusal says what went wrong';
  const names = [...new Set([...tests.map((t) => t.name), ...(kind === 'server' ? [last] : [])])];
  const reporters = ['--reporter=default', '--reporter=json', `--outputFile.json=${file}`, ...(process.env.GITHUB_ACTIONS ? ['--reporter=github-actions'] : [])];
  const run = spawnSync('npx', ['vitest', 'run', ...files, '-t', `^(?:${names.map(exact).join('|')})$`, ...reporters], { cwd: dir, stdio: 'inherit' });
  if (!existsSync(file)) return { status: run.status, results: [] };
  const report = JSON.parse(readFileSync(file, 'utf8'));
  rmSync(file);
  const results = report.testResults.flatMap((f) => [
    // A file that could not even start has no tests to name.
    ...(f.status === 'failed' && !f.assertionResults.some((a) => a.status === 'failed') ? [{ name: `${relative(ROOT, f.name)} could not run`, status: 'failed', message: f.message ?? '' }] : []),
    ...f.assertionResults.map((a) => ({ name: [...a.ancestorTitles, a.title].join(' > '), status: a.status, message: a.failureMessages?.[0] ?? '' })),
  ]);
  return { status: run.status, results };
}

const unescapeXml = (s) => s.replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Number(n))).replaceAll('&lt;', '<').replaceAll('&gt;', '>').replaceAll('&quot;', '"').replaceAll('&apos;', "'").replaceAll('&amp;', '&');

/** Runs one check with Gradle; what each test in its classes came to, and a mark on GitHub at each that failed. */
function runGradle(tests) {
  const dir = join(ROOT, KINDS.android.dir);
  const reports = join(dir, 'app/build/test-results/testDebugUnitTest');
  rmSync(reports, { recursive: true, force: true });
  const run = spawnSync('./gradlew', ['testDebugUnitTest', '--continue', ...tests.flatMap((t) => ['--tests', `email.dakiya.android.${t.name}`])], { cwd: dir, stdio: 'inherit' });
  const results = [];
  for (const t of tests) {
    const xml = join(reports, `TEST-email.dakiya.android.${t.name}.xml`);
    if (!existsSync(xml)) continue;
    for (const m of readFileSync(xml, 'utf8').matchAll(/<testcase name="([^"]*)"[^>]*?(?:\/>|>([\s\S]*?)<\/testcase>)/g)) {
      const failure = /<failure message="([^"]*)"/.exec(m[2] ?? '') ?? /<failure()/.exec(m[2] ?? '');
      const line = new RegExp(`\\(${t.file.split('/').at(-1).replace('.', '\\.')}:(\\d+)\\)`).exec(m[2] ?? '')?.[1];
      const result = { name: `${t.name} > ${unescapeXml(m[1])}`, status: failure ? 'failed' : /<skipped/.test(m[2] ?? '') ? 'skipped' : 'passed', message: unescapeXml(failure?.[1] ?? '') };
      results.push(result);
      if (failure && process.env.GITHUB_ACTIONS) console.log(`::error file=${t.file},line=${line ?? 1},title=${property(result.name)}::${data(result.message)}`);
    }
  }
  return { status: run.status, results };
}

const data = (s) => s.replaceAll('%', '%25').replaceAll('\r', '%0D').replaceAll('\n', '%0A');
const property = (s) => data(s).replaceAll(':', '%3A').replaceAll(',', '%2C');
// Colours a terminal shows are noise on a page.
const plain = (s) => s.replace(/\u001b\[[0-9;]*m/g, '');
// The error and where in Dakiya it arose; the lines inside the test tools say nothing of use.
const useful = (s) => plain(s).replaceAll(`${ROOT}/`, '').split('\n').filter((l) => !/^\s+at .*(node_modules|node:internal|<anonymous>\))/.test(l));
const fenced = (s) => ['````', (s.trim() ? useful(s) : ['No reason was given here: see the log.']).slice(0, 25).join('\n').slice(0, 3000), '````'].join('\n');

function runOne(kind, id) {
  const check = checks[kind]?.find((c) => c.id === id);
  if (!check) stop(`There is no check "${kind} ${id}". See: node scripts/checks.mjs list`);
  mkdirSync(OUT, { recursive: true });
  const tests = sorted(kind).byCheck.get(id);
  if (!tests.length) stop(`The check "${kind} ${id}" has no tests.`);
  const { status, results } = kind === 'android' ? runGradle(tests) : runVitest(kind, tests);
  const ran = results.filter((r) => r.status === 'passed' || r.status === 'failed');
  const failed = ran.filter((r) => r.status === 'failed');
  // Android's are named by class: one that left no test behind did not run.
  const tried = (t) => (kind === 'android' ? ran.some((r) => r.name.startsWith(`${t.name} > `)) : ran.some((r) => r.name === t.name));
  const notRun = [...tests.filter((t) => !tried(t)).map((t) => t.name), ...(kind === 'android' ? results.filter((r) => r.status === 'skipped').map((r) => r.name) : [])];
  const ok = status === 0 && failed.length === 0 && notRun.length === 0;
  const result = { kind, id, name: check.name, ok, passed: ran.length - failed.length, failed: failed.map((f) => ({ name: short(f.name), message: useful(f.message).join('\n') })), notRun: notRun.map(short) };
  writeFileSync(join(OUT, `check-${kind}-${id}.json`), JSON.stringify(result));

  const lines = [`### ${ok ? '✅' : '❌'} ${KINDS[kind].label}: ${check.name}`, '', `${result.passed} passed, ${failed.length} failed, ${notRun.length} did not run`, ''];
  for (const f of result.failed) lines.push(`**${f.name}**`, '', fenced(f.message), '');
  if (notRun.length) lines.push('**Did not run** (something they need is missing, or the check stopped before them):', '', ...result.notRun.map((n) => `- ${n}`), '');
  if (!ok && !failed.length && !notRun.length) lines.push('Every test passed, but the run itself ended with an error: see the log.', '');
  lines.push(`To run it on your own machine: \`node scripts/checks.mjs run ${kind} ${id}\``, '');
  if (process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY, lines.join('\n'));
  console.log(`\n${lines.join('\n')}`);
  if (!ok && process.env.GITHUB_ACTIONS && notRun.length) console.log(`::error title=${property(`${check.name}: tests did not run`)}::${data(result.notRun.join('\n'))}`);
  process.exit(ok ? 0 : 1);
}

/** One table of everything: the checks from their results, the other jobs from what GitHub says of them (NEEDS). */
function report(folder) {
  const found = new Map((existsSync(folder) ? readdirSync(folder, { recursive: true }) : []).filter((f) => /check-[\w-]+\.json$/.test(f)).map((f) => {
    const r = JSON.parse(readFileSync(join(folder, f), 'utf8'));
    return [`${r.kind} ${r.id}`, r];
  }));
  const needs = JSON.parse(process.env.NEEDS ?? '{}');
  const rows = [];
  const details = [];
  for (const [job, { result }] of Object.entries(needs)) {
    if (KINDS[job]) continue;
    rows.push({ ok: result === 'success', text: `| ${result === 'success' ? '✅' : '❌'} | ${process.env[`NAME_${job}`] ?? job} | ${result === 'success' ? '' : result === 'skipped' ? 'did not run' : result} |` });
  }
  for (const kind of Object.keys(KINDS)) {
    const planned = JSON.parse(process.env[`PLAN_${kind}`] || '[]');
    if (!planned.length && needs[kind] && needs[kind].result !== 'success') rows.push({ ok: false, text: `| ❌ | ${KINDS[kind].label} | did not run |` });
    for (const c of planned) {
      const r = found.get(`${kind} ${c.id}`);
      const said = !r ? 'stopped before its tests ran: see its log' : r.ok ? `${r.passed} passed` : `${r.passed} passed, **${r.failed.length} failed**${r.notRun.length ? `, ${r.notRun.length} did not run` : ''}`;
      rows.push({ ok: Boolean(r?.ok), text: `| ${r?.ok ? '✅' : '❌'} | ${KINDS[kind].label}: ${c.name} | ${said} |` });
      if (r && !r.ok) details.push(`#### ${KINDS[kind].label}: ${c.name}`, '', ...r.failed.map((f) => `- ${f.name}`), ...r.notRun.map((n) => `- ${n} (did not run)`), '');
    }
  }
  const bad = rows.filter((r) => !r.ok);
  const lines = [bad.length ? `## ❌ ${bad.length} of ${rows.length} checks failed` : `## ✅ All ${rows.length} checks passed`, '', '| | Check | |', '|---|---|---|', ...[...bad, ...rows.filter((r) => r.ok)].map((r) => r.text), ''];
  if (details.length) lines.push('### What failed', '', ...details);
  if (process.env.GITHUB_STEP_SUMMARY) appendFileSync(process.env.GITHUB_STEP_SUMMARY, lines.join('\n'));
  console.log(lines.join('\n'));
  if (bad.length || !rows.length) process.exit(1);
}

const [command, ...args] = process.argv.slice(2);
if (command === 'list' || command === 'plan') list(command === 'plan');
else if (command === 'run' && args.length === 2) runOne(args[0], args[1]);
else if (command === 'report' && args.length === 1) report(args[0]);
else stop('node scripts/checks.mjs list | run <app> <check> | plan | report <folder>');
