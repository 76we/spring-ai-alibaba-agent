package com.agent.knowledge.monitor;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * M8.3 业务埋点：提问数、缓存命中、模型延迟、Token 消耗。
 *
 * 指标名用点号分隔，Micrometer 在 Prometheus 里自动换成下划线：
 * faq.questions -> faq_questions_total，faq.model.latency -> faq_model_latency_seconds。
 * Timer 带直方图桶（publishPercentileHistogram），可以用 histogram_quantile 算 P95/P99，
 * 简历上写 P95 比只写平均值专业。
 */
@Component
public class Metrics {

    private final Counter questions;
    private final Counter cacheHits;
    private final Timer modelLatency;
    /** Token 统计按来源打 tag：exact = 模型返回 usage；estimated = 按字数粗估 */
    private final Counter exactTokens;
    private final Counter estimatedTokens;

    public Metrics(MeterRegistry registry) {
        this.questions = Counter.builder("faq.questions")
                .description("Total FAQ questions").register(registry);
        this.cacheHits = Counter.builder("faq.cache.hits")
                .description("Total FAQ cache hits").register(registry);
        this.modelLatency = Timer.builder("faq.model.latency")
                .description("Model call latency")
                .publishPercentileHistogram()
                .register(registry);
        this.exactTokens = Counter.builder("faq.tokens")
                .tag("source", "exact")
                .description("Tokens reported by model usage").register(registry);
        this.estimatedTokens = Counter.builder("faq.tokens")
                .tag("source", "estimated")
                .description("Tokens estimated by character count").register(registry);
    }

    public void onQuestion() {
        questions.increment();
    }

    public void onCacheHit() {
        cacheHits.increment();
    }

    public void onLatency(long ms) {
        modelLatency.record(Duration.ofMillis(ms));
    }

    public void recordTokens(long count, boolean estimated) {
        if (estimated) {
            estimatedTokens.increment(count);
        } else {
            exactTokens.increment(count);
        }
    }

    /**
     * Token 粗估口径（供模型不返回 usage 时使用，需在项目文档中标注）：
     * 中日韩字符按 1 字符 ≈ 1 token，其余字符按 4 字符 ≈ 1 token，向上取整。
     * 这是量级估算，不是精确计量；能拿到 usage 时永远优先用真实值。
     */
    public static long estimateTokens(String... texts) {
        int chars = 0;
        if (texts == null) {
            return 0;
        }
        for (String text : texts) {
            if (text == null) {
                continue;
            }
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                boolean cjk = c >= '\u4e00' && c <= '\u9fff'
                        || c >= '\u3040' && c <= '\u30ff'
                        || c >= '\uac00' && c <= '\ud7af';
                chars += cjk ? 4 : 1;
            }
        }
        return (chars + 3) / 4;
    }
}
