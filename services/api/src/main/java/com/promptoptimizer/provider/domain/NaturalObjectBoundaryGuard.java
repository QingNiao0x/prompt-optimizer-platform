package com.promptoptimizer.provider.domain;

import com.promptoptimizer.context.domain.FileSnippet;
import com.promptoptimizer.context.domain.MaterialPurpose;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 仅核对能从原始命名、明确数量或指定原型直接证明的对象数冲突。
 * 自由文本中的弱线索留给各阶段指导，避免把正常列举、页内动作或待确认选项误判为拆分。
 */
public final class NaturalObjectBoundaryGuard {
    private static final String NAME = "[「『“《\"]([^「『“《\"」』”》\\r\\n]{1,90})[」』”》\"]";
    private static final String JOIN = "(?:以及|或者|与|和|及|、|或)";
    private static final String CLASSIFIER = "\\s*(?:个|项|份|条|章|节|套|组|篇|张|部|本)\\s*(?:独立的?\\s*)?";
    // 比较数量所修饰的类型，避免把同名的两个内部功能当作两个独立页面。
    private static final String KIND = "(Tab\\s*页|[\\p{IsHan}]{1,10}?)(?=\\s*(?:$|[，、。；！？?!：:\\r\\n「『“《\"]|的|中|内|先|需|应|都|各|分别|是否|如何|进行|和|与))";
    private static final Pattern PAIR = Pattern.compile(NAME + "\\s*" + JOIN + "\\s*" + NAME
            + "\\s*(?:这)?(?:两|二|2)" + CLASSIFIER + KIND, Pattern.CASE_INSENSITIVE);
    private static final Pattern SINGLE = Pattern.compile(NAME + "\\s*(?:这|一|1)" + CLASSIFIER + KIND, Pattern.CASE_INSENSITIVE);
    private static final Pattern NAMED = Pattern.compile("(?:名为|名称为|标题为|题为)\\s*" + NAME
            + "\\s*的?\\s*(?:(?:一|1)" + CLASSIFIER + ")?" + KIND,
            Pattern.CASE_INSENSITIVE);
    private static final Pattern QUALIFIED_NAME = Pattern.compile("(?:一|1)" + CLASSIFIER + KIND + "\\s*" + NAME,
            Pattern.CASE_INSENSITIVE);
    private static final String BARE_NAME = "([\\p{IsHan}\\p{L}\\p{N}·-]{1,30}?)";
    private static final Pattern BARE_NAMED = Pattern.compile("(?:名为|名称为|标题为|题为)\\s*" + BARE_NAME
            + "\\s*的\\s*(?:这|一|1)" + CLASSIFIER + KIND, Pattern.CASE_INSENSITIVE);
    private static final String EDIT_VERB = "(?:修改|完善|调整|处理|更新|新增|实现|开发|维护|改造|制作|保留|配置|检查|核对|修订|补齐)";
    private static final Pattern BARE_PAIR = Pattern.compile(EDIT_VERB + "\\s*" + BARE_NAME + "\\s*" + JOIN
            + "\\s*" + BARE_NAME + "\\s*(?:这)?(?:两|二|2)" + CLASSIFIER + KIND, Pattern.CASE_INSENSITIVE);
    private static final String PAGE = "(Tab\\s*页|页签|页面|页)";
    private static final Pattern SEPARATE_PAGES = Pattern.compile(EDIT_VERB + "\\s*" + BARE_NAME + PAGE
            + "\\s*" + JOIN + "\\s*" + BARE_NAME + PAGE + "(?=的|中|内|[^\\p{IsHan}]|$)", Pattern.CASE_INSENSITIVE);
    private static final String SENTENCE_BREAKS = "[。；！？;!?\\r\\n]+";
    private static final String CLAUSE_BREAKS = "[，,]+";
    private static final Pattern NON_ASSERTIVE = Pattern.compile(
            "若|假设|如果|还是|可选|例如|错误示例|旧方案|避免|不要|不得|不应|并非|而非|不是|无需");
    private static final Pattern SPLIT = Pattern.compile("拆(?:分|开|成|为)|分[成为]");
    private static final Pattern MERGE = Pattern.compile("合(?:并|成|为)|整合");
    private static final Pattern AFFIRMATION = Pattern.compile("是的?|确认|同意|可以");
    private static final Pattern EXPLICIT_REPLY = Pattern.compile(
            "(?:请|确认|同意|可以)?\\s*(?:把这(?:个|一)(?:页签|页面|页|模块|文件))?\\s*"
            + "(?:拆分|拆开|拆成|拆为|合并|合成|合为)(?:[一两二12]个(?:独立)?(?:页签|页面|页|模块|文件)?)?");
    private static final Pattern NOT_AUTHORIZATION = Pattern.compile(
            "是否|要不要|可否|能否|评估|讨论|考虑|建议|待确认|待核实|(?:不|未)(?:确认|同意|需要|要|直接|自动)?(?:拆|分成|合|整合)");
    private static final Pattern DEMONSTRATIVE_SPLIT = Pattern.compile("(?:请)?把这(?:个|一)(页签|页面|页|模块|文件)拆(?:成|为)"
            + "两个(?:独立)?(?:页签|页面|页|模块|文件)?");
    private static final Pattern GENERIC_CONDITION = Pattern.compile(
            "^(?:若|如果|假设)(?:后续|最终|用户|明确|要求|需要|要|确认|确实|\\s)*(拆分|拆开|合并)$");
    private static final Pattern TAB_LABEL = Pattern.compile(
            "<([a-z][a-z0-9-]*)\\b[^<>]*\\srole\\s*=\\s*[\"']tab[\"'][^<>]*>\\s*([^<>\\r\\n]+?)\\s*</\\1\\s*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern TAB_REFERENCE = Pattern.compile("^\\s*(?:Tab\\s*页|页签)", Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML_REFERENCE = Pattern.compile(
            "[「『“\"']([^「『“\"'」』”\\r\\n]+\\.html)[」』”\"']|([\\p{L}\\p{N}_./:\\\\-]+\\.html)(?![\\p{L}\\p{N}._-])",
            Pattern.CASE_INSENSITIVE);

