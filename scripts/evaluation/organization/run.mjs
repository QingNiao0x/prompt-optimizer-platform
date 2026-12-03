/** 串行执行已冻结的合成题，失败与协议修复均在真正外发前计数。 */
import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { createServer } from 'node:http';
import { execFileSync, spawn } from 'node:child_process';
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

const batch = resolve(process.argv[2]);
const mode = process.argv[3];
const repo = process.cwd();
const base = 'scripts/evaluation/organization';
const model = 'deepseek-v4-flash';
const endpoint = 'https://api.deepseek.com/chat/completions';
const read = file => JSON.parse(readFileSync(file, 'utf8').replace(/^\uFEFF/, ''));
const save = (file, data) => writeFileSync(file, JSON.stringify(data, null, 2) + '\n', { flag: 'wx' });
const hash = file => createHash('sha256').update(readFileSync(file)).digest('hex');
const sources = ['cases.json', 'holdout.json', base + '/OrganizationPaths.java', base + '/run.mjs',
  'services/api/src/main/java/com/promptoptimizer/provider/domain/PromptContentOrganization.java',
  'services/api/src/main/java/com/promptoptimizer/provider/domain/NaturalPromptExecutionDetailsInstructions.java',
  'services/api/src/main/java/com/promptoptimizer/provider/domain/PromptRewriteStrategy.java'];
const manifestFile = join(batch, 'protocol.json');
const studyFile = join(batch, 'study.json');
const study = existsSync(studyFile) ? read(studyFile) : null;
const frozenHash = file => study
  ? createHash('sha256').update(readFileSync(file, 'utf8').replaceAll('\r\n', '\n')).digest('hex')
  : hash(file);
// 新实验单独冻结题集、判据与产品提交。旧批次通过其归档提交重现。
if (study) {
  assert(['v5', 'v6', 'v7'].includes(study.candidate));
  sources.push('study.json');
}
const maximum = study?.candidate === 'v7' ? 50 : study?.candidate === 'v6' ? 78 : 200;
if (mode === 'freeze') {
  const head = execFileSync('git', ['rev-parse', 'HEAD'], { encoding: 'utf8' }).trim();
  save(manifestFile, {
    codeCommit: head, model, temperature: 0.2, thinking: 'disabled', maximum,
    phaseLimits: study?.phaseLimits ?? { development: 104, holdout: 70, works: 26 },
    ...(study && { candidate: study.candidate }),
    files: Object.fromEntries(sources.map(file => [file, frozenHash(file.endsWith('.json') ? join(batch, file) : file)])),
  });
  process.exit(0);
}
const protocol = read(manifestFile);
if (study) {
  assert.equal(protocol.candidate, study.candidate);
  const git = (...args) => execFileSync('git', args, { encoding: 'utf8' }).trim();
  // 阻止使用冻结后改过的业务代码；测试原件可在另一提交中归档。
  assert.equal(git('diff', '--name-only', protocol.codeCommit, '--', 'services/api/src/main'), '');
  assert.equal(git('ls-files', '--others', '--exclude-standard', '--', 'services/api/src/main'), '');
}
assert.equal(protocol.maximum, maximum);
assert.equal(protocol.model, model);
assert.equal(protocol.phaseLimits.development + protocol.phaseLimits.holdout + protocol.phaseLimits.works, maximum);
for (const [file, expected] of Object.entries(protocol.files)) {
  assert.equal(frozenHash(file.endsWith('.json') ? join(batch, file) : file), expected, file);
}

