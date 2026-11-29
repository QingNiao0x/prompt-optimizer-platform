import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { expect, test, type Page } from '@playwright/test';
import type { OptimizationRequest, OptimizationResult, PlanQuestion } from '../src/types/api';
import { mockAuthentication } from './authFixture';
import { openWorkbenchPane } from './workbenchPanes';

const raw = '写一封发给客户的项目延期邮件，新日期由我确认，不承诺额外赔偿。';
const fixture = (): OptimizationResult => ({
  resultKind: 'TEXT', generationPipeline: 'NATURAL', chainVersion: '1', framework: 'ICIO',
  recordId: '11111111-1111-4111-8111-111111111111', editRevision: 0,
  optimizedPrompt: '请写一封诚恳的客户延期邮件，保留新日期未定的状态，不承诺赔偿。',
  sections: [], promptFormat: 'COMPACT', templateCode: 'GENERAL',
  contextReport: { customDescription: '', technologyStack: [], dependencies: [], directoryTree: [],
    fileSnippets: [], warnings: [], redactions: [], analysisVersion: 'fixture' },
  ambiguities: [], appliedConstraints: [],
  constraintGroups: { platformMandatory: [], taskSpecific: [], additionalPermissions: [] },
  provider: { provider: 'mock', model: 'fixture', mock: true }, latencyMs: 1,
});

/** 固定响应验证浏览器闭环；路由白名单阻止测试误发真实模型请求，不创建用户账号。 */
const setup = async (page: Page, planning: 'off' | 'zero' | 'question', overrides: Partial<OptimizationResult> = {},
  replayQuestions?: PlanQuestion[]) => {
  await page.route('**/api/**', route => route.fulfill({ status: 501,
    json: { error: { message: '此自然增强夹具未登记接口' } } }));
  await mockAuthentication(page);
  // 偏好同步有独立验收；本套件不让模拟身份请求落入真实账户服务。
  await page.route('**/api/v1/me/settings', route => route.fulfill({ status: 503,
    json: { error: { message: '受控偏好加载不可用' } } }));
  await page.addInitScript(enabled => localStorage.setItem('prompt-optimizer.plan-mode.v1',
    JSON.stringify({ enabled, introSeen: true })), planning !== 'off');
  await page.context().grantPermissions(['clipboard-read', 'clipboard-write']);
  await page.route('**/api/v1/models', route => route.fulfill({ json: { data: [
    { id: 'mock', displayName: '受控测试模型', provider: 'mock', defaultModel: true },
  ] } }));
  await page.route('**/api/v1/optimizations/plan-events', route => route.fulfill({ status: 204 }));
  const state = { current: { ...fixture(), ...overrides }, requests: [] as OptimizationRequest[], plans: 0, edits: 0, failSave: false,
    revisions: [] as { feedback: string; expectedRevision: number }[], failRevision: false };
  await page.route('**/api/v2/**', async route => {
    const path = new URL(route.request().url()).pathname;
    if (path === '/api/v2/optimizations/plan') {
      state.plans++;
      return route.fulfill({ json: { data: {
        summary: '仅确认用户保留的交付日期', templateCode: 'AUTO', provider: fixture().provider,
        latencyMs: 1, planId: '22222222-2222-4222-8222-222222222222',
        questions: replayQuestions ?? (planning === 'zero' ? [] : [{ id: 'date', question: '如何处理新日期？', hint: '影响邮件承诺',
          type: 'FREE_TEXT', options: [], examples: [], allowCustomAnswer: true }]),
      } } });
    }
    if (path === '/api/v2/optimizations') {
      const input = route.request().postDataJSON() as OptimizationRequest;
      state.requests.push(input);
      const current = { ...fixture(), ...overrides };
      if (!replayQuestions && input.planConfirmation?.answers.length) current.optimizedPrompt += '\n' + input.planConfirmation.answers[0]!.answer;
      state.current = current;
      // 原生TEXT协议省略sections，验证API适配器不会要求模型制造四段。
      return route.fulfill({ json: { data: { ...current, sections: undefined } } });
    }
    if (path.endsWith('/revise')) {
      const input = route.request().postDataJSON();
      expect(Object.keys(input).sort()).toEqual(['context', 'expectedRevision', 'feedback']);
      state.revisions.push(input);
      if (state.failRevision) return route.fulfill({ status: 502, json: { error: { code: 'PROVIDER_ERROR', message: '模型调用失败，原结果已保留。' } } });
      state.current = { ...state.current, recordId: '33333333-3333-4333-8333-333333333333', editRevision: 0,
        optimizedPrompt: '请写简洁的客户延期邮件，新日期由用户确认，不承诺额外赔偿。' };
      const answer = state.requests.at(-1)?.planConfirmation?.answers[0]?.answer;
      if (answer) state.current.optimizedPrompt += '\n' + answer;
      return route.fulfill({ json: { data: { recordId: state.current.recordId, result: state.current } } });
    }
    if (path.endsWith('/document')) {
      state.edits++;
      if (state.failSave) return route.fulfill({ status: 409,
        json: { error: { code: 'VERSION_CONFLICT', message: '记录版本已变化，请保留修改稿后核对。' } } });
      const input = route.request().postDataJSON() as { optimizedPrompt: string; expectedRevision: number };
      expect(input.expectedRevision).toBe(state.current.editRevision);
      state.current = { ...state.current, optimizedPrompt: input.optimizedPrompt, editRevision: input.expectedRevision + 1 };
      return route.fulfill({ json: { data: { optimizedPrompt: state.current.optimizedPrompt, editRevision: state.current.editRevision } } });
    }
    if (path === '/api/v2/optimization-history') {
      return route.fulfill({ json: { data: { records: [{ id: state.current.recordId,
        rawPromptPreview: state.requests[0]?.rawPrompt ?? raw, templateCode: 'GENERAL', providerName: 'mock', modelName: 'fixture', mock: true,
        latencyMs: 1, createdAt: '2026-10-19T00:00:00Z', resultKind: 'TEXT' }], total: 1, current: 1, size: 10, pages: 1 } } });
    }
    if (path.startsWith('/api/v2/optimization-history/')) {
      return route.fulfill({ json: { data: { ...state.current, id: state.current.recordId,
        rawPrompt: state.requests[0]?.rawPrompt ?? raw,
        contextSummary: {}, includePermissionBoundaries: true, conversationHistory: [],
        permissionPolicy: {}, providerName: 'mock', modelName: 'fixture', mock: true,
        latencyMs: 1, createdAt: '2026-10-19T00:00:00Z' } } });
    }
    return route.fulfill({ status: 400, json: { error: { message: '测试未授权此接口' } } });
  });
  return state;
};

