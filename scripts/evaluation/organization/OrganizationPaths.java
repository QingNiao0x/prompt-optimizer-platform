import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.promptoptimizer.context.domain.ContextSnapshot;
import com.promptoptimizer.context.dto.ContextAnalysisRequest;
import com.promptoptimizer.context.service.ContextAnalyzer;
import com.promptoptimizer.enhancement.domain.*;
import com.promptoptimizer.enhancement.dto.*;
import com.promptoptimizer.enhancement.service.impl.*;
import com.promptoptimizer.identity.service.*;
import com.promptoptimizer.policy.service.impl.ProtectedContextFilterImpl;
import com.promptoptimizer.provider.domain.*;
import com.promptoptimizer.provider.infrastructure.openai.*;
import com.promptoptimizer.provider.service.PlatformModelCatalog;
import com.promptoptimizer.template.domain.PromptTemplate;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import org.springframework.web.client.RestClient;

/** 载入合成任务，经生产增强服务与适配器执行，短期会话复用本机验收主体。 */
public class OrganizationPaths {
    private static final String MODEL = "deepseek-v4-flash";
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();
    private final PlanningSessionServiceImpl sessions;
    private final NaturalEnhancementService natural;
    private final OpenAiCompatibleProperties properties;
    private final boolean decisionTrial;

