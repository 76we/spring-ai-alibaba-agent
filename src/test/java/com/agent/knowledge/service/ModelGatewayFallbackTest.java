package com.agent.knowledge.service;

import com.agent.knowledge.monitor.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M8.2 降级纯单元测试——不依赖 Spring AOP/真实模型。
 * 验证 fallback 签名与返回话术；注解是否生效由完整 Spring 上下文加载测试覆盖
 * （若 fallback 签名不匹配，上下文启动就会失败）。
 */
class ModelGatewayFallbackTest {

    private final ModelGateway gateway = new ModelGateway(null, new Metrics(new SimpleMeterRegistry()));

    @Test
    void fallbackReturnsFriendlyText() {
        String result = gateway.fallback("sys", "user", new TimeoutException("timeout"));
        assertEquals(ModelGateway.FALLBACK_TEXT, result);
        assertTrue(result.contains("稍后重试"));
    }

    @Test
    void fallbackAcceptsAnyThrowable() {
        // fallback 末位参数是 Throwable，必须能接住任意异常类型
        String result = gateway.fallback("sys", "user", new RuntimeException("boom"));
        assertEquals(ModelGateway.FALLBACK_TEXT, result);
    }
}
