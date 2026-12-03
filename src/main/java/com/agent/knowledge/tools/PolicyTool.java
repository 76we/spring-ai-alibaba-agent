package com.agent.knowledge.tools;

import com.agent.knowledge.domain.Answer;
import com.agent.knowledge.security.UserContextHolder;
import com.agent.knowledge.service.FaqService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** 把 RAG 包装成工具，让 Agent 自己决定查制度还是查业务 */
@Component
public class PolicyTool {

    private final FaqService faqService;

    public PolicyTool(FaqService faqService) {
        this.faqService = faqService;
    }

    @Tool(description = "查询公司规章制度，例如年假、报销、考勤、薪酬、采购、IT 设备。"
            + "涉及'公司规定/制度/流程'时使用。")
    public String searchPolicy(
            @ToolParam(description = "用户关于制度的问题原文，不要改写") String question) {
        Answer a = faqService.ask(question, UserContextHolder.current());
        return a.text() + "\n来源：" + String.join("；", a.source());
    }
}
