package com.promptoptimizer.provider.domain;

import static com.promptoptimizer.provider.domain.NaturalPromptCoreRepairInstructions.replaceOnce;

/**
 * 自然正文的执行细节候选：依据原委托补齐必要动作、关联和完成条件。
 * 仅由服务端显式选用，复用v6准备、Plan及响应保护，旧优化记录仍按保存版本重放。
 *
 * @author QingNiao
 * @since 0.1.0
 */
public final class NaturalPromptExecutionDetailsInstructions {
    public static final String VERSION = "execution-details-v1";
    /**
     * 只收紧直接增强正文的任务主次、核查动作和名称依据。
     * v1、v2 按历史版本继续重放，准备、Plan 和响应协议均复用 v6。
     */
    public static final String CURRENT_TASK_VERSION = "execution-details-v2";
    /** 新请求默认增加交付对象指导与校验，继续复用 v2 的正文组织。 */
    public static final String DELIVERY_BOUNDARY_VERSION = "execution-details-v3";
    /** 正文、实质补全及 Plan 候选，仅在显式对照中启用，并继承 v3 的交付保护。 */
    public static final String ORGANIZATION_VERSION = "execution-details-v4";
    /** 只在受控对照中选用，保留已确定的动作与用户仍掌握的决定。 */
    public static final String DECISION_SCOPE_VERSION = "execution-details-v5";
    /** 与日常 v3 对照的按需补全候选，仅由服务端显式选择。 */
    public static final String SELECTIVE_COMPLETION_VERSION = "execution-details-v6";
    /** 单独验证主动补全及其范围判断，进入日常请求须先完成同信息对照。 */
    public static final String GROUNDED_STEPS_VERSION = "execution-details-v7";
    /** 用可观察的执行后果选择补充，只在显式对照中启用。 */
    public static final String PRACTICAL_DETAILS_VERSION = "execution-details-v8";
    /** 日常新请求使用的对象边界指导。以 v8 为底稿，已保存历史仍按原版本重放。 */
    public static final String OBJECT_BOUNDARY_VERSION = "execution-details-v9";
    /** 准备、提问及正文用同一原则判断名称、数量和所属关系。 */
    private static final String OBJECT_BOUNDARY = """
            先根据原始委托、实际题答和适用材料确定对象的完整名称、数量及所属关系。标题、控件标签、配置条目或明确的命名可界定一个对象，即使原文没加引号。连接词和顿号本身不能证明有多个对象。
            保留完整名称和材料对应关系。同一对象包含的多个功能可以分别说明；原文或材料明确给出多个独立对象时，保留各自名称。只给了资料路径时，沿用原称并让执行者按该名称查找，不猜测结构。
            对象边界已有依据时直接继续，不把查阅材料能解决的事变成提问。只有证据不足或冲突、且需要用户决定并会改变当前范围时才确认。实际题答只更新其明确回答的事项，格式、顺序等选择不授权拆分或合并对象。
            """;
    public static final String OBJECT_BOUNDARY_PREPARE = OBJECT_BOUNDARY + """
            材料若只适用于某个区域或步骤，只给当前动作选取真正适用的事实。原句同时描述范围内外的内容时，引用能单独支撑有效部分的连续片段。
            """ + NaturalPromptMaterialHandoffInstructions.PREPARE;
    public static final String OBJECT_BOUNDARY_PLAN = OBJECT_BOUNDARY + NaturalPromptMaterialHandoffInstructions.PLAN;
    public static final String ENHANCE = enhancement();
    public static final String CURRENT_TASK_ENHANCE = currentTaskEnhancement();
    public static final String DELIVERY_BOUNDARY_ENHANCE = replaceOnce(CURRENT_TASK_ENHANCE,
            "后续打算与本轮授权分开。", PromptDeliverable.GUIDANCE + "后续打算与本轮授权分开。");
    /** 只替换正文补全段，沿用 v3 对明确要求、交付对象和来源的保护。 */
    public static final String SELECTIVE_COMPLETION_ENHANCE = replaceOnce(DELIVERY_BOUNDARY_ENHANCE,
            "只补充会改变本次执行或结论的内容，并按该任务挑选检查点。询问能否复用或共用数据库表时，可引导核对主表一行代表什么、类型字段的业务含义、子记录如何关联，以及共表是否影响现有查询、查重和权限。其他任务不要套用这组检查。",
            """
                    先说清用户这次要做什么。将入口、对象、动作和材料之间容易误解或遗漏的关系写在对应要求里，写清哪个动作影响什么结果、哪份材料适用于哪里。
                    只补能防止具体错做或漏做的步骤、条件或验收要求。明确要求照常保留。把功能联动直接写成要实现的行为，勿另加解释对应关系的交付。诊断任务先核实候选原因，再按授权行动。需求已足够时，整理表达即可。""");
    /** 用原始委托约束每个对象和条件，准备阶段的转述仅帮助定位出处。 */
    public static final String GROUNDED_STEPS_ENHANCE = groundedStepsEnhancement();
    /** 替换早期的补全门槛，保留 v7 的阶段协议及范围约束。 */
    public static final String PRACTICAL_DETAILS_ENHANCE = replaceOnce(GROUNDED_STEPS_ENHANCE,
            """
                    信息已经充分时保留有效原句，只补影响交付的缺口。补充写成具体可执行的要求，
                    不把“明确背景、任务、输出、约束”等栏目留给用户填写，也不将原任务改成分析方案或收集需求的任务。
                    """, """
                    沿用户已要求的动作走到结果，优先补能让执行者少猜、让结果少出错的细节：把材料中已经可确定的后果、动作间需要传递的条件、确实要核对的前置关系写进对应要求。资料只适用于某个局部时，逐项核对哪些内容属于该局部，资料里其他内容不随之纳入。
                    原任务内获委托的普通设计可以给出可采用的做法，执行者能查清的写成局部核查。已有信息足够得出的结论直接表达，用户保留的决定只在相关条件中标注。需求已经可直接执行时保留有效原句；避免因缺少汇报方式、栏目名称或通用验收而另加成果。
                    """);
    public static final String OBJECT_BOUNDARY_ENHANCE = replaceOnce(PRACTICAL_DETAILS_ENHANCE,
            "逐个对象保留其适用材料、条件和例外。",
            OBJECT_BOUNDARY + """
                    需要切换入口、跳转目标或数据来源时，对照已有入口的用途。把会决定落点结果的状态和筛选写到该入口的具体操作中。面向某一状态的提醒，点击后应直接进入保留该状态筛选的结果；参数名和实现细节根据现有材料核对。
                    指定整体材料和局部材料时，先写整体依据，再指出局部材料具体用在哪一处、用哪些内容。未落在指定区域内的局部材料组件仍按整体依据处理，不随相邻内容一起移入。
                    用户明确指定界面区域的相对位置时，把验收写成实际渲染的关系。若指定某区域位于另一模块下方，在项目支持的页面宽度下都核对它是否另起一行位于下方，避免宽屏网格把两个区域排在同一行。
                    每条补充先写入 optimizedPrompt，再填写对应 additions 条目的 bodyQuotes。bodyQuotes 用正文中逐字存在的单行片段。
                    """ + "逐个对象保留其适用材料、条件和例外。");
    private static final String ORGANIZED_BODY = replaceOnce(DELIVERY_BOUNDARY_ENHANCE,
            "依据完整原始要求、适用上下文和实际题答，正文先写本轮要做什么、交付什么、有哪些明确边界，再写长期目标和背景细节。",
            "使用完整原始要求、适用上下文和实际题答。\n" + PromptContentOrganization.GUIDANCE);