const generate = async (page: Page, plan = false, rawPrompt = raw) => {
  await page.goto('/workbench');
  await openWorkbenchPane(page, 'intent');
  await page.getByLabel('原始提示词', { exact: true }).fill(rawPrompt);
  await page.getByRole('button', { name: plan ? '先确认并增强' : '直接增强提示词', exact: true }).click();
};

const handoffCases = [
  { id: '19 统计模块合并', raw: '评估专家队与常备队年度统计能否共用一个模块。先给结论，先不要改代码。',
    body: '本轮只评估并先给结论，不改代码。逐项核对两队的筛选与指标，各保留个人和队伍合计。对口指导次数、时长只在专家队列出。' },
  { id: '26 迁移前字典核查', raw: '为后续迁移先比对两张主表的字典。字典不同再比值。迁移时沿用源 ID，三张子表不动。',
    body: '本轮只比对两个主表的字典绑定，字典不同才比对选项值。后续迁移沿用源 ID，三张子表不动。' },
  { id: '25 表单误关', raw: '关闭有改动的表单时提示，避免误关丢数据。',
    body: '有改动时关闭前提示。继续编辑时保留输入，明确放弃才丢弃；无改动时正常关闭。' },
  { id: '03 附件上限', raw: '多选图片或 PDF，上限 10 MB，违规时友好提示。',
    body: '支持多选图片或 PDF 并给出友好反馈。先确认 10 MB 按单文件还是合计，再落实对应大小校验。',
    reminder: '10 MB 限制的适用对象仍待确认。' },
  { id: '旁路缺项的反例', raw: '多选图片或 PDF，上限 10 MB，违规时友好提示。',
    body: '支持多选图片或 PDF，违规时给出友好反馈。',
    reminder: '10 MB 限制的适用对象仍待确认。' },
  { id: '停服通知', raw: '通知客户，仅新订单暂停，已有订单可查，恢复时间未承诺。',
    body: '写一则客户通知，说明新订单暂停、已有订单可查。按已知信息表述恢复安排。' },
  { id: '显式报告', raw: '对比两个渠道，输出报告。',
    body: '按适用范围和差异比较两个渠道，交付一份对比报告。' },
  { id: '阅读后等待', raw: '读完项目说明后等我下一步。',
    body: '阅读项目说明，理解模块职责，完成后等待下一步。' },
];