    private OrganizationPaths(Path account, int port, boolean decisionTrial) throws Exception {
        this.decisionTrial = decisionTrial;
        JsonNode fixture = JSON.readTree(account.toFile());
        if (!fixture.path("identifier").asText().startsWith("qa_")) throw new IllegalStateException("验收主体不符");
        CurrentActor actor = () -> new ActorIdentity(UUID.fromString(fixture.path("userId").asText()),
                UUID.fromString(fixture.path("tenantId").asText()), UUID.fromString(fixture.path("workspaceId").asText()),
                "fixture@local", "合成验收");
        ContextAnalyzer analyzer = request -> snapshot(request.customDescription());
        var filter = new ProtectedContextFilterImpl();
        sessions = new PlanningSessionServiceImpl(new InMemoryPlanningSessionStore(), analyzer, filter, actor);
        var model = new PlatformModelCatalog.ModelEntry(new UUID(0, 1), MODEL, "legacy", MODEL, MODEL, true, true, 0);
        PlatformModelCatalog catalog = new PlatformModelCatalog() {
            public ModelEntry resolve(String value) { return model; }
            public List<ModelEntry> available() { return List.of(model); }
            public List<ModelEntry> all() { return available(); }
            public List<RouteEntry> routes() { return List.of(); }
            public ModelEntry create(ModelChange change) { throw new UnsupportedOperationException(); }
            public ModelEntry update(UUID id, ModelChange change) { throw new UnsupportedOperationException(); }
            public void delete(UUID id) { throw new UnsupportedOperationException(); }
        };
        properties = new OpenAiCompatibleProperties();
        properties.setEndpoint(URI.create("http://127.0.0.1:" + port + "/chat/completions"));
        properties.setApiKey("local-ledger");
        properties.setModel(MODEL);
        properties.setModels(List.of(MODEL));
        properties.setMaxTokens(5200);
        properties.setTemperature(0.2);
        properties.setJsonResponseFormatEnabled(true);
        natural = new NaturalEnhancementService(analyzer, filter, sessions, actor, catalog,
                new OpenAiCompatibleNaturalPromptProvider(RestClient.create(), JSON, properties, (PlatformModelCatalog) null));
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 2 && args[0].equals("--replay-answers")) {
            replayAnswers(Path.of(args[1]));
            return;
        }
        boolean decisionTrial = args.length == 5 && Set.of("v5", "v6", "v7", "v8").contains(args[4]);
        if (!(args.length == 4 || decisionTrial)) throw new IllegalArgumentException("评测参数无效");
        String candidateVersion = switch (args.length == 5 ? args[4] : "v4") {
            case "v8" -> NaturalPromptExecutionDetailsInstructions.PRACTICAL_DETAILS_VERSION;
            case "v7" -> NaturalPromptExecutionDetailsInstructions.GROUNDED_STEPS_VERSION;
            case "v6" -> NaturalPromptExecutionDetailsInstructions.SELECTIVE_COMPLETION_VERSION;
            case "v5" -> NaturalPromptExecutionDetailsInstructions.DECISION_SCOPE_VERSION;
            default -> NaturalPromptExecutionDetailsInstructions.ORGANIZATION_VERSION;
        };
        var paths = new OrganizationPaths(Path.of(args[0]), Integer.parseInt(args[1]), decisionTrial);
        var samples = JSON.readTree(Path.of(args[2]).toFile());
        Path root = Path.of(args[3]);
        for (JsonNode sample : samples) {
            String id = sample.path("id").asText();
            var defaults = sample.path("structured").asBoolean() ? List.of("natural", "structured") : List.of("natural");
            var forms = frozenChoices(sample, "forms", defaults, List.of("natural", "structured"), decisionTrial);
            var workflows = frozenChoices(sample, "workflows", List.of("direct", "normal-plan", "equal-plan"),
                    List.of("direct", "normal-plan", "equal-plan"), decisionTrial);
            var arms = decisionTrial && (id.hashCode() & 1) == 1 ? List.of(true, false) : List.of(false, true);
            for (String form : forms) {
                if (workflows.contains("direct")) {
                    for (boolean candidate : arms) paths.run(sample, id, form, "direct", candidate, root, candidateVersion);
                }
            }
            if (forms.contains("natural") && !sample.path("planType").asText().isBlank()) {
                for (boolean candidate : arms) {
                    if (workflows.contains("normal-plan")) paths.run(sample, id, "natural", "normal-plan", candidate, root, candidateVersion);
                    if (workflows.contains("equal-plan") && sample.has("answer")) paths.run(sample, id, "natural", "equal-plan", candidate, root, candidateVersion);
                }
            }
        }
    }

    /** 新批次可冻结每题的模式和流程，配置有误时在该题首个请求前报错。 */
    private static List<String> frozenChoices(JsonNode sample, String key, List<String> defaults,
            List<String> allowed, boolean decisionTrial) {
        if (!decisionTrial || !sample.has(key)) return defaults;
        var choices = new ArrayList<String>();
        for (var entry : sample.path(key)) {
            if (!allowed.contains(entry.asText()) || choices.contains(entry.asText())) throw new IllegalArgumentException(key);
            choices.add(entry.asText());
        }
        if (choices.isEmpty()) throw new IllegalArgumentException(key);
        return choices;
    }

    /** 空问题和正常提问均走真实 Plan 登记，等信息臂登记同题同答。 */
    private void run(JsonNode sample, String id, String form, String path, boolean candidate, Path root,
            String candidateVersion) throws Exception {
        String raw = sample.path("raw").asText(), material = sample.path("material").asText();
        if ((candidateVersion.equals(NaturalPromptExecutionDetailsInstructions.SELECTIVE_COMPLETION_VERSION)
                || candidateVersion.equals(NaturalPromptExecutionDetailsInstructions.GROUNDED_STEPS_VERSION)
                || candidateVersion.equals(NaturalPromptExecutionDetailsInstructions.PRACTICAL_DETAILS_VERSION))
                && !form.equals("natural")) throw new IllegalArgumentException("该候选只对照自然增强");
        String version = candidate ? candidateVersion : NaturalPromptExecutionDetailsInstructions.DELIVERY_BOUNDARY_VERSION;
        ObjectNode output = JSON.createObjectNode().put("id", id).put("form", form).put("workflow", path)
                .put("arm", candidate ? "candidate" : "baseline");
        if (decisionTrial) output.put("guidance", form.equals("natural") ? version : candidate ? "DECISION_SCOPE" : "DEFAULT");
        String file = String.join("_", id, form, path, output.path("arm").asText()) + ".json";
        Path target = root.resolve(file);
        if (Files.exists(target)) throw new IllegalStateException("已记录样本");
        Files.writeString(root.resolve("current-job.txt"), file);
        try {
            PlanConfirmation confirmation = null;
            if (path.equals("normal-plan")) {
                var plan = natural.plan(new OptimizationPlanRequest(raw, material, List.of(), null, MODEL), version);
                output.set("questions", JSON.valueToTree(plan.questions()));
                var answers = new ArrayList<PlanAnswer>();
                // 合成答卷只回答确实匹配的独立问题。其他问题或选项原样保留供评阅。
                String expected = sample.path("match").asText();
                var matching = plan.questions().stream().filter(q -> !expected.isBlank() && q.question().matches(expected)).toList();
                if (decisionTrial) {
                    answers.addAll(answerDecision(sample, plan.questions()));
                } else if (matching.size() == 1 && plan.questions().size() == 1 && matching.getFirst().allowCustomAnswer()) {
                    var question = matching.getFirst();
                    answers.add(new PlanAnswer(question.id(), question.question(), sample.path("answer").asText()));
                }
                if (plan.questions().size() != answers.size()) {
                    output.put("status", "QUESTIONS_REQUIRE_REVIEW");
                } else {
                    confirmation = new PlanConfirmation(plan.planId(), null, answers);
                }
            } else if (path.equals("equal-plan")) {
                var question = new PlanQuestion("fixed-choice", sample.path("question").asText(), "合成对照的同一决定",
                        PlanQuestionType.FREE_TEXT, List.of(), List.of(), true);
                var registered = sessions.registerPlan(raw, material, List.of(), sessions.resolveForPlan(null, raw, material),
                        List.of(question), MODEL);
                confirmation = new PlanConfirmation(registered.planId(), null, List.of(
                        new PlanAnswer(question.id(), question.question(), sample.path("answer").asText())));
            }
            if (decisionTrial && confirmation != null) {
                output.set("submittedAnswers", JSON.valueToTree(confirmation.answers()));
            }
            if (!output.has("status")) {
                if (form.equals("natural")) {
                    var request = new OptimizationRequest(raw, new ContextAnalysisRequest(material, List.of()),
                            new EnhancementOptions(TemplateCode.AUTO, false, true, PromptFormat.COMPACT),
                            List.of(), PermissionPolicyInput.empty(), confirmation, MODEL);
                    var result = natural.optimize(request, version);
                    output.put("body", result.optimizedPrompt()).set("actualAnswers", JSON.valueToTree(result.confirmedPlanAnswers()));
                    if (decisionTrial) output.put("chainVersion", result.chainVersion());
                } else {
                    var context = snapshot(material);
                    var template = new PromptTemplate(TemplateCode.GENERAL, "按原定任务交付。", "保留事实。");
                    var request = new EnhancementProviderRequest(raw, context, template, List.of(), List.of(), List.of(),
                            new EnhancementOptions(TemplateCode.AUTO, false, true, PromptFormat.STRUCTURED), MODEL);
                    var adapter = decisionTrial && candidate
                            ? new OpenAiCompatiblePromptEnhancementProvider(RestClient.create(), JSON, properties, null,
                                    PromptContentOrganization.Profile.DECISION_SCOPE)
                            : new OpenAiCompatiblePromptEnhancementProvider(RestClient.create(), JSON, properties, null, candidate);
                    var result = adapter.enhanceValidated(request, response -> new OptimizationResultAssembler().assemble(response,
                            context, template, List.of(), List.of(), false, List.of(), 0, raw));
                    output.put("body", result.optimizedPrompt()).set("ambiguities", JSON.valueToTree(result.ambiguities()));
                }
                output.put("status", "DELIVERED");
            }
        } catch (Exception failure) {
            output.put("status", "FAILED").put("failure", failure.getClass().getSimpleName());
            if (failure instanceof ProviderResponseValidationException invalid) {
                output.put("reason", invalid.getReason().name()).put("field", invalid.getField());
            }
        }
        JSON.writerWithDefaultPrettyPrinter().writeValue(target.toFile(), output);
        System.out.println(file + " " + output.path("status").asText());
    }

    /** 模拟一名已决定的用户。关联题面和实际可见选项，只提交被冻结意图唯一命中的真实选项或允许自填的原答。 */
    private static List<PlanAnswer> answerDecision(JsonNode sample, List<PlanQuestion> questions) {
        String expected = sample.path("match").asText();
        String answer = sample.path("answer").asText();
        if (questions.size() != 1 || expected.isBlank() || answer.isBlank()) return List.of();
        var question = questions.getFirst();
        StringJoiner visible = new StringJoiner("\n").add(question.question());
        question.options().forEach(option -> visible.add(option.label()).add(option.description()));
        if (!visible.toString().matches(expected)) return List.of();
        if (sample.has("optionMatch")) {
            String selector = sample.path("optionMatch").asText();
            var matches = question.options().stream().filter(option -> option.label().matches(selector)).toList();
            if (selector.isBlank() || matches.size() != 1) return List.of();
            answer = matches.getFirst().answer();
        } else if (!question.allowCustomAnswer()) {
            return List.of();
        }
        if (answer == null || answer.isBlank()) return List.of();
        return List.of(new PlanAnswer(question.id(), question.question(), answer.trim()));
    }

    /** 不调用模型，回放上一批 D03、DC 的真实题目及拒答反例。 */
    private static void replayAnswers(Path archive) throws Exception {
        var samples = JSON.readTree(archive.resolve("cases.json").toFile());
        int count = 0;
        for (JsonNode sample : samples) {
            String id = sample.path("id").asText();
            if (!List.of("D03", "DC").contains(id)) continue;
            for (String arm : List.of("baseline", "candidate")) {
                var record = JSON.readTree(archive.resolve("results/" + id + "_natural_normal-plan_" + arm + ".json").toFile());
                var question = JSON.treeToValue(record.path("questions").get(0), PlanQuestion.class);
                var answers = answerDecision(sample, List.of(question));
                // 冻结意图用于匹配选项，真实提交的文字来自选项的 answer，可能与冻结意图措辞不同。
                var recorded = record.path("submittedAnswers");
                if (recorded.size() != 1 || answers.size() != 1
                        || !JSON.valueToTree(answers).equals(recorded)) throw new AssertionError(id + " " + arm);
                var select = (ObjectNode) sample.deepCopy();
                select.put("optionMatch", java.util.regex.Pattern.quote(question.options().getLast().label()));
                if (!answerDecision(select, List.of(question)).getFirst().answer().equals(question.options().getLast().answer()))
                    throw new AssertionError("选项值未保留");
                select.put("optionMatch", ".*");
                if (!answerDecision(select, List.of(question)).isEmpty() || !answerDecision(sample, List.of(question, question)).isEmpty())
                    throw new AssertionError("歧义题答不应提交");
                count++;
            }
        }
        if (count != 4) throw new AssertionError("题目数量不符");
        System.out.println("四份历史题答及歧义反例回放通过。");
    }

    private static ContextSnapshot snapshot(String material) {
        return new ContextSnapshot(material, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), "fixture");
    }
}