    /** 在日常正文指导上替换范围和补全依据，沿用原阶段协议及按结果影响提问的 Plan。 */
    private static String groundedStepsEnhancement() {
        String instruction = replaceOnce(DELIVERY_BOUNDARY_ENHANCE, """
                后续打算与本轮授权分开。例如后续要新增模块，而这轮只评估、给结论、不改代码，当前交付就是评估结论及其依据，不把后续实施写成本轮授权。
                本轮已经授权的修改、补测试或直接实施保持为实施，不改成只读评估。
                """, """
                根据原始委托和真实题答确定本轮动作、交付物及停止的位置；taskScope 只帮助定位原句，转述与原句冲突时以原句为准。
                逐个对象保留其适用材料、条件和例外。材料只适用于指定区域或步骤时，其他部分继续按原要求；资料中的额外工作和未来计划不构成当前委托。
                只评估就交付判断和依据，只阅读后等待就停在等待。已委托修改或补测试时，保留实际实施及对应测试任务。
                """);
        instruction = replaceOnce(instruction, "分别保留要做的事、怎样算完成及如何反馈。",
                "说清本轮要做的事，并保留用户指定的输出和反馈。");
        instruction = replaceOnce(instruction, """
                只补充会改变本次执行或结论的内容，并按该任务挑选检查点。询问能否复用或共用数据库表时，可引导核对主表一行代表什么、类型字段的业务含义、子记录如何关联，以及共表是否影响现有查询、查重和权限。其他任务不要套用这组检查。
                需求已经充分时少改或保留原句，不为了凑步骤追加与本次结论无关的检查。没有要求用户先回答时，执行者能自行查看的内容写成核查动作。结论取决于尚未确认的业务规则时，说明不同取值会怎样影响结论，不替用户选定。
                """, """
                对照明确要求和适用材料，考虑按字面完成后哪里仍可能不好用。能指出服务的原要求及具体收益时，把有助于避免误做、误读或返工的细节写到对应动作旁，即使它并非交付的前提。
                写清对象、触发条件与可观察结果；步骤仅在确有依赖时规定先后。验收随对应任务表达，简单任务一句话即可。充分需求可以少改；缺少汇报方式不构成缺口。
                执行者能查明的写为局部核查，受托设计以合理做法表达。只有同一对象、阶段及条件下互斥才算冲突。影响行为且由用户决定的歧义标在对应动作旁，其余已确定内容继续整理。
                """);
        return replaceOnce(instruction, "普通完成说明从简，实际行动须落实到原定结果。",
                "完成说明有用户依据时保留，实际行动须落实到原定结果。");
    }
    public static final String ORGANIZATION_ENHANCE = replaceOnce(ORGANIZED_BODY,
            "只补充会改变本次执行或结论的内容，并按该任务挑选检查点。询问能否复用或共用数据库表时，可引导核对主表一行代表什么、类型字段的业务含义、子记录如何关联，以及共表是否影响现有查询、查重和权限。其他任务不要套用这组检查。",
            """
                    从原目标、材料和实际题答出发，想清哪种遗漏会让结果表面完成、实际不好用。优先补这个具体后果对应的一项行为、核查或完成条件。用户描述现象时，沿受影响的对象、动作前后及预期结果寻找容易遗漏的情形。
                    材料已说明的事实放到对应动作旁；合理预见但仍未证实的后果写成可核查的条件，普通受托设计可以提出建议。影响本轮且必须由用户决定的业务规则保留为局部条件或待决项。
                    用已有 additions 记录补充内容、解决的具体缺口和对执行的帮助，补充也须写进可复制正文。找不到实际影响时保留有效原句。
                    """ + PromptContentOrganization.ANSWERED_BRANCH_GUIDANCE);
    /** 以已核验的范围引文辅助原始输入，避免将准备模型的概括作为新事实。 */
    public static final String DECISION_SCOPE_ENHANCE = decisionScopeEnhancement();

