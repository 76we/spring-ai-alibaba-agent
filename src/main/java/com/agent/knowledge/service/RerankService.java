package com.agent.knowledge.service;

import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 轻量重排：字符二元组 Jaccard 相似度。
 *
 * 用的是 Spring AI 的 Document（与 HybridRetriever / FaqService 同一类型），
 * 这样重排结果能直接回流主干，不用再做类型转换。
 */
@Component
public class RerankService {

    /** 生成字符二元组 */
    private Set<String> bigrams(String s) {
        String n = s.replaceAll("\\s+", "").toLowerCase();
        Set<String> out = new HashSet<>();
        for (int i = 0; i + 1 < n.length(); i++) {
            out.add(n.substring(i, i + 2));
        }
        return out;
    }

    /** 二元组 Jaccard 打分 */
    public double score(String q, String text) {
        Set<String> a = bigrams(q);
        Set<String> b = bigrams(text);
        if (a.isEmpty()) return 0;
        long hit = b.stream().filter(a::contains).count();
        return (double) hit / a.size();
    }

    /** 重排入口：按与问题的相似度降序，取前 topK 条 */
    public List<Document> rerank(String question, List<Document> docs, int topK) {
        if (docs == null || docs.isEmpty()) return List.of();
        return docs.stream()
                .sorted(Comparator.comparingDouble((Document d) -> score(question, d.getText())).reversed())
                .limit(topK)
                .toList();
    }
}