    private NaturalObjectBoundaryGuard() { }

    /** 冲突只用固定字段定位。现有的同阶段修复可重写问题或正文，原文和题答保持原样。 */
    public static void validate(NaturalPromptInput input, String candidate, String field) {
        if (!NaturalPromptExecutionDetailsInstructions.OBJECT_BOUNDARY_VERSION.equals(input.strategyVersion())
                || candidate == null) return;
        var userText = Stream.concat(Stream.of(input.rawPrompt()), input.actualAnswers().stream().map(answer -> answer.answer()));
        var revisionAndConversation = Stream.concat(input.conversation().stream()
                .filter(message -> "user".equals(message.role())).map(message -> message.content()),
                input.revision() == null ? Stream.empty() : Stream.concat(
                        input.revision().earlierFeedback().stream(), Stream.of(input.revision().feedback())));
        var authority = Stream.concat(userText, revisionAndConversation).filter(Objects::nonNull).toList();
        for (String sentence : candidate.split(SENTENCE_BREAKS)) {
            String condition = "";
            for (String clause : sentence.split(CLAUSE_BREAKS)) {
                if (!NON_ASSERTIVE.matcher(clause).find()) {
                    String precedingClause = condition;
                    pairs(clause).forEach(pair -> {
                        if (!conditionsChange(precedingClause, pair, SPLIT)
                                && splitsProtectedName(input, authority, pair)) throw conflict(field);
                    });
                    var single = SINGLE.matcher(clause);
                    while (single.find()) {
                        String label = single.group(1), kind = kind(single.group(2));
                        if (authority.stream().anyMatch(value -> explicitlyNames(value, label, kind))) continue;
                        var originalPair = authority.stream().flatMap(NaturalObjectBoundaryGuard::statedPairs)
                                .filter(pair -> pair.matchesKind(kind) && pair.forms(label)).findFirst();
                        if (originalPair.isPresent() && !conditionsChange(condition, originalPair.get(), MERGE)
                                && !authorizes(input, authority, originalPair.get(), MERGE)) {
                            throw conflict(field);
                        }
                    }
                }
                condition = clause;
            }
        }
    }

    /** 仅让同对象条件，或紧邻且未说明其他对象的结构条件，约束下一分句。 */
    private static boolean conditionsChange(String condition, ObjectPair pair, Pattern action) {
        if (!condition.strip().matches("^(?:若|如果|假设).*")) return false;
        var change = action.matcher(condition);
        return change.find() && (GENERIC_CONDITION.matcher(condition.strip()).matches()
                || pair.isMentionedIn(condition, action));
    }

    /** 原文明确命名或原型给出完整标签时，才检查拟议的两个独立对象。 */
    private static boolean splitsProtectedName(NaturalPromptInput input, List<String> authority, ObjectPair pair) {
        if (statedPairs(input.rawPrompt()).anyMatch(existing -> existing.sameObjects(pair))) return false;
        boolean protectedName = authority.stream().flatMap(NaturalObjectBoundaryGuard::explicitNames)
                .anyMatch(name -> pair.matchesKind(name.kind()) && pair.forms(name.label()));
        return (protectedName || namedPrototypeTab(input, pair.left(), pair.right(), pair.kind()))
                && !authorizes(input, authority, pair, SPLIT);
    }

