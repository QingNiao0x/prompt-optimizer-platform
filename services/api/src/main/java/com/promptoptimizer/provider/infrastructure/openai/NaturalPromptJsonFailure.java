package com.promptoptimizer.provider.infrastructure.openai;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonStreamContext;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.promptoptimizer.provider.domain.NaturalResponseFieldPath;
import com.promptoptimizer.provider.domain.ProviderResponseValidationException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * 为自然阶段的解析失败提供固定原因和安全字段位置；原始响应只在本次调用内检查。
 * 保留严格拒绝行为，不从重复字段中挑选值，也不把异常消息中的模型文字发送到日志。
 * @author QingNiao
 * @since 0.1.0
 */
final class NaturalPromptJsonFailure {
    private NaturalPromptJsonFailure() { }

    /** DTO拒绝未知字段或错误类型时只提取白名单路径，保留原cause且不回显失败值。 */
    static ProviderResponseValidationException mapping(JsonMappingException cause) {
        var parts = new ArrayList<String>();
        for (var reference : cause.getPath()) {
            if (reference.getFieldName() != null) {
                if (!isFieldName(reference.getFieldName())) {
                    return new ProviderResponseValidationException(
                            ProviderResponseValidationException.Reason.NATURAL_FIELD_INVALID, "response", cause);
                }
                parts.add(reference.getFieldName());
            } else if (reference.getIndex() >= 0) {
                if (reference.getIndex() > 9999) {
                    return new ProviderResponseValidationException(
                            ProviderResponseValidationException.Reason.NATURAL_FIELD_INVALID, "response", cause);
                }
                parts.add("[" + reference.getIndex() + "]");
            }
        }
        return new ProviderResponseValidationException(ProviderResponseValidationException.Reason.NATURAL_FIELD_INVALID,
                safePath(parts), cause);
    }

    /** 为已有的有限重试补充当前字段的预期类型，不回显Jackson异常消息、类名或值。 */
    static String repairInstruction(ProviderResponseValidationException failure) {
        String base = failure.getReason().repairInstruction();
        if (failure.getReason() != ProviderResponseValidationException.Reason.NATURAL_FIELD_INVALID) return base;
        if (failure.getCause() instanceof UnrecognizedPropertyException) {
            return base + "响应包含当前阶段契约之外的字段，请把实际要求放入契约定义的位置。";
        }
        if (failure.getField().equals("optimizedPrompt") || failure.getField().equals("summary")) {
            return base + "该字段必须是非空字符串。";
        }
        if (!(failure.getCause() instanceof MismatchedInputException mismatch) || mismatch.getTargetType() == null) return base;
        Class<?> expected = mismatch.getTargetType();
        if (expected == String.class) return base + "该字段必须是字符串。";
        if (expected.isEnum()) return base + "该字段必须使用契约列出的枚举字符串。";
        if (expected == Boolean.class || expected == boolean.class) return base + "该字段必须是JSON布尔值。";
        if (expected.isArray() || List.class.isAssignableFrom(expected)) return base + "该字段必须是JSON数组。";
        if (expected.isRecord()) return base + "该字段必须是契约定义的JSON对象。";
        return base;
    }

    /** 已知必填阶段字段为空时使用同一错误码与路径，不凭空补成合格响应。 */
    static ProviderResponseValidationException missing(String field) {
        return new ProviderResponseValidationException(ProviderResponseValidationException.Reason.NATURAL_FIELD_INVALID, field);
    }

    /** 只在原解析失败后扫描，完整对象的重复键优先定位，其他语法错误使用固定根路径。 */
    static ProviderResponseValidationException diagnose(ObjectMapper json, String content, Throwable cause) {
        var fields = new IdentityHashMap<JsonStreamContext, Set<String>>();
        try (var parser = json.getFactory().createParser(content)) {
            parser.disable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
            while (parser.nextToken() != null) {
                if (parser.currentToken() == JsonToken.FIELD_NAME) {
                    var context = parser.getParsingContext();
                    if (!fields.computeIfAbsent(context, ignored -> new HashSet<>()).add(parser.currentName())) {
                        return new ProviderResponseValidationException(
                                ProviderResponseValidationException.Reason.NATURAL_DUPLICATE_FIELD, path(context), cause);
                    }
                } else if (parser.currentToken() == JsonToken.END_OBJECT) {
                    fields.keySet().removeIf(context -> context.getParent() == parser.getParsingContext());
                }
            }
        } catch (IOException ignored) {
            // cause保留首个严格解析错误；扫描失败不输出解析器消息或猜测缺失结构。
        }
        return new ProviderResponseValidationException(
                ProviderResponseValidationException.Reason.NATURAL_JSON_INVALID, "response", cause);
    }

    /** 路径仅由契约字段及有限数组位置组成，未知字段整体降为根路径，防止字段名携带敏感值。 */
    private static String path(JsonStreamContext context) {
        var parts = new ArrayList<String>();
        for (var current = context; current != null && !current.inRoot(); current = current.getParent()) {
            if (current.inArray()) {
                if (current.getCurrentIndex() > 9999) return "response";
                parts.add("[" + current.getCurrentIndex() + "]");
            } else if (current.getCurrentName() != null) {
                if (!isFieldName(current.getCurrentName())) return "response";
                parts.add(current.getCurrentName());
            }
        }
        Collections.reverse(parts);
        return safePath(parts);
    }

    private static boolean isFieldName(String value) {
        return !value.isEmpty() && value.length() <= 120 && value.matches("[A-Za-z][A-Za-z0-9]*");
    }

    /** 先校验单个键，再校验拼接路径，避免模型自定义键伪装成多级契约路径。 */
    private static String safePath(List<String> parts) {
        String safe = NaturalResponseFieldPath.safe(String.join(".", parts).replace(".[", "["));
        return safe == null ? "response" : safe;
    }
}
