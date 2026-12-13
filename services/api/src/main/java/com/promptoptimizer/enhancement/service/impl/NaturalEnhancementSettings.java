package com.promptoptimizer.enhancement.service.impl;

import com.promptoptimizer.provider.domain.NaturalPromptCoreRepairInstructions;
import com.promptoptimizer.provider.domain.NaturalPromptExecutionDetailsInstructions;
import com.promptoptimizer.provider.domain.NaturalPromptInstructions;
import com.promptoptimizer.provider.domain.NaturalPromptInternalDesignInstructions;
import com.promptoptimizer.provider.domain.NaturalPromptPlanContextInstructions;
import com.promptoptimizer.provider.domain.NaturalPromptProjectTaskInstructions;
import com.promptoptimizer.provider.domain.NaturalPromptSimplifiedInstructions;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * 自然增强新请求的服务端采用开关；历史显式版本、结构化链及其他工具不使用此开关。
 * 新请求采用已独立验证的门控、材料与动作边界修复；STABLE保留31回退，浏览器不能选择实验版本。
 *
 * @author QingNiao
 * @since 0.1.0
 */
@Component
@Validated
@ConfigurationProperties(prefix = "app.enhancement.natural")
public class NaturalEnhancementSettings {
    /** 新请求使用对象边界指导；显式配置和历史按各自版本处理。 */
    public enum Profile {
        STABLE, CORE_REPAIR, ACTION_BOUNDARY_REPAIR, COMPLETION_BASIS_REPAIR,
        /** 采用已验证的阶段协议、已答状态及来源关联修复，继续沿用v3正文补全原则。 */ PLAN_CONTEXT_REPAIR,
        /** 精简正文指导尚未证明作品收益，仅供显式对照，不随工程修复默认采用。 */ SIMPLIFIED,
        /** 仅调整原任务内部设计补全的候选，实际作品验收后再决定采用。 */ INTERNAL_DESIGN,
        /** 修复自然协议定位及明确限制的范围表达，复用v4来源与题答保护。 */ PROTOCOL_SCOPE_REPAIR,
        /** 正文指导与诊断减负候选，需同信息作品验证后采用。 */ BALANCED,
        /** 需求表达指导，按表达质量及受影响执行风险验证后采用。 */ EXPRESSION,
        /** 独立采用跨阶段材料来源与固定首稿记录修复，正文和Plan逐字复用v5。 */ MATERIAL_HANDOFF_REPAIR,
        /** 从委托和材料确定需核查的对象与执行条件，复用 v6 的来源传递与权限边界。 */ PROJECT_TASK,
        /** 显式验证正文的必要执行细节与篇幅调节，范围准备与Plan继续使用v6。 */ EXECUTION_DETAILS,
        /** 回退至当前任务指导的上一版，仍使用相同的阶段协议。 */ CURRENT_TASK_V2,
        /** 显式选择正文组织候选用于对照；日常请求继续使用 CURRENT_TASK。 */ ORGANIZATION_CANDIDATE,
        /** 候选范围只携带出处与阶段，供正文和 Plan 直接从原始资料理解决定。 */ DECISION_SCOPE_CANDIDATE,
        /** 与日常策略比较单段正文补全，准备和 Plan 沿用日常策略。 */ SELECTIVE_COMPLETION_CANDIDATE,
        /** 对照原任务内的主动补全，沿用现有来源、Plan 和交付保护。 */ GROUNDED_STEPS_CANDIDATE,
        /** 显式对照以执行后果选择补充，普通请求继续使用 CURRENT_TASK。 */ PRACTICAL_DETAILS_CANDIDATE,
        /**
         * 新请求默认，对应 execution-details-v9。沿用 v3 的交付保护，并补上对象名称、数量、所属关系和局部材料边界。
         * 已保存的 v3 及更早记录按原版本重放，不随这次默认切换改写。
         */
        CURRENT_TASK
    }

    @NotNull
    private Profile profile = Profile.CURRENT_TASK;

    /** 读取服务端配置，不从模型输出或用户任务文本推断采用策略。 */
    public Profile getProfile() { return profile; }

    /** 非法或空配置在绑定/启动时失败，不静默换成其他候选。 */
    public void setProfile(Profile profile) { this.profile = java.util.Objects.requireNonNull(profile); }

    /** 新请求、访客增强与Plan使用一致的策略；保存历史的调用方仍显式指定原版本。 */
    public String strategyVersion() {
        return switch (profile) {
            case MATERIAL_HANDOFF_REPAIR -> com.promptoptimizer.provider.domain.NaturalPromptMaterialHandoffInstructions.VERSION;
            case EXECUTION_DETAILS -> NaturalPromptExecutionDetailsInstructions.VERSION;
            case CURRENT_TASK_V2 -> NaturalPromptExecutionDetailsInstructions.CURRENT_TASK_VERSION;
            case CURRENT_TASK -> NaturalPromptExecutionDetailsInstructions.OBJECT_BOUNDARY_VERSION;
            case ORGANIZATION_CANDIDATE -> NaturalPromptExecutionDetailsInstructions.ORGANIZATION_VERSION;
            case DECISION_SCOPE_CANDIDATE -> NaturalPromptExecutionDetailsInstructions.DECISION_SCOPE_VERSION;
            case SELECTIVE_COMPLETION_CANDIDATE -> NaturalPromptExecutionDetailsInstructions.SELECTIVE_COMPLETION_VERSION;
            case GROUNDED_STEPS_CANDIDATE -> NaturalPromptExecutionDetailsInstructions.GROUNDED_STEPS_VERSION;
            case PRACTICAL_DETAILS_CANDIDATE -> NaturalPromptExecutionDetailsInstructions.PRACTICAL_DETAILS_VERSION;
            case PROJECT_TASK -> NaturalPromptProjectTaskInstructions.EVIDENCE_VERSION;
            case EXPRESSION -> com.promptoptimizer.provider.domain.NaturalPromptExpressionInstructions.VERSION;
            case BALANCED -> com.promptoptimizer.provider.domain.NaturalPromptBalancedInstructions.VERSION;
            case STABLE -> NaturalPromptInstructions.CURRENT_VERSION;
            case CORE_REPAIR -> NaturalPromptCoreRepairInstructions.VERSION;
            case ACTION_BOUNDARY_REPAIR -> NaturalPromptCoreRepairInstructions.ACTION_BOUNDARY_VERSION;
            case COMPLETION_BASIS_REPAIR -> NaturalPromptCoreRepairInstructions.COMPLETION_BASIS_VERSION;
            case PLAN_CONTEXT_REPAIR -> NaturalPromptPlanContextInstructions.VERSION;
            case SIMPLIFIED -> NaturalPromptSimplifiedInstructions.VERSION;
            case INTERNAL_DESIGN -> NaturalPromptInternalDesignInstructions.VERSION;
            case PROTOCOL_SCOPE_REPAIR -> com.promptoptimizer.provider.domain.NaturalPromptProtocolRepairInstructions.VERSION;
        };
    }
}
