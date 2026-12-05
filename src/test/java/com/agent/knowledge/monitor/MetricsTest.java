package com.agent.knowledge.monitor;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M8.3 埋点纯单元测试——用 SimpleMeterRegistry，不依赖 Spring/Prometheus。
 */
class MetricsTest {

    @Test
    void countersAndTimerRecorded() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        Metrics metrics = new Metrics(registry);

        metrics.onQuestion();
        metrics.onQuestion();
        metrics.onCacheHit();
        metrics.onLatency(120);

        assertEquals(2, registry.get("faq.questions").counter().count());
        assertEquals(1, registry.get("faq.cache.hits").counter().count());
        assertEquals(120, registry.get("faq.model.latency").timer().totalTime(TimeUnit.MILLISECONDS), 0.1);
    }

    @Test
    void tokensTrackExactAndEstimatedSeparately() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        Metrics metrics = new Metrics(registry);

        metrics.recordTokens(100, false);
        metrics.recordTokens(50, true);

        assertEquals(100, registry.get("faq.tokens").tag("source", "exact").counter().count());
        assertEquals(50, registry.get("faq.tokens").tag("source", "estimated").counter().count());
    }

    @Test
    void estimateTokensUsesRoughCharacterRule() {
        // 中文按 1 字 ≈ 1 token：5 个汉字 ≈ 5
        assertEquals(5, Metrics.estimateTokens("年假多少天"));
        // 英文按 4 字符 ≈ 1 token："abcd" = 1
        assertEquals(1, Metrics.estimateTokens("abcd"));
        assertEquals(0, Metrics.estimateTokens((String[]) null));
    }
}
