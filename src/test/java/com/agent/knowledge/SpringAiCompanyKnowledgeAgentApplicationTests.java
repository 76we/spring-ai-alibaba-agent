package com.agent.knowledge;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Spring Boot 上下文加载测试：验证所有 Bean 能被正确装配。
 * 前置：PostgreSQL / Redis 已启动，且已配置 AI_DASH_SCOPE_API_KEY；
 *       否则容器初始化阶段会失败。纯逻辑验证请跑各 *Test 单元测试。
 */
@SpringBootTest
class SpringAiCompanyKnowledgeAgentApplicationTests {

    @Test
    void contextLoads() {
        // 走到这里且不抛异常，说明 Spring 上下文加载成功
    }
}
