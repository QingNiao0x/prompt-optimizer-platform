package com.promptoptimizer.provider.infrastructure.openai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.promptoptimizer.context.service.DocumentSummaryModel;
import com.promptoptimizer.provider.service.PlatformModelCatalog;
import com.promptoptimizer.provider.infrastructure.concurrency.ModelConcurrencyConfiguration;
import com.promptoptimizer.provider.infrastructure.concurrency.ModelConcurrencyHttpInterceptor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.time.Duration;
import java.util.Set;

/**
 * OpenAI 兼容 Provider 的 Spring 装配配置。
 *
 * @author QingNiao
 * @since 0.1.0
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "app.provider", name = "mode", havingValue = "openai-compatible")
@EnableConfigurationProperties(OpenAiCompatibleProperties.class)
@Import(ModelConcurrencyConfiguration.class)
public class OpenAiCompatibleProviderConfiguration {

    private static final Set<String> SUPPORTED_SCHEMES = Set.of("http", "https");

    /**
     * 创建带连接和读取超时的 RestClient。
     */
    @Bean
    RestClient openAiCompatibleRestClient(
            RestClient.Builder builder,
            OpenAiCompatibleProperties properties,
            ModelConcurrencyHttpInterceptor concurrencyInterceptor
    ) {
        validateRoutes(properties);
        validateTimeout("connect-timeout", properties.getConnectTimeout());
        validateTimeout("read-timeout", properties.getReadTimeout());

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.getConnectTimeout());
        requestFactory.setReadTimeout(properties.getReadTimeout());
        return builder.clone().requestFactory(requestFactory)
                .requestInterceptor(concurrencyInterceptor).build();
    }

    /**
     * 自然增强推理候选复用原客户端的拦截器，只放宽自身读取时间。
     * 思考输出计入同一次调用，较长等待不增加重试；其他功能仍使用原客户端与超时。
     */
    @Bean
    NaturalReasoningTransport naturalReasoningTransport(
            @Qualifier("openAiCompatibleRestClient") RestClient shared,
            OpenAiCompatibleProperties properties
    ) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getConnectTimeout());
        factory.setReadTimeout(properties.getReadTimeout().compareTo(Duration.ofSeconds(180)) > 0
                ? properties.getReadTimeout() : Duration.ofSeconds(180));
        return new NaturalReasoningTransport(shared.mutate().requestFactory(factory).build());
    }

    /** 包装专用传输，避免新增通用 RestClient 候选改变其他功能的注入选择。 */
    public record NaturalReasoningTransport(RestClient client) { }

    /**
     * 注册 OpenAI 兼容 Provider 实现。
     */
    @Bean
    OpenAiCompatiblePromptEnhancementProvider openAiCompatiblePromptEnhancementProvider(
            RestClient openAiCompatibleRestClient,
            ObjectMapper objectMapper,
            OpenAiCompatibleProperties properties,
            ObjectProvider<PlatformModelCatalog> modelCatalog,
            @Value("${app.enhancement.structured.organization-candidate:false}") boolean organizationCandidate,
            @Value("${app.enhancement.structured.decision-scope-candidate:false}") boolean decisionScopeCandidate
    ) {
        var profile = decisionScopeCandidate
                ? com.promptoptimizer.provider.domain.PromptContentOrganization.Profile.DECISION_SCOPE
                : organizationCandidate ? com.promptoptimizer.provider.domain.PromptContentOrganization.Profile.ORGANIZATION
                : com.promptoptimizer.provider.domain.PromptContentOrganization.Profile.BASELINE;
        return new OpenAiCompatiblePromptEnhancementProvider(
                openAiCompatibleRestClient,
                objectMapper,
                properties,
                modelCatalog.getIfAvailable(),
                profile
        );
    }

    /**
     * 复用当前聊天模型、端点和运行环境密钥，为大型文档提供 Map-Reduce 摘要能力。
     */
    @Bean
    DocumentSummaryModel openAiCompatibleDocumentSummaryModel(
            RestClient openAiCompatibleRestClient,
            ObjectMapper objectMapper,
            OpenAiCompatibleProperties properties
    ) {
        return new OpenAiCompatibleDocumentSummaryModel(
                openAiCompatibleRestClient,
                objectMapper,
                properties
        );
    }

    /**
     * 校验模型端点协议。
     */
    private void validateEndpoint(URI endpoint) {
        if (endpoint == null) {
            throw new IllegalStateException("模型端点不能为空");
        }
        if (endpoint.getScheme() == null || !SUPPORTED_SCHEMES.contains(endpoint.getScheme().toLowerCase())) {
            throw new IllegalStateException("模型端点仅支持 http 或 https 协议");
        }
    }

    /**
     * 在创建 HTTP 客户端前校验所有已启用路由，避免请求运行到一半才发现密钥或 endpoint 缺失。
     */
    private void validateRoutes(OpenAiCompatibleProperties properties) {
        var routes = properties.getConfiguredRoutes();
        if (routes.isEmpty()) {
            throw new IllegalStateException("至少需要配置一条可用的模型供应商路由");
        }
        routes.forEach(route -> {
            validateEndpoint(route.endpoint());
            if (route.apiKey() == null || route.apiKey().isBlank()) {
                throw new IllegalStateException("模型供应商 API Key 未配置：" + route.providerName());
            }
            if (route.model() == null || route.model().isBlank()) {
                throw new IllegalStateException("模型默认名称未配置：" + route.providerName());
            }
        });
        // 触发 default-provider 的存在性校验，同时保持错误在启动阶段暴露。
        properties.getDefaultRoute();
    }

    /**
     * 校验超时配置必须大于 0。
     */
    private void validateTimeout(String propertyName, Duration timeout) {
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalStateException(propertyName + " 必须大于 0");
        }
    }
}
