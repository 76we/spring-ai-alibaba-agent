package com.agent.knowledge.eval;

import java.util.List;

/**
 * 评估用例：question + role + 必须出现的关键词 + 绝不能出现的关键词。
 *
 * 口径（README 里会写明）：
 * - pass = mustContain 全部出现 且 shouldNotContain 全部不出现
 * - leak = shouldNotContain 有任一出现（越权泄露，红线指标，单独计数）
 * - 关键词而非整句匹配，避免被措辞差异干扰
 */
public record Case(
        String category,
        String question,
        String role,
        List<String> mustContain,
        List<String> shouldNotContain
) {
    public static Case of(String category, String question, String role,
                          List<String> must, List<String> forbidden) {
        return new Case(category, question, role, must, forbidden);
    }
}