    /** 先用实际回答确认动作，再用题干定位对象。题干本身不能授予新权限。 */
    private static boolean authorizes(NaturalPromptInput input, List<String> authority, ObjectPair pair, Pattern action) {
        if (authority.stream().anyMatch(source -> authorizesInText(source, pair, action))) return true;
        return input.actualAnswers().stream().anyMatch(answer -> {
            String reply = answer.answer().strip().replaceFirst("[。！!]+$", "");
            boolean namesCurrentObject = pair.isMentionedIn(answer.question(), action);
            boolean confirmedReply = (EXPLICIT_REPLY.matcher(reply).matches() && action.matcher(reply).find())
                    || (AFFIRMATION.matcher(reply).matches() && !answer.question().matches(".*(?:还是|或者|二选一).*"));
            if (namesCurrentObject && confirmedReply && action.matcher(answer.question()).find()) return true;
            // 无具名题干时，只有明确说出拆分目标类型且原需求只有一个对应具名对象，才可解析“这个页签”。
            if (action != SPLIT || !explicitSplitOfKind(reply, pair)
                    || !answer.question().strip().matches("(?:是否|要不要|需不需要)(?:需要)?(?:拆分|拆开)[？?]?")) return false;
            var names = explicitNames(input.rawPrompt()).filter(name -> pair.matchesKind(name.kind())).distinct().toList();
            return names.size() == 1 && pair.forms(names.getFirst().label());
        });
    }

    /** 独立动作、疑问、否定和示例不能放行另一个对象的变更。 */
    private static boolean authorizesInText(String source, ObjectPair pair, Pattern action) {
        for (String sentence : source.split("[。；;\\r\\n]+")) {
            if (sentence.strip().matches(".*[？?]$")) continue;
            for (String clause : sentence.split(CLAUSE_BREAKS)) {
                if (NON_ASSERTIVE.matcher(clause).find() || NOT_AUTHORIZATION.matcher(clause).find()) continue;
                if (action.matcher(clause).find() && pair.isMentionedIn(clause, action)) return true;
                var anaphor = DEMONSTRATIVE_SPLIT.matcher(clause.strip());
                if (action == SPLIT && anaphor.matches() && pair.matchesKind(anaphor.group(1))) {
                    var names = explicitNames(source).filter(name -> pair.matchesKind(name.kind())).distinct().toList();
                    if (names.size() == 1 && pair.forms(names.getFirst().label())) return true;
                }
            }
        }
        return false;
    }

    /** 题干省略名称的兼容处理仍要求实际回答带适用的拆分动作和对象类型。 */
    private static boolean explicitSplitOfKind(String reply, ObjectPair pair) {
        var match = Pattern.compile("(?:请|确认|同意)?(?:把这(?:个|一)?)?(?:拆成|拆为)(?:两|二|2)"
                + CLASSIFIER + KIND).matcher(reply);
        return match.matches() && pair.matchesKind(kind(match.group(1)));
    }

    private static boolean explicitlyNames(String source, String label, String kind) {
        return explicitNames(source).anyMatch(name -> name.label().equals(label) && name.kind().equals(kind));
    }

    /** 命名语句和带数量的单对象语句共同构成可用锚点。 */
    private static Stream<NamedObject> explicitNames(String source) {
        return Stream.concat(Stream.of(NAMED, SINGLE, BARE_NAMED).flatMap(pattern -> pattern.matcher(source).results())
                .map(match -> new NamedObject(match.group(1), kind(match.group(2)))),
                QUALIFIED_NAME.matcher(source).results().map(match -> new NamedObject(match.group(2), kind(match.group(1)))));
    }

    /** 无引号时需有明确数量，或两个名称都带页面后缀。 */
    private static Stream<ObjectPair> pairs(String source) {
        var counted = Stream.of(PAIR, BARE_PAIR).flatMap(pattern -> pattern.matcher(source).results())
                .map(match -> new ObjectPair(match.group(1), match.group(2), kind(match.group(3))));
        var repeated = SEPARATE_PAGES.matcher(source).results()
                .filter(match -> kind(match.group(2)).equals(kind(match.group(4))))
                .map(match -> new ObjectPair(match.group(1), match.group(3), kind(match.group(2))));
        return Stream.concat(counted, repeated);
    }

    /** 假设和否定中的候选结构不能覆盖原有明确对象。 */
    private static Stream<ObjectPair> statedPairs(String source) {
        return Stream.of(source.split(SENTENCE_BREAKS)).filter(sentence -> !NON_ASSERTIVE.matcher(sentence).find())
                .flatMap(NaturalObjectBoundaryGuard::pairs);
    }

