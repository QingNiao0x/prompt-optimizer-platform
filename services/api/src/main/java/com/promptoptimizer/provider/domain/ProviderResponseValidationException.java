package com.promptoptimizer.provider.domain;

import java.util.Objects;

/**
 * 记录结构化结果失败的固定原因和字段位置，不携带模型正文或用户资料。
 * 原因同时用于内部诊断与有限修复，对外仍使用既有 RESULT_INVALID 契约。
 *
 * @author QingNiao
 * @since 0.1.0
 */
public final class ProviderResponseValidationException extends ProviderException {
    private final Reason reason;
    private final String field;
    private final int modelAttempts;

    /** 字段只允许程序定义的 JSON 路径，禁止把模型值、问题 ID 或原文当成诊断位置。 */
    public ProviderResponseValidationException(Reason reason, String field) {
        this(reason, field, null, 0);
    }

    /** 保留解析器原始 cause 供受控诊断；公开响应与日志只使用固定 reason/field，不读取 cause 消息。 */
    public ProviderResponseValidationException(Reason reason, String field, Throwable cause) {
        this(reason, field, cause, 0);
    }

    private ProviderResponseValidationException(Reason reason, String field, Throwable cause, int modelAttempts) {
        super(ProviderFailureType.INVALID_RESPONSE, (reason == Reason.RULE_CONFLICT || reason == Reason.DATA_PROHIBITION_CONFLICT
                || reason == Reason.METHOD_CONDITION_CONFLICT || reason == Reason.METHOD_PARAMETER_CONFLICT
                || reason == Reason.DELIVERY_LEVEL_CONFLICT || reason == Reason.PROMPT_DELIVERY_MISSING)
                ? "模型返回结果与已明确的业务规则冲突，请重试。" : "模型返回结果未通过结构与安全校验", false, cause);
        this.reason = Objects.requireNonNull(reason, "reason must not be null");
        if (field == null || !field.matches("[A-Za-z][A-Za-z0-9_.\\[\\]]{0,119}")) {
            throw new IllegalArgumentException("validation field must be a bounded code-defined path");
        }
        this.field = field;
        this.modelAttempts = modelAttempts;
    }

    public Reason getReason() { return reason; }
    public String getField() { return field; }

    /** 0 表示未附加已核实的预算循环次数；响应省略该值，不用推测次数冒充事实。 */
    public int getModelAttempts() { return modelAttempts; }

    /** 最终可修复响应失败附带实际循环次数，保持失败对象不可变并保留原始 cause。 */
    public ProviderResponseValidationException withModelAttempts(int attempts) {
        if (attempts < 1 || attempts > 10) throw new IllegalArgumentException("model attempts must be bounded");
        return new ProviderResponseValidationException(reason, field, getCause(), attempts);
    }

    /** 固定服务端事实或元数据不能由模型重写；模型引用格式错误则使用既有有限协议修复预算。 */
    public boolean isModelRepairable() {
        return !field.startsWith("context.") && reason != Reason.METADATA_INVALID
                && reason != Reason.CONFIRMED_DECISION_MISSING;
    }

