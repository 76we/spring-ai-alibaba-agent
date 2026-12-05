package com.agent.knowledge.service;

import com.agent.knowledge.monitor.Metrics;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;

/**
 * M8.2 模型调用的降级边界。
 *
 * 为什么单独拆一个 bean：@Retry/@CircuitBreaker 靠 AOP 生效，如果直接标在
 * FaqService.ask() 上，重试会把缓存读写一起重做、熔断打开时连缓存命中的请求
 * 也会被降级。拆开后只保护"真正调模型"这一段，缓存命中不受影响。
 *
 * M8.3 在这段里埋模型延迟和 Token：两者都只跟随真实模型调用，
 * 缓存命中时不会记延迟、不会记 Token——这正是"缓存降低 Token"可被量化的前提。
 */
@Service
public class ModelGateway {

    private static final Logger log = LoggerFactory.getLogger(ModelGateway.class);

    /** 降级固定话术，FaqService 据此决定是否展示来源 */
    public static final String FALLBACK_TEXT = "系统繁忙，请稍后重试。";

    private final ChatClient chatClient;
    private final Metrics metrics;

    public ModelGateway(ChatClient chatClient, Metrics metrics) {
        this.chatClient = chatClient;
        this.metrics = metrics;
    }

    /**
     * 重试 1 次 + 熔断，异常时走 fallback。
     * fallback 签名 = 原方法参数 + 末尾 Throwable，参数类型必须完全一致，
     * 否则启动时报 "no fallback method found"。
     */
    @Retry(name = "modelCall", fallbackMethod = "fallback")
    @CircuitBreaker(name = "modelCall", fallbackMethod = "fallback")
    public String generate(String system, String userPrompt) {
        long start = System.nanoTime();
        try {
            ChatResponse response = chatClient.prompt()
                    .system(system)
                    .user(userPrompt)
                    .call()
                    .chatResponse();

            String text = response.getResult().getOutput().getText();

            // Token：优先用模型返回的 usage；拿不到再按字数粗估，并打 tag 区分口径
            Usage usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
            Integer total = usage == null ? null : usage.getTotalTokens();
            if (total != null && total > 0) {
                metrics.recordTokens(total, false);
            } else {
                metrics.recordTokens(Metrics.estimateTokens(system, userPrompt), true);
            }
            return text;
        } finally {
            // 延迟记为真实调用耗时；失败的那次也记，便于观察"慢且失败"的尾部
            metrics.onLatency((System.nanoTime() - start) / 1_000_000);
        }
    }

    public String fallback(String system, String userPrompt, Throwable t) {
        log.warn("模型调用失败，走降级: {}", t.toString());
        return FALLBACK_TEXT;
    }
}
