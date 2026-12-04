package com.promptoptimizer.provider.domain;

import java.util.regex.Pattern;

/**
 * 自然响应解析、修复提示和审计共用的安全字段路径。只识别固定契约名和有界下标。
 *
 * @author QingNiao
 * @since 0.1.0
 */
public final class NaturalResponseFieldPath {
    private static final String SCOPE_INDEX = "(?:[0-9]|[1-5][0-9]|6[0-3])";
    private static final String SCOPE_EVIDENCE = "(?:userEvidence|detailEvidence)(?:\\[" + SCOPE_INDEX
            + "\\](?:\\.(?:sourceId|quote|quoteRef))?)?";
    private static final String TASK_FIELD = "(?:requirements|additions|openDecisions|unaskedDecisions|goal|deliverable|"
            + "inputReadiness|text|dimensions|evidence|sourceId|quote|bodyQuotes|gap|benefit|issue|impact|kind)";
    private static final String QUESTION_FIELD = "(?:type|id|question|hint|options|examples|allowCustomAnswer|recommendedOptionId|"
            + "label|description|answer|recommended|recommendationReason|decisionBasis|issue|kind|whyAsk|answerDifference)";
    private static final String INDEX = "(?:\\[[0-9]{1,4}\\])?";
    private static final Pattern PATH = Pattern.compile(
            "(?:optimizedPrompt|framework|summary|response"
            + "|task(?:\\." + TASK_FIELD + INDEX + "){0,6}"
            + "|questions" + INDEX + "(?:\\." + QUESTION_FIELD + INDEX + "){0,5}"
            + "|actions(?:\\[" + SCOPE_INDEX + "\\](?:\\.(?:text|timing|condition|" + SCOPE_EVIDENCE + "))?)?"
            + "|response\\.(?:basis|description|" + SCOPE_EVIDENCE + "))");

    private NaturalResponseFieldPath() { }

    /** 返回可记录的契约路径。陌生字段名和异常下标由调用方归到响应级别。 */
    public static String safe(String value) {
        return value != null && value.length() <= 120 && PATH.matcher(value).matches() ? value : null;
    }
}