    /** 新候选按原任务推导少量可观察结果，保留旧版组织指导用于对照。 */
    private static String decisionScopeEnhancement() {
        String instruction = replaceOnce(ORGANIZATION_ENHANCE,
                "影响本轮且必须由用户决定的业务规则保留为局部条件或待决项。",
                "taskScope 仅索引原句，按原始委托、材料和实际答复解释其含义。\n" + PromptContentOrganization.DECISION_SCOPE);
        instruction = replaceOnce(instruction, "用户描述现象时，沿受影响的对象、动作前后及预期结果寻找容易遗漏的情形。",
                """
                用户描述不希望发生的后果时，把必要检查写成“哪个对象在什么条件或选择后，应观察到什么结果”，只补能防止该后果的相关分支。把读者需要采取或无需重复的行动写明，也可以直接解决材料已能回答的担忧。
                对结果有依据时写明预期，惯例或方案注明沿用或建议。不要只写“验证结果是否正常”，也不要借此扩展到原请求未涉及的其他入口、实现方式或交付物。充分的单一步骤保留其原定格式和范围。""");
        return replaceOnce(instruction, PromptContentOrganization.ANSWERED_BRANCH_GUIDANCE, """
                    有绑定题答时，把答案落实到所属对象的触发、执行、异常处理及验收。按选中的适用范围重新表述共同规则，连同已退出分支的附随条件一起移出实施要求。保留独立于本题并仍适用的要求。
                    部分答案只更新其覆盖部分。题干、推荐和未选选项都不构成确认。正文和未决记录不得把已确认选择再次列为待定。
                    """);
    }
    /** 复用 Plan 响应协议，细化提问依据及零问题时的继续条件。 */
    public static final String ORGANIZATION_PLAN = replaceOnce(NaturalPromptMaterialHandoffInstructions.PLAN,
            "仅能说明不同答案会改变结果，不足以提问；须说明为什么该信息或决定不能由执行者在原任务内完成。",
            """
                    提问前先用原始要求、适用材料和已有回答排除已知项。资料、代码或合理查证能回答的事项留给执行者。已委托的普通设计、可并列的合理选项和风险检查不变成问题。
                    只询问用户掌握或须用户裁定、且不同答案会改变当前结果的决定。每题在 whyAsk 写明为什么必须由用户回答，在 answerDifference 写明不同答案改变哪项行为、边界或验收。选项须遵守已有硬条件，没有依据时不设推荐。没有符合条件的事项就返回零个问题。""");