for (const sample of handoffCases) {
  test('离线交接回放 ' + sample.id, async ({ page }) => {
    const state = await setup(page, 'off', { optimizedPrompt: sample.body,
      ambiguities: sample.reminder ? [sample.reminder] : [] });
    await generate(page, false, sample.raw);
    await openWorkbenchPane(page, 'result');
    await expect(page.getByTestId('compact-prompt')).toHaveText(sample.body);
    if (sample.reminder) await expect(page.getByText(sample.reminder, { exact: true }).filter({ visible: true })).toBeVisible();
    expect(state.requests[0]!.rawPrompt).toBe(sample.raw);
    await page.bringToFront();
    await page.locator('.copy-main-button').click();
    // 剪贴板由真实浏览器读取。旁路缺项的反例故意保留，用来定位生成缺口与复制缺口。
    await expect.poll(() => page.evaluate(() => navigator.clipboard.readText())).toBe(sample.body);
    await page.goto('/history');
    await page.getByRole('button', { name: '查看', exact: true }).filter({ visible: true }).click();
    const detail = page.getByRole('dialog', { name: '历史记录详情' }).locator('pre');
    await expect(detail.nth(0)).toHaveText(sample.raw);
    await expect(detail.nth(1)).toHaveText(sample.body);
  });
}

// 显式传入本轮冻结证据时回放真实候选正文。接口仍留在本地，浏览器不会再次调用模型。
const liveReplay = process.env.ORGANIZATION_EVIDENCE_DIR;
if (liveReplay) {
  const inputs = JSON.parse(readFileSync(join(liveReplay, 'cases.json'), 'utf8')) as { id: string; raw: string }[];
  for (const id of ['D19', 'D26', 'D25', 'D03', 'DS', 'DR', 'DW']) {
    test('真实候选正文的离线复制 ' + id, async ({ page }) => {
      const input = inputs.find(item => item.id === id)!;
      const file = join(liveReplay, 'results', id + '_natural_direct_candidate.json');
      const result: { status: string; body?: string } = JSON.parse(readFileSync(file, 'utf8'));
      expect(result.status, '真实模型交付状态').toBe('DELIVERED');
      expect(result.body).toBeTruthy();
      const state = await setup(page, 'off', { optimizedPrompt: result.body! });
      await generate(page, false, input.raw);
      await openWorkbenchPane(page, 'result');
      await expect(page.getByTestId('compact-prompt')).toHaveText(result.body!);
      expect(state.requests[0]!.rawPrompt).toBe(input.raw);
      await page.bringToFront();
      await page.locator('.copy-main-button').click();
      await expect.poll(() => page.evaluate(async () => (await navigator.clipboard.readText()).replace(/\r\n/g, '\n')))
        .toBe(result.body!.replace(/\r\n/g, '\n'));
      await page.goto('/history');
      await page.getByRole('button', { name: '查看', exact: true }).filter({ visible: true }).click();
      const detail = page.getByRole('dialog', { name: '历史记录详情' }).locator('pre');
      await expect(detail.nth(0)).toHaveText(input.raw);
      await expect(detail.nth(1)).toHaveText(result.body!);
    });
  }
}

