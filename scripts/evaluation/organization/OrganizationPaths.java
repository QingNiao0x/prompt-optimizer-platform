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

    private OrganizationPaths(Path account, int port) throws Exception {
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
        var paths = new OrganizationPaths(Path.of(args[0]), Integer.parseInt(args[1]));
        var samples = JSON.readTree(Path.of(args[2]).toFile());
        Path root = Path.of(args[3]);
        for (JsonNode sample : samples) {
            String id = sample.path("id").asText();
            var forms = sample.path("structured").asBoolean() ? List.of("natural", "structured") : List.of("natural");
            for (String form : forms) {
                for (boolean candidate : List.of(false, true)) paths.run(sample, id, form, "direct", candidate, root);
            }
            if (!sample.path("planType").asText().isBlank()) {
                for (boolean candidate : List.of(false, true)) {
                    paths.run(sample, id, "natural", "normal-plan", candidate, root);
                    if (sample.has("answer")) paths.run(sample, id, "natural", "equal-plan", candidate, root);
                }
            }
        }
    }

    /** 空问题和正常提问均走真实 Plan 登记，等信息臂登记同题同答。 */
    private void run(JsonNode sample, String id, String form, String path, boolean candidate, Path root) throws Exception {
        String raw = sample.path("raw").asText(), material = sample.path("material").asText();
        String version = candidate ? NaturalPromptExecutionDetailsInstructions.ORGANIZATION_VERSION
                : NaturalPromptExecutionDetailsInstructions.DELIVERY_BOUNDARY_VERSION;
        ObjectNode output = JSON.createObjectNode().put("id", id).put("form", form).put("workflow", path)
                .put("arm", candidate ? "candidate" : "baseline");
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
                if (matching.size() == 1 && plan.questions().size() == 1 && matching.getFirst().allowCustomAnswer()) {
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
            if (!output.has("status")) {
                if (form.equals("natural")) {
                    var request = new OptimizationRequest(raw, new ContextAnalysisRequest(material, List.of()),
                            new EnhancementOptions(TemplateCode.AUTO, false, true, PromptFormat.COMPACT),
                            List.of(), PermissionPolicyInput.empty(), confirmation, MODEL);
                    var result = natural.optimize(request, version);
                    output.put("body", result.optimizedPrompt()).set("actualAnswers", JSON.valueToTree(result.confirmedPlanAnswers()));
                } else {
                    var context = snapshot(material);
                    var template = new PromptTemplate(TemplateCode.GENERAL, "按原定任务交付。", "保留事实。");
                    var request = new EnhancementProviderRequest(raw, context, template, List.of(), List.of(), List.of(),
                            new EnhancementOptions(TemplateCode.AUTO, false, true, PromptFormat.STRUCTURED), MODEL);
                    var adapter = new OpenAiCompatiblePromptEnhancementProvider(RestClient.create(), JSON, properties, null, candidate);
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

    private static ContextSnapshot snapshot(String material) {
        return new ContextSnapshot(material, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), "fixture");
    }
}