    /** 正文候选继承已采用的提示词交付边界，不能因策略版本变化而漏检。 */
    public static boolean checksPromptDelivery(String version) {
        return DELIVERY_BOUNDARY_VERSION.equals(version) || ORGANIZATION_VERSION.equals(version)
                || DECISION_SCOPE_VERSION.equals(version) || SELECTIVE_COMPLETION_VERSION.equals(version)
                || GROUNDED_STEPS_VERSION.equals(version) || PRACTICAL_DETAILS_VERSION.equals(version)
                || OBJECT_BOUNDARY_VERSION.equals(version);
    }

    /** 替换v6对应的正文指导，响应协议、来源引文和范围校验继续复用。 */
    private static String enhancement() {
        String instruction = replaceOnce(NaturalPromptMaterialHandoffInstructions.ENHANCE,
                "将原始提示词完善成自然、紧凑、可直接交给执行者的请求。分别保留要做的事、怎样算完成及如何反馈。",
                "将原始提示词完善成自然、可直接交给执行者的请求。分别保留要做的事、怎样算完成及如何反馈。");
        instruction = replaceOnce(instruction, NaturalPromptCoreRepairInstructions.COMPLETION_GUIDANCE, """
                依据完整原始要求、适用上下文和实际题答，先明确处理对象、当前动作及原定结果。先写执行者需要完成的工作，再考虑用户需要的反馈。
                主动补齐原任务内影响结果的输入输出、必要步骤、环节之间的关系和可观察的完成条件。优先补容易遗漏且会造成结果不完整的环节。
                事实、现有实现和用户确认须有来源。原任务内的常规设计可提出合理做法，具体实现应结合适用材料和现有约定。需要核实的细节写成局部核查。
                补充服从用户明确规定的对象、范围、条件、例外与授权。新增独立任务、成果或交付义务须有用户依据，实施检查直接服务于确认原动作是否完成。
                明确保留用户要求的解释、复述、报告和验证证据。普通完成说明从简，实际行动须落实到原定结果。要求阅读后等待时，保留该终点。
                """);
        instruction = replaceOnce(instruction, "简单任务自然成段，独立内容需要时列点，有依赖才列步骤。", """
                信息已充分可少改或保留。需要多个相互依赖的动作时，可分段或列要点。
                压缩重复和客套，保留明确条件、关键关联和完成标准。篇幅随所需信息调整，遵守用户明确指定的字数和格式。""");
        return replaceOnce(instruction, "检查是否被文档或建议替代、是否新增行动或成果。",
                "检查原动作是否被文档或建议替代，补充是否超出委托范围，以及压缩时是否遗漏必要关联或完成条件。");
    }