    /** 利用已授权上下文中的完整标签，且原文必须直接指向该文件及该页签。服务端不读取路径。 */
    private static boolean namedPrototypeTab(NaturalPromptInput input, String left, String right, String kind) {
        if (!kind.equals("页签") && !kind.equals("页")) return false;
        var candidates = Stream.of(input.context(), input.planningContext()).filter(Objects::nonNull)
                .flatMap(context -> context.fileSnippets().stream())
                .filter(file -> file.purpose() != MaterialPurpose.STYLE_REFERENCE && file.purpose() != MaterialPurpose.DIAGNOSTIC_REFERENCE)
                .filter(file -> file.content() != null && file.path() != null)
                .toList();
        return HTML_REFERENCE.matcher(input.rawPrompt()).results()
                .map(match -> normalizePath(match.group(1) == null ? match.group(2) : match.group(1)))
                .distinct()
                .flatMap(reference -> snippetsForReference(candidates, reference))
                .flatMap(file -> TAB_LABEL.matcher(file.content()).results())
                .map(match -> match.group(2))
                .filter(label -> joins(label, left, right))
                .anyMatch(label -> Pattern.compile(Pattern.quote(label) + "\\s*(?:Tab\\s*页|页签)", Pattern.CASE_INSENSITIVE)
                        .matcher(input.rawPrompt()).find());
    }

    /** 精确路径优先。仅当同一路径后缀在已选材料中指向唯一文件时，才把相对路径当作证据。 */
    private static Stream<FileSnippet> snippetsForReference(List<FileSnippet> candidates, String reference) {
        boolean qualified = reference.contains("/");
        if (qualified) {
            var exact = candidates.stream().filter(file -> normalizePath(file.path()).equals(reference)).toList();
            if (!exact.isEmpty()) return exact.stream();
        }
        var compatible = candidates.stream().filter(file -> {
            String path = normalizePath(file.path());
            if (!qualified) return path.equals(reference) || path.endsWith("/" + reference);
            return path.endsWith("/" + reference) || (path.contains("/") && reference.endsWith("/" + path));
        }).toList();
        return compatible.stream().map(file -> normalizePath(file.path())).distinct().count() == 1
                ? compatible.stream() : Stream.empty();
    }

    /** 比较输入中已有的路径文本，不访问文件系统。 */
    private static String normalizePath(String path) {
        return path.strip().replace('\\', '/').replaceFirst("^\\./", "").toLowerCase(Locale.ROOT);
    }

    /** 仅比较完整证据和候选中已分开的两个名字，从不按连接词切割来源。 */
    private static boolean joins(String label, String left, String right) {
        return label.strip().matches(Pattern.quote(left.strip()) + "\\s*" + JOIN + "\\s*" + Pattern.quote(right.strip()));
    }

    /** 两种常见页签写法指向同一对象类型，其余类型保留原文。 */
    private static String kind(String value) {
        return TAB_REFERENCE.matcher(value).matches() ? "页签" : value;
    }

    private record NamedObject(String label, String kind) { }

    private record ObjectPair(String left, String right, String kind) {
        boolean matchesKind(String other) {
            return kind.equals(other) || (kind.equals("页") && (other.equals("页面") || other.equals("页签")))
                    || (other.equals("页") && (kind.equals("页面") || kind.equals("页签")));
        }

        boolean forms(String label) {
            return joins(label, left, right) || joins(label, right, left);
        }

        boolean sameObjects(ObjectPair other) {
            return matchesKind(other.kind()) && ((left.equals(other.left()) && right.equals(other.right()))
                    || (left.equals(other.right()) && right.equals(other.left())));
        }

        /** 裸名称须紧邻对象类型或结构动作，防止同名前缀的资料替页面授权。 */
        boolean isMentionedIn(String text, Pattern action) {
            String name = "(?:" + Pattern.quote(left) + "\\s*" + JOIN + "\\s*" + Pattern.quote(right)
                    + "|" + Pattern.quote(right) + "\\s*" + JOIN + "\\s*" + Pattern.quote(left) + ")";
            String objectKind = matchesKind("页") ? "(?:Tab\\s*页|页签|页面|页)" : Pattern.quote(kind);
            String afterName = "(?=\\s*(?:" + objectKind + "(?=\\s*(?:是否|需|要|的|" + action.pattern()
                    + "|\\p{Punct}|[。？！，]|$))|" + action.pattern() + "|\\p{Punct}|[。？！，]|$))";
            return Pattern.compile("[「『“《\"]?" + name + "[」』”》\"]?" + afterName, Pattern.CASE_INSENSITIVE)
                    .matcher(text).find() || pairs(text).anyMatch(this::sameObjects);
        }
    }

    /** 使用既有有限重试协议，日志不记录名称、正文或源码。 */
    private static ProviderResponseValidationException conflict(String field) {
        return new ProviderResponseValidationException(
                ProviderResponseValidationException.Reason.OBJECT_BOUNDARY_CONFLICT, field);
    }
}