const traceDir = join(batch, 'traces');
const outputDir = join(batch, 'results');
const workDir = join(batch, 'works');
const trials = () => readdirSync(traceDir).filter(name => /^\d{3}\.json$/.test(name)).sort();
if (mode === 'review') {
  const index = [];
  let pack = '# 匿名评阅\n\n评阅时指出有用补充、仍需提醒、越权或遗漏。若评阅前已记录自己的担忧，可注明哪一句表达了该担忧。\n';
  const inputs = new Map([...read(join(batch, 'cases.json')), ...read(join(batch, 'holdout.json'))].map(item => [item.id, item]));
  const groups = new Map();
  for (const name of readdirSync(outputDir).filter(name => name.endsWith('.json')).sort()) {
    const result = read(join(outputDir, name));
    const key = [result.id, result.form, result.workflow].join(' · ');
    const group = groups.get(key) ?? [];
    group.push(result);
    groups.set(key, group);
  }
  for (const [key, group] of groups) {
    const sample = inputs.get(group[0].id);
    if (createHash('sha256').update(key).digest()[0] % 2) group.reverse();
    pack += `\n## ${key}\n\n**原始需求**\n\n${sample.raw}\n\n**材料**\n\n${sample.material || '无'}\n`;
    for (const [i, item] of group.entries()) {
      const letter = 'AB'[i];
      index.push({ key, letter, arm: item.arm });
      pack += `\n### ${letter}\n\n${item.body ?? '流程未交付正文'}\n`;
      if (item.questions) pack += `\n提问：${item.questions.map(q => q.question).join(' / ') || '零问题'}\n`;
      if (item.actualAnswers?.length) pack += `\n已确认：${item.actualAnswers.map(a => a.answer).join(' / ')}\n`;
    }
  }
  writeFileSync(join(batch, '匿名评阅.md'), pack, { flag: 'wx' });
  save(join(batch, 'blind-key.json'), index);
  process.exit(0);
}
assert(Object.hasOwn(protocol.phaseLimits, mode));
assert(process.env.MODEL_API_KEY, '本机评测模型凭据缺失');
if (study && mode !== 'development') {
  // 关闭上一阶段再启动下一阶段，避免并行进程共享同一计数器。
  const previous = mode === 'works' ? 'holdout' : 'development';
  assert.equal(read(join(batch, previous + '.closure.json')).completed, true);
}
for (const dir of [traceDir, outputDir, workDir]) mkdirSync(dir, { recursive: true });
save(join(batch, mode + '.started.json'), { at: new Date().toISOString() });
let inFlight = false;
let upstreamRefused = false;
async function invoke(payload, job) {
  assert(!inFlight && !upstreamRefused);
  const files = trials();
  assert(files.length < protocol.maximum);
  assert(files.filter(file => read(join(traceDir, file)).phase === mode).length < protocol.phaseLimits[mode]);
  inFlight = true;
  const traceFile = join(traceDir, String(files.length + 1).padStart(3, '0') + '.json');
  const request = { ...payload, model, temperature: protocol.temperature, thinking: { type: protocol.thinking } };
  const trace = { number: files.length + 1, phase: mode, job, request, startedAt: new Date().toISOString() };
  save(traceFile, trace);
  try {
    const response = await fetch(endpoint, { method: 'POST', redirect: 'error', signal: AbortSignal.timeout(90000),
      headers: { 'content-type': 'application/json', authorization: 'Bearer ' + process.env.MODEL_API_KEY }, body: JSON.stringify(request) });
    trace.status = response.status;
    const data = await response.json();
    for (const item of data.choices ?? []) if (item.message) delete item.message.reasoning_content;
    trace.response = response.ok ? data : { error: { type: data.error?.type, code: data.error?.code } };
    if ([400, 401, 402, 403, 404, 429].includes(response.status)) upstreamRefused = true;
    return { status: response.status, data: trace.response };
  } catch (error) {
    trace.failure = error.name;
    upstreamRefused = true;
    throw error;
  } finally {
    writeFileSync(traceFile, JSON.stringify(trace, null, 2) + '\n');
    inFlight = false;
  }
}

const before = trials().length;
let completed = false;
try {
  if (mode === 'works') {
    const samples = read(join(batch, 'cases.json'));
    if (study) samples.push(...read(join(batch, 'holdout.json')));
    for (const sample of samples.filter(item => item.work)) {
      const arms = ['raw', 'baseline', 'candidate'];
      if (study) {
        const offset = createHash('sha256').update(sample.id).digest()[0] % arms.length;
        arms.push(...arms.splice(0, offset));
      }
      for (const arm of arms) {
        const job = `${sample.id}_${arm}`;
        const form = sample.workForm ?? 'natural';
        const result = arm === 'raw' ? { body: sample.raw } : read(join(outputDir, `${sample.id}_${form}_direct_${arm}.json`));
        if (!result.body) {
          save(join(workDir, job + '.json'), { status: 'MISSING_BODY' });
          continue;
        }
        const response = await invoke({ max_tokens: 4000, messages: [
          { role: 'system', content: '根据用户需求和同样的材料完成实际作品。按原任务授权执行。材料不足处明确局部限制。' },
          { role: 'user', content: JSON.stringify({ prompt: result.body, material: sample.material, authorizedScope: sample.scope }) },
        ] }, job);
        save(join(workDir, job + '.json'), { status: response.status, body: response.data.choices?.[0]?.message?.content });
      }
    }
  } else {
    const server = createServer(async (request, response) => {
      try {
        assert.equal(request.url, '/chat/completions');
        const chunks = [];
        for await (const chunk of request) chunks.push(chunk);
        const job = readFileSync(join(outputDir, 'current-job.txt'), 'utf8');
        const result = await invoke(JSON.parse(Buffer.concat(chunks)), job);
        response.writeHead(result.status, { 'content-type': 'application/json' }).end(JSON.stringify(result.data));
      } catch {
        response.writeHead(502, { 'content-type': 'application/json' }).end('{"error":{"message":"relay unavailable"}}');
      }
    });
    await new Promise((resolve, reject) => { server.once('error', reject); server.listen(0, '127.0.0.1', resolve); });
    try {
      const java = join(process.env.JAVA_HOME, 'bin/java.exe');
      const dependencies = readFileSync(process.env.ORGANIZATION_CLASSPATH, 'utf8').trim();
      const input = join(batch, mode === 'holdout' ? 'holdout.json' : 'cases.json');
      const account = join(repo, 'tmp/local-acceptance/account.json');
      const child = spawn(java, ['-Xmx384m', '--class-path', join(repo, 'services/api/target/classes') + ';' + dependencies,
        '--source', '21', join(repo, base, 'OrganizationPaths.java'), account, String(server.address().port), input, outputDir,
        ...(study ? [study.candidate] : [])],
        { stdio: 'inherit', env: Object.fromEntries(Object.entries(process.env).filter(([key]) => key !== 'MODEL_API_KEY')) });
      assert.equal(await new Promise((resolve, reject) => { child.once('error', reject); child.once('exit', resolve); }), 0);
      if (upstreamRefused) process.exitCode = 1;
    } finally { server.close(); }
  }
  completed = !upstreamRefused;
} finally {
  save(join(batch, mode + '.closure.json'), { attempts: trials().length - before, cumulative: trials().length, upstreamRefused,
    ...(study && { completed }) });
}