    /** 固定修复要求不能引用或复述导致校验失败的敏感内容。 */
    public enum Reason {
        NATURAL_DUPLICATE_FIELD("同一对象内每个字段只能出现一次。合并为唯一且完整的字段，保留全部实际要求和补充，不用末尾空数组覆盖前文。"),
        NATURAL_JSON_INVALID("按当前阶段契约返回单个完整JSON对象，修正括号、逗号和字段类型，不返回JSON外文字。"),
        NATURAL_FIELD_INVALID("按当前阶段契约修正指定字段的名称或类型，保留其承载的实际要求和来源，不增加跨阶段字段。"),
        PROFESSIONAL_REVIEW_UNSUPPORTED("当前系统没有实际专家复核记录。不得新增本结果已通过专家认证、专业审核或临床验证的声明；保留原定交付、适用来源与尚未核实状态，引用和翻译仍须忠实。"),
        TASK_ROLE_CONFLICT("保留原文的受众与研究主题：为某人撰写不等于以该人为研究对象。直接改正误绑定段落，不在末尾补一句相反说明；用户实际指定或确认的人群继续保留。"),
        EVALUATION_TARGET_CONFLICT("按原研究主题与同对象有效确认落实评价对象。只评价提示词时，不能改成提示词或下游产物，也不能以执行作品替换评分对象；验证材料和独立对象按用户原要求处理。直接改正评价步骤，不在末尾补相反说明。"),
        ASSESSMENT_INVALID("assessment使用合法sufficiency、presentation及最多6项gaps；SUFFICIENT时gaps为空，NEEDS_COMPLETION时只列影响本次交付的实质缺口。"),
        ASSESSMENT_DECISION_CONFLICT("实质缺口判断与待确认事项须一致。NEEDS_COMPLETION中没有USER_DECISION时，ambiguities应为空；不要把专业建议、常规执行或委托设计变成用户必须先决定的问题。确有用户授权、来源冲突或明确保留的未决选择时，保留事项并将相应缺口列为USER_DECISION，不得靠删除真实未知规避校验。"),
        INTERACTION_ACTOR_CONFLICT("保留原定问答中的主体：增强器提出关键问题、用户回答、有效确认用于生成优化提示词。不得把Plan问答改为模型或研究者先自行写执行计划再作答；直接改正错误操作化段，不在末尾追加相反要求。"),
        UNSUPPORTED_INFERENCE("不要从收入或其他单一指标断言市场份额、需求等独立指标或因果关系；将无独立依据的结论改为明确的判断边界和有条件的候选解释，不能仅在末尾补免责声明。"),
        RESPONSE_EMPTY("上游 choices 的第一项必须包含非空 message.content。"),
        RESPONSE_JSON_INVALID("只返回单个合法JSON对象；assessment的sufficiency、gaps、presentation属于同一对象，sections、ambiguities与assessment同级。ambiguities为字符串数组，不能放message对象。不要额外闭合括号或输出JSON外文字。"),
        RESPONSE_TRUNCATED("输出达到长度上限；在有限输出预算内重新生成完整 JSON，减少重复文字而保留所有实质要求。"),
        PLAN_JSON_INVALID("只返回可解析的单个计划 JSON 对象，字段类型与计划契约一致。"),
        METADATA_INVALID("保留所选模型的有效结果元数据。"),
        // 只标记来源角色不合法；具体位置由服务端提供，不将助手文本或项目材料升级为用户授权。
        USER_AUTHORITY_REFERENCE_INVALID("用户委托须引用原始需求、用户对话、实际回答或修改意见；助手内容和项目材料不能作为用户委托来源。"),
        SOURCE_EVIDENCE_INVALID("来源编号必须存在，引文须逐字匹配该来源中的连续原文；不得以摘要、改写或拼接代替原文证据。"),
        SECTION_INVALID("各段落使用合法且不重复的 type、非空字符串 title 和字符串 content，保留四要素。TASK及已输出的可选段落须有实质正文；BACKGROUND、OUTPUT、CONSTRAINTS无独有信息时可用空字符串，不靠复述填满模块。"),
        REQUIRED_SECTIONS_MISSING("必须完整返回 BACKGROUND、TASK、OUTPUT、CONSTRAINTS 四个段落。"),
        AMBIGUITY_COUNT_INVALID("待确认事项使用顶层 ambiguities 字符串数组，最多八项；合并重复项但保留所有不同的实质未决条件。"),
        AMBIGUITY_VALUE_INVALID("每条待确认事项必须为非空字符串，最多五百字符，不得删除实质未决条件。"),
        SENSITIVE_CONTENT("使用不含凭据值的业务表述；隐私要求写成完整句子，避免 password: 或 apiKey= 等赋值形式；不得输出真实或伪造的密钥、密码、认证头或私钥。"),
        // 引用位置由模型安排，来源正文由服务端拥有；修复格式不能改写来源或放宽其作用域。
        REQUIREMENT_REFERENCE_INVALID("仅使用本次 requirementReferences 提供的 reference，在其 destination 对应段落中占独立一行；不得与正文、条件或否定语句拼接，也不得置于引用、示例或未来假设范围内。不得发明引用或更改来源要求；需要补充的独立说明另起一行。"),
        CONFIRMED_DECISION_MISSING("完整保留输入中用户已确认的答案和适用边界，不得替用户更改决定。"),
        RULE_CONFLICT("检查并改正执行要求与原始需求、明确确认答案及适用资料规则相反的内容；保留否定、条件、比较符、数值、单位和作用对象。取消保持原值不等于移除保持逻辑，向空字段补值不等于将字段清空。不得在另一段追加正确规则却保留矛盾指令。若原定交付为正文，直接改正 TASK 与 OUTPUT 中将其变为方案、提纲、问卷或等待补齐全部资料的指令；资料缺口仅限制对应内容，保留有依据的实质正文及用户明确的起草前确认要求。未决口径在正文、指标表、公式及伪代码中都保持未决，参数格写待确认，不填惯例、示例或临时默认口径；各指标分别命名参数，不套用通用分母，不把一项确认扩大到其他指标，仍须保留原定交付物。"),
        SOURCE_SCOPE_CONFLICT("资料取值与对象、属性、版本及适用条件分别核对。只写一版与另一版而未明确对应关系的资料，保持版本对应待核实；不得按出现次序绑定到具体版本或拼成统一规则。其他属性的版本证据不能证明本属性。"),
        OBJECT_BOUNDARY_CONFLICT("回到用户原称、实际回答和适用材料，修正对象数量冲突；保留完整名称及其所属关系。一项里的多个动作仍可逐项列出。修改发生冲突的动作、题目或正文，同时更新关联记录。"),
        ADDITION_COVERAGE_MISSING("补充项的 bodyQuotes 必须为非空数组，每个元素逐字引用 optimizedPrompt 中的一段单行正文。希望保留该补充时，先把它落实到正文，再引用实际片段。"),
        DELIVERY_LEVEL_CONFLICT("删除无用户依据的编写、改写或交付提示词指令，保留原定动作和成果。讨论提示词、引用原文和比较流程仍可照常表达。改正错误正文，不靠尾注掩盖矛盾。"),
        PROMPT_DELIVERY_MISSING("保留用户明确要求编写、改写或交付提示词的动作，并保留并列的其他成果。分节结果可在 TASK 或 OUTPUT 任一段说清，另一段无需重复。"),
        DATA_PROHIBITION_CONFLICT("保留用户禁止假设或虚构数据的要求，删除自行新增的测试、验证、演示或标注后可使用的例外；不能只在另一段重写禁令却保留例外。禁令覆盖所有用途，不能缩为仅不得冒充真实业务数据，也不能扩大成禁止可核实的真实示例资料；其他明确的数据限制和权限要求仍保留。"),
        METHOD_CONDITION_CONFLICT("依据未来数据分布选择检验是选择条件，不是禁止写检验名称；可说明候选名称和适用前提，不预先选定或承诺显著性。只有用户明确禁名时才保留该禁止。"),
        METHOD_PARAMETER_CONFLICT("确认年龄标准化不等于确认直接或间接方式，也不等于选择标准人口；具体方式、年份、来源和取值必须有独立的适用依据。无依据时只给候选与适用条件，不写成已确认或已确定，不默认或暂按某年人口，继续交付其他原定内容。"),
        PLAN_STRUCTURE_INVALID("summary 为非空字符串且不超过五百字符，questions 数组最多八项，不展示内部实现术语。"),
        PLAN_QUESTION_INVALID("问题 ID 唯一且仅含英文字母、数字、下划线或连字符，最长六十四字符；question 非空且最长三百字符，hint 最长五百字符；type 合法；最多四个简短示例。题干和 hint 不展示 TemplateCode、模板枚举代码、选择任务模板、确认缺失维度、缺失维度等内部术语。"),
        PLAN_OPTION_INVALID("选项 ID 唯一且最长六十四字符；label与answer必须非空，label 最长一百二十字符，description 和 recommendationReason 最长三百字符，answer 最长一千五百字符；选择题保留二至五项，FREE_TEXT 的 options 必须为空；多选答案合计含分隔符不能超过一千五百字符。"),
        PLAN_RECOMMENDATION_INVALID("每道题至多一个 recommended=true，没有唯一依据时可以全部为 false；完整保留合法问题、选项及答案。");

        private final String repairInstruction;

        Reason(String repairInstruction) { this.repairInstruction = repairInstruction; }

        /** 返回不含用户内容的静态修复提示。 */
        public String repairInstruction() { return repairInstruction; }
    }
}