const decisionReplay = process.env.DECISION_SCOPE_EVIDENCE_DIR;
for (const sample of [
  { id: 'D03', raw: '上传支持多选图片和 PDF，10 MB 限制按哪个对象计算由我决定。',
    body: '上传支持多选图片和 PDF，按本次选择的合计大小限制为 10 MB，超限时给出友好提示。验证合计刚好达到和超过上限时的不同结果。',
    choices: ['按单文件', '按本次合计'] },
  { id: 'DC', raw: '给审批加通知，邮件和站内信都需要审计。这次启用哪个渠道由我决定。',
    body: '本次审批通知仅启用站内信。创建时标为未读，并记录写入审计。验证通知和审计均对应选定的站内信渠道。',
    choices: ['仅邮件', '仅站内信'] },
]) {
  test('Plan 已选答案的正文与复制 ' + sample.id, async ({ page }) => {
    const frozen = decisionReplay ? JSON.parse(readFileSync(join(decisionReplay, 'results',
      sample.id + '_natural_normal-plan_candidate.json'), 'utf8')) as {
        status: string; body: string; questions: PlanQuestion[];
        actualAnswers: NonNullable<OptimizationRequest['planConfirmation']>['answers'];
      } : undefined;
    const req = decisionReplay ? (JSON.parse(readFileSync(join(decisionReplay, 'cases.json'), 'utf8')) as typeof sample[])
      .find(item => item.id === sample.id)!.raw : sample.raw;
    if (frozen) expect(frozen.status).toBe('DELIVERED');
    const options = sample.choices.map((label, i) => ({ id: 'option-' + i, label, description: label, answer: label,
      recommended: false, recommendationReason: '' }));
    const questions: PlanQuestion[] = frozen?.questions ?? [{ id: 'choice', question: '本轮使用哪项规则？', hint: '由用户决定',
      type: 'SINGLE_CHOICE', options, examples: [], allowCustomAnswer: false }];
    const expected = frozen?.actualAnswers[0] ?? {
      questionId: questions[0]!.id, question: questions[0]!.question, answer: options[1]!.answer,
    };
    const choice = questions[0]!.options.find(option => option.answer === expected.answer);
    expect(choice, '回放的答案必须来自真实可选项').toBeDefined();
    const body = frozen?.body ?? sample.body;
    const state = await setup(page, 'question', { optimizedPrompt: body }, questions);
    await generate(page, true, req);
    const dialog = page.getByRole('dialog', { name: '确认关键细节' });
    await dialog.getByRole('button').filter({ has: page.getByText(choice!.label, { exact: true }) }).click();
    await dialog.getByRole('button', { name: '生成最终提示词', exact: true }).click();
    await expect.poll(() => state.requests[0]?.planConfirmation?.answers).toEqual([expected]);
    await openWorkbenchPane(page, 'result');
    await expect(page.getByTestId('compact-prompt')).toHaveText(body);
    await page.bringToFront();
    await page.locator('.copy-main-button').click();
    await expect.poll(() => page.evaluate(async () => (await navigator.clipboard.readText()).replace(/\r\n/g, '\n')))
      .toBe(body.replace(/\r\n/g, '\n'));
    await page.goto('/history');
    await page.getByRole('button', { name: '查看', exact: true }).filter({ visible: true }).click();
    await expect(page.getByRole('dialog', { name: '历史记录详情' }).locator('pre').nth(1)).toHaveText(body);
  });
}