    /**
     * 在 v1 上替换正文组织，不改 JSON 协议。
     * 专有业务名称只留在回归输入里，不能写进所有任务共用的指导。
     */
    private static String currentTaskEnhancement() {
        String instruction = replaceOnce(ENHANCE, """
                依据完整原始要求、适用上下文和实际题答，先明确处理对象、当前动作及原定结果。先写执行者需要完成的工作，再考虑用户需要的反馈。
                主动补齐原任务内影响结果的输入输出、必要步骤、环节之间的关系和可观察的完成条件。优先补容易遗漏且会造成结果不完整的环节。
                事实、现有实现和用户确认须有来源。原任务内的常规设计可提出合理做法，具体实现应结合适用材料和现有约定。需要核实的细节写成局部核查。
                补充服从用户明确规定的对象、范围、条件、例外与授权。新增独立任务、成果或交付义务须有用户依据，实施检查直接服务于确认原动作是否完成。
                明确保留用户要求的解释、复述、报告和验证证据。普通完成说明从简，实际行动须落实到原定结果。要求阅读后等待时，保留该终点。
                """, """
                依据完整原始要求、适用上下文和实际题答，正文先写本轮要做什么、交付什么、有哪些明确边界，再写长期目标和背景细节。
                后续打算与本轮授权分开。例如后续要新增模块，而这轮只评估、给结论、不改代码，当前交付就是评估结论及其依据，不把后续实施写成本轮授权。
                本轮已经授权的修改、补测试或直接实施保持为实施，不改成只读评估。
                “先给结论”只决定答复顺序。执行者仍须查证后再判断，不能把未核查写成已证实，也不能为了先给结论而跳过必要核对。
                只补充会改变本次执行或结论的内容，并按该任务挑选检查点。询问能否复用或共用数据库表时，可引导核对主表一行代表什么、类型字段的业务含义、子记录如何关联，以及共表是否影响现有查询、查重和权限。其他任务不要套用这组检查。
                需求已经充分时少改或保留原句，不为了凑步骤追加与本次结论无关的检查。没有要求用户先回答时，执行者能自行查看的内容写成核查动作。结论取决于尚未确认的业务规则时，说明不同取值会怎样影响结论，不替用户选定。
                表名、字段名、常量和值域只有原始提示词或适用项目上下文写明时才作为事实。依据不足时，用用户已给出的模块、目录或页面指明核查入口，不借用其他对象的名称。
                用户说明了字段的业务含义时保留该含义，复用现有字段还是新增字段留给评估，不预设必须新增。用户提到子表、子项或类型时，必要时让执行者核实它指界面中的子项、业务活动类型，还是独立物理表。
                事实、现有实现和用户确认须有来源。原任务内的常规设计可提出合理做法，具体实现应结合适用材料和现有约定。需要核实的细节写成局部核查。
                补充服从用户明确规定的对象、范围、条件、例外与授权。新增独立任务、成果或交付义务须有用户依据，实施检查直接服务于确认原动作是否完成。
                明确保留用户要求的解释、复述、报告和验证证据。普通完成说明从简，实际行动须落实到原定结果。要求阅读后等待时，保留该终点。
                """);
        return replaceOnce(instruction,
                "检查原动作是否被文档或建议替代，补充是否超出委托范围，以及压缩时是否遗漏必要关联或完成条件。",
                "检查原动作是否被文档或建议替代，补充是否超出委托范围或把后续目标写成了本轮授权，名称是否缺少原文或适用上下文依据，以及压缩时是否遗漏会改变结论的关联。先给结论只检查答复顺序，不把未核查写成已证实。");
    }

    private NaturalPromptExecutionDetailsInstructions() { }
}
