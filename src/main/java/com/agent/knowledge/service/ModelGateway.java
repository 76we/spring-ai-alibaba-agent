package com.agent.knowledge.service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * M8.2 模型调用的降级边界。
 *
 * 为什么单独拆一个 bean：@Retry/@CircuitBreaker 靠 AOP 生效，如果直接标在
 * FaqService.ask() 上，重试会把缓存读写一起重做、熔断打开时连缓存命中的请求
 * 也会被降级。拆开后只保护"真正调模型"这一段，缓存命中不受影响。
 */
@Service
public class ModelGateway {

    private static final Logger log = LoggerFactory.getLogger(ModelGateway.class);

    /** 降级固定话术，FaqService 据此决定是否展示来源 */
    public static final String FALLBACK_TEXT = "系统繁忙，请稍后重试。";

    private final ChatClient chatClient;

    public ModelGateway(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /**
     * 重试 1 次 + 熔断，异常时走 fallback。
     * fallback 签名 = 原方法参数 + 末尾 Throwable，参数类型必须完全一致，
     * 否则启动时报 "no fallback method found"。
     */
    @Retry(name = "modelCall", fallbackMethod = "fallback")
    @CircuitBreaker(name = "modelCall", fallbackMethod = "fallback")
    public String generate(String system, String userPrompt) {
        return chatClient.prompt()
                .system(system)
                .user(userPrompt)
                .call()
                .content();
    }

    public String fallback(String system, String userPrompt, Throwable t) {
        log.warn("模型调用失败，走降级: {}", t.toString());
        return FALLBACK_TEXT;
    }
}
