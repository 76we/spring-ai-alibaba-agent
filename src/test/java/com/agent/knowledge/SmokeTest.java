package com.agent.knowledge;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 冒烟测试：验证「ChatClient -> 通义千问」最简调用链可用。
 * 前置：已配置 AI_DASH_SCOPE_API_KEY（chat 与 embedding 共用），且模型服务可访问。
 */
@SpringBootTest
class SmokeTest {

    @Autowired
    ChatClient chatClient;

    @Test
    void sayHello() {
        String text = chatClient.prompt()
                .user("用一句话介绍你自己")
                .call()
                .content();
        Assertions.assertNotNull(text);
        System.out.println(text);
    }
}
