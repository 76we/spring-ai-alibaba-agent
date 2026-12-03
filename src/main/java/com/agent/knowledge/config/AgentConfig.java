package com.agent.knowledge.config;

import com.agent.knowledge.tools.GuardedToolCallback;
import com.agent.knowledge.tools.LeaveTool;
import com.agent.knowledge.tools.PolicyTool;
import com.agent.knowledge.tools.TicketTool;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;

/**把三个工具注册给 ReactAgent，用 instruction 写路由规则 */
@Configuration
public class AgentConfig {

    @Bean
    public ReactAgent faqAgent(ChatModel chatModel,
                               TicketTool ticketTool,
                               LeaveTool leaveTool,
                               PolicyTool policyTool) {

        // 扫描 @Tool 方法生成 JSON Schema，模型看到的是 schema 而不是 Java 方法
        ToolCallback[] raw = MethodToolCallbackProvider.builder()
                .toolObjects(ticketTool, leaveTool, policyTool)
                .build()
                .getToolCallbacks();

        // 每个工具包一层护栏——限次 + 异常降级，工具本身不用改
        ToolCallback[] guarded = Arrays.stream(raw)
                .map(GuardedToolCallback::new)
                .toArray(ToolCallback[]::new);

        return ReactAgent.builder()
                .name("faq_agent")
                .model(chatModel)
                .instruction("""
                        你是企业服务助手，按需选择工具：
                        - 问制度/规定/流程 → searchPolicy
                        - 问工单进度（T 开头编号）→ queryTicket
                        - 问自己年假余额 → queryMyLeaveBalance
                        工具返回信息不足时，直接说明，不要编造。
                        """)
                .tools(guarded)
                .build();
    }
}
