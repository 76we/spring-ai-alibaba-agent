package com.agent.knowledge.controller;

import com.agent.knowledge.security.UserContextHolder;
import com.agent.knowledge.service.FaqService;
import org.springframework.ai.document.Document;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 检索调试接口。
 *
 * 注意：必须走 FaqService.retrieve() 而不是裸调 vectorStore.similaritySearch()，
 * 否则任何角色都能从调试口查到 salary.md 这类敏感文档——这是一个真实的越权出口。
 */
@RestController
@RequestMapping("/api/debug")
public class DebugController {

    private final FaqService faqService;

    public DebugController(FaqService faqService) {
        this.faqService = faqService;
    }

    @GetMapping("/retrive")
    public List<Document> retrieve(@RequestParam String question) {
        // FaqService.retrieve 自带库内 filterExpression + Java 层 isAllowed 两层权限过滤
        return faqService.retrieve(question, UserContextHolder.current());
    }
}
