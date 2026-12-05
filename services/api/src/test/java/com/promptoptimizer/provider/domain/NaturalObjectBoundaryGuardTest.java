package com.promptoptimizer.provider.domain;

import com.promptoptimizer.context.domain.ContextSnapshot;
import com.promptoptimizer.context.domain.FileSnippet;
import com.promptoptimizer.enhancement.dto.PlanAnswer;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/** 只拒绝明确数量冲突，跨场景保留名称、真并列、内部动作和真实确认。 */
class NaturalObjectBoundaryGuardTest {
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "完善名为「登录与注册」的一个页面。|完善「登录」与「注册」两个页面。",
            "修订题为《数据备份及恢复办法》的一份制度。|修订「数据备份」及「恢复办法」两份制度。",
            "整理名为「结果和讨论」的一章正文。|分别整理「结果」和「讨论」两章正文。",
            "核对题为「通知、送达」的一条条款。|核对「通知」和「送达」两条条款。",
            "完善名为「报告与导出」的一个页签，不要拆成两个页签。|完善「报告」与「导出」两个页签。",
            "分别完善「报告」和「导出」两个独立页签。|完善「报告与导出」一个页签。",
            "完善名为登录与注册的一个页面。|分别修改登录页和注册页。",
            "完善名为「登录与注册」的一个页面。|分别完善登录和注册两个页面。",
            "分别修改登录页和注册页。|完善「登录与注册」一个页面。",
            "完善名为「报告与导出」的一个页签。另请拆分培训材料。|完善「报告」与「导出」两个页签。",
            "完善名为「报告与导出」的一个页签。请拆分报告与导出培训材料。|完善「报告」与「导出」两个页签。",
            "完善名为「报告与导出」的一个页签。|导出格式待确认，完善「报告」与「导出」两个页签。",
            "完善名为「报告与导出」的一个页签。|完善「报告」与「导出」两个页签，不要改配色。",
            "完善名为「报告与导出」的一个页签。|如果培训材料需要拆分，完善「报告」与「导出」两个页签。"
    })
    void rejectsAnExplicitChangeInObjectCount(String raw, String candidate) {
        assertThatExceptionOfType(ProviderResponseValidationException.class)
                .isThrownBy(() -> NaturalObjectBoundaryGuard.validate(input(raw, List.of()), candidate, "optimizedPrompt"))
                .satisfies(failure -> org.assertj.core.api.Assertions.assertThat(failure.getReason())
                        .isEqualTo(ProviderResponseValidationException.Reason.OBJECT_BOUNDARY_CONFLICT));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "完善名为「登录与注册」的一个页面。|在「登录与注册」页面分别完善「登录」与「注册」两个功能。",
            "分别完善「报告」和「导出」两个独立页签。|分别完善「报告」与「导出」两个页签。",
            "分别修改登录页和注册页。|分别完善登录页和注册页，统一错误提示。",
            "完善名为「报告与导出」的一个页签。把这个页签拆成两个。|分别完善报告页和导出页。",
            "整理报告与导出的相关内容。|整理报告与导出，先定位它们在原型里的归属。",
            "修订题为「通知、送达」的一条条款。|不要分别修订「通知」与「送达」两条条款。",
            "完善名为「登录与注册」的一个页面。|如果后续明确要求拆分，再分别检查「登录」与「注册」两个页面。"
    })
    void leavesValidScopesAndConditionalDescriptionsIntact(String raw, String candidate) {
        assertThatCode(() -> NaturalObjectBoundaryGuard.validate(input(raw, List.of()), candidate, "optimizedPrompt"))
                .doesNotThrowAnyException();
    }

    @Test
    void confirmedStructuralChangeCanUpdateThePreviousScope() {
        String raw = "完善名为「报告与导出」的一个页签。";
        String candidate = "完善「报告」与「导出」两个页签。";
        String question = "是否需要拆分？";
        var retained = input(raw, List.of(new PlanAnswer("scope", question, "导出用 Excel")));
        var changed = input(raw, List.of(new PlanAnswer("scope", question, "确认拆成两个独立页签")));
        assertThatExceptionOfType(ProviderResponseValidationException.class)
                .isThrownBy(() -> NaturalObjectBoundaryGuard.validate(retained, candidate, "optimizedPrompt"));
        assertThatCode(() -> NaturalObjectBoundaryGuard.validate(changed, candidate, "optimizedPrompt")).doesNotThrowAnyException();
    }

    @Test
    void aPlanDecisionResolvesOnlyItsReferencedScope() {
        String raw = "完善名为「报告与导出」的一个页签。";
        String wrong = "分别完善报告页和导出页。";
        String namedQuestion = "是否把「报告与导出」页签拆成两个独立页签？";
        for (var unrelated : List.of(
                new PlanAnswer("training", "培训材料如何处理？", "确认拆分培训材料"),
                new PlanAnswer("report", namedQuestion, "确认拆分培训材料"),
                new PlanAnswer("report", namedQuestion, "先评估报告与导出页签是否需要拆分"),
                new PlanAnswer("report", namedQuestion, "导出格式待确认"))) {
            assertThatExceptionOfType(ProviderResponseValidationException.class)
                    .isThrownBy(() -> NaturalObjectBoundaryGuard.validate(input(raw, List.of(unrelated)), wrong, "optimizedPrompt"));
        }
        var confirmed = new PlanAnswer("report", namedQuestion, "把这个页签拆成两个");
        assertThatCode(() -> NaturalObjectBoundaryGuard.validate(input(raw, List.of(confirmed)), wrong, "optimizedPrompt"))
                .doesNotThrowAnyException();
    }

    @Test
    void anExplicitPathUsesTheMatchingPrototypeWhenTwoFilesShareAName() {
        var current = new FileSnippet("current/Overview Draft.html", "html",
                "<button role=\"tab\">报告与导出</button>", "", false);
        var legacy = new FileSnippet("legacy/Overview Draft.html", "html",
                "<button role=\"tab\">报告</button><button role=\"tab\">导出</button>", "", false);
        String candidate = "分别完善报告页和导出页。";
        for (String path : List.of("E:\\mock\\legacy\\Overview Draft.html", "Overview Draft.html")) {
            var source = prototypeRequest(path, List.of(current, legacy));
            assertThatCode(() -> NaturalObjectBoundaryGuard.validate(source, candidate, "optimizedPrompt"))
                    .doesNotThrowAnyException();
        }
        var atRoot = new FileSnippet("Overview Draft.html", "html", current.content(), "", false);
        assertThatCode(() -> NaturalObjectBoundaryGuard.validate(
                prototypeRequest("Overview Draft.html", List.of(atRoot, legacy)), candidate, "optimizedPrompt"))
                .doesNotThrowAnyException();
        var exact = prototypeRequest("E:\\mock\\current\\Overview Draft.html", List.of(current, legacy));
        assertThatExceptionOfType(ProviderResponseValidationException.class)
                .isThrownBy(() -> NaturalObjectBoundaryGuard.validate(exact, candidate, "optimizedPrompt"));
        assertThatCode(() -> NaturalObjectBoundaryGuard.validate(exact,
                "在报告与导出页签内，将所选报表分别导出到不同工作表。", "optimizedPrompt")).doesNotThrowAnyException();
    }

    /** 仅使用示例 HTML 片段，模拟用户按路径指定需要参考的材料。 */
    private NaturalPromptInput prototypeRequest(String path, List<FileSnippet> snippets) {
        var context = new ContextSnapshot("", List.of(), List.of(), List.of(), snippets, List.of(), List.of(), "fixture");
        String raw = "按 \"" + path + "\" 完善报告与导出Tab页中的导出操作。";
        return new NaturalPromptInput(raw, context, List.of(), List.of(), List.of(), null)
                .withStrategyVersion(NaturalPromptExecutionDetailsInstructions.OBJECT_BOUNDARY_VERSION);
    }

    private NaturalPromptInput input(String raw, List<PlanAnswer> answers) {
        return new NaturalPromptInput(raw, null, answers, List.of(), List.of(), null)
                .withStrategyVersion(NaturalPromptExecutionDetailsInstructions.OBJECT_BOUNDARY_VERSION);
    }
}