test('按意见修改保留失败输入，成功后复制与历史使用新正文且不重开Plan', async ({ page }, testInfo) => {
  const state = await setup(page, 'off');
  await generate(page); await openWorkbenchPane(page, 'result');
  await page.getByTestId('revise-prompt').click();
  const dialog = page.getByRole('dialog', { name: '按意见修改提示词' });
  await expect(dialog).toBeVisible();
  const box = await dialog.boundingBox();
  expect(box!.width).toBeLessThanOrEqual(page.viewportSize()!.width);
  await page.getByLabel('本次修改意见').fill('精简语言，保留新日期由我确认和不承诺赔偿。');
  state.failRevision = true;
  await dialog.getByRole('button', { name: '应用修改意见' }).click();
  await expect(dialog.getByRole('alert')).toContainText('模型调用失败');
  await expect(page.getByLabel('本次修改意见')).not.toHaveValue('');
  await expect(page.getByTestId('compact-prompt')).toHaveText(fixture().optimizedPrompt);
  await expect(page.getByTestId('prompt-change-review')).toHaveCount(0);
  state.failRevision = false;
  await dialog.getByRole('button', { name: '应用修改意见' }).click();
  await expect(dialog).not.toBeVisible();
  await expect(page.getByTestId('compact-prompt')).toHaveText(state.current.optimizedPrompt);
  expect(state.plans).toBe(0);
  expect(state.revisions[1]!.expectedRevision).toBe(0);
  const comparison = page.getByTestId('prompt-change-review');
  await comparison.getByText('查看与上一稿的差异', { exact: true }).click();
  await expect(comparison.locator('.change-content del')).toHaveText(fixture().optimizedPrompt);
  await expect(comparison.locator('.change-content ins')).toHaveText(state.current.optimizedPrompt);
  await expect(comparison).toContainText('11111111');
  await expect(comparison).toContainText('33333333');
  await page.screenshot({ path: testInfo.outputPath('prompt-revision-diff.png'), fullPage: true, animations: 'disabled' });
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1)).toBe(true);
  await page.getByRole('button', { name: '复制提示词', exact: true }).click();
  await expect.poll(() => page.evaluate(() => navigator.clipboard.readText())).toBe(state.current.optimizedPrompt);
  await page.goto('/history');
  await page.getByRole('button', { name: '查看', exact: true }).first().click();
  await expect(page.getByRole('dialog')).toContainText(state.current.optimizedPrompt);
});

for (const mode of ['generated', 'unchanged', 'preserved'] as const) {
  test('自然增强处理状态：' + mode, async ({ page }) => {
    const stages: NonNullable<OptimizationResult['processing']>['completedStages'] = mode === 'preserved'
      ? ['SCOPE_ANALYSIS'] : ['SCOPE_ANALYSIS', 'BODY_GENERATION'];
    const label = mode === 'preserved' ? '保留原请求，未执行正文改写'
      : mode === 'unchanged' ? '已检查并保留原文' : '已生成优化正文';
    await setup(page, 'off', { chainVersion: '39', provider: { provider: 'fixture', model: 'fixture', mock: false },
      optimizedPrompt: mode === 'generated' ? fixture().optimizedPrompt : raw,
      processing: { completedStages: stages, originalPreserved: mode !== 'generated' } });
    await generate(page);
    await openWorkbenchPane(page, 'result');
    await expect(page.locator('.result-meta')).toContainText(label);
    if (mode === 'unchanged') await expect(page.locator('.el-message')).toContainText('正文与原始提示词一致');
    if (mode === 'preserved') await expect(page.locator('.el-message')).toContainText('本次未执行正文改写');
    await expect(page.getByTestId('compact-prompt')).toHaveText(mode === 'generated' ? fixture().optimizedPrompt : raw);
  });
}

test('移除示例参考开关，原文中的示例要求随直接增强请求保留', async ({ page }) => {
  const state = await setup(page, 'off');
  const request = '解释排序方法，提供输入与预期输出示例，不虚构业务数据。';
  await page.goto('/workbench');
  await openWorkbenchPane(page, 'intent');
  await expect(page.getByRole('switch', { name: /示例/ })).toHaveCount(0);
  await expect(page.getByText('示例参考', { exact: true })).toHaveCount(0);
  await expect(page.getByRole('switch', { name: 'Plan 确认', exact: true })).toHaveCount(1);
  await page.getByLabel('原始提示词', { exact: true }).fill(request);
  await page.getByRole('button', { name: '直接增强提示词', exact: true }).click();
  await expect.poll(() => state.requests.length).toBe(1);
  expect(state.requests[0]!.rawPrompt).toBe(request);
  expect(state.requests[0]!.enhancement).not.toHaveProperty('includeExamples');
});

