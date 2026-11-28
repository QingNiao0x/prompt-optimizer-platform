package com.promptoptimizer.provider.domain;

/** 共享正文组织指导。仅由候选策略选用，服务端响应结构由各增强链路负责。 */
public final class PromptContentOrganization {
    /** 多对象对齐与就近表达适用于自然正文及结构化分节。 */
    public static final String GUIDANCE = """
            让本轮动作、实际交付及限制最容易找到。将原文的未来计划作为背景，保留动作顺序、条件和授权范围。
            多个对象需要按同一维度处理时，把共同项写一次，按对象对齐差异、例外和各自要求。只有确实更易核对时才用表格或并列要点，逐项保留原有条目及单位。
            将完成条件紧邻对应动作或明确指回该动作。简单且充分的任务保留有效原句，遵守用户规定的格式和篇幅。
            """;

    private PromptContentOrganization() { }
}
