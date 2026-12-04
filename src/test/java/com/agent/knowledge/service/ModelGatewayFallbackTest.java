package com.agent.knowledge.service;

import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M8.2 降级纯单元测试——不依赖 Spring AOP/真实模型。
 * 验证 fallback 签名与返回话术；注解是否生效由完整 Spring 上下文加载测试覆盖
 * （若 fallback 签名不匹配，上下文启动就会失败）。
 */
class ModelGatewayFallbackTest {

    @Test
    void fallbackReturnsFriendlyText() {
        ModelGateway gateway = new ModelGateway(null);
        String result = gateway.fallback("sys", "user", new TimeoutException("timeout"));
        assertEquals(ModelGateway.FALLBACK_TEXT, result);
        assertTrue(result.contains("稍后重试"));
    }

    @Test
    void fallbackAcceptsAnyThrowable() {
        ModelGateway gateway = new ModelGateway(null);
        // fallback 末位参数是 Throwable，必须能接住任意异常类型
        String result = gateway.fallback("sys", "user", new RuntimeException("boom"));
        assertEquals(ModelGateway.FALLBACK_TEXT, result);
    }
}