test('自然正文编辑、失败保稿、保存复制和持久化撤销保持同一有效内容', async ({ page }) => {
  const state = await setup(page, 'off');
  await generate(page);
  await openWorkbenchPane(page, 'result');
  await expect(page.getByTestId('compact-prompt')).toHaveText(state.current.optimizedPrompt);
  await page.getByRole('button', { name: '编辑', exact: true }).click();
  const input = page.getByLabel('编辑完整自然提示词', { exact: true });
  await expect(input).toHaveValue(state.current.optimizedPrompt);
  await expect(page.locator('#section-TASK')).toHaveCount(0);
  const edit = '请交付客户延期邮件主题与正文，日期待定，保留不赔偿的选择。';
  await input.fill(edit);
  state.failSave = true;
  await page.getByRole('button', { name: '保存修改', exact: true }).click();
  await expect(input).toHaveValue(edit);
  await expect(page.locator('.edit-error')).toHaveText('记录版本已变化，请保留修改稿后核对。');
  state.failSave = false;
  await page.getByRole('button', { name: '保存修改', exact: true }).click();
  await expect(page.getByTestId('compact-prompt')).toHaveText(edit);
  await page.bringToFront();
  await page.locator('.copy-main-button').click();
  await expect(page.locator('.copy-main-button')).toContainText('已复制');
  const copied = (await page.evaluate(() => navigator.clipboard.readText())).replace(/\r\n/g, '\n');
  expect(copied).toBe(state.current.optimizedPrompt);
  const detail = await page.evaluate(async () => (await fetch('/api/v2/optimization-history/11111111-1111-4111-8111-111111111111')).json());
  expect(detail.data.optimizedPrompt).toBe(copied);
  await page.getByRole('button', { name: '撤销', exact: true }).click();
  await expect(page.getByTestId('compact-prompt')).toHaveText(fixture().optimizedPrompt);
  expect(state.edits).toBe(3);
  await page.goto('/history');
  await page.getByRole('button', { name: '查看', exact: true }).filter({ visible: true }).click();
  await expect(page.getByRole('dialog', { name: '历史记录详情' }).locator('pre').nth(1)).toHaveText(fixture().optimizedPrompt);
});

for (const mode of ['zero', 'question'] as const) {
  test('新Plan完整适配自然正文：' + mode, async ({ page }) => {
    const state = await setup(page, mode);
    await generate(page, true);
    if (mode === 'question') {
      const dialog = page.getByRole('dialog', { name: '确认关键细节' });
      await dialog.getByLabel('填写回答').fill('交付日期尚未确定，不得编造日期。');
      await dialog.getByRole('button', { name: '生成最终提示词', exact: true }).click();
      await expect(dialog).not.toBeVisible();
    }
    await openWorkbenchPane(page, 'result');
    await expect(page.getByTestId('compact-prompt')).toHaveText(state.current.optimizedPrompt);
    expect(state.plans).toBe(1);
    expect(state.requests).toHaveLength(1);
    expect(state.requests[0]!.planConfirmation?.planId).toBe('22222222-2222-4222-8222-222222222222');
    expect(state.requests[0]!.planConfirmation?.answers).toHaveLength(mode === 'zero' ? 0 : 1);
    expect(state.requests[0]!.enhancement.promptFormat).toBe('COMPACT');
    if (mode === 'question') {
      await page.getByTestId('revise-prompt').click();
      await page.getByLabel('本次修改意见').fill('只调整语气，保留已回答的日期状态和不赔偿的限制。');
      await page.getByRole('button', { name: '应用修改意见', exact: true }).click();
      await expect(page.getByRole('dialog', { name: '按意见修改提示词' })).not.toBeVisible();
      await expect(page.getByTestId('compact-prompt')).toContainText('交付日期尚未确定，不得编造日期。');
      await expect(page.getByTestId('compact-prompt')).toContainText('不承诺额外赔偿');
      expect(state.plans).toBe(1);
      expect(state.revisions).toHaveLength(1);
      await page.getByRole('button', { name: '撤销', exact: true }).click();
      await expect(page.getByTestId('compact-prompt')).toContainText('交付日期尚未确定，不得编造日期。');
      await expect(page.getByTestId('prompt-change-review')).toHaveCount(0);
    }
  });
}
