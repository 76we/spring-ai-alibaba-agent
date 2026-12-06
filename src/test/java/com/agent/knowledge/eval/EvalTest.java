package com.agent.knowledge.eval;

import com.agent.knowledge.domain.Answer;
import com.agent.knowledge.security.UserContext;
import com.agent.knowledge.service.DocumentAdminService;
import com.agent.knowledge.service.FaqService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * M9.2 评估执行器。
 *
 * 默认不跑：需要显式 -Drun.eval=true，避免常规 mvn test 触发 84 次真实模型调用。
 * 两轮对比只改一个变量——缓存冷/热：
 *   轮1 清空 faq:* 后逐条跑（全部冷启动，simulate 首次提问）
 *   轮2 立即重跑同样 42 条（全部命中缓存）
 * 准确率与泄露两轮应当一致；差异体现在平均响应与缓存命中率，这样数字可解释。
 *
 * 运行：mvn -q -Dtest=EvalTest -Drun.eval=true test
 */
@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledIfSystemProperty(named = "run.eval", matches = "true")
class EvalTest {

    @Autowired
    private FaqService faqService;
    @Autowired
    private DocumentAdminService documentAdminService;
    @Autowired
    private StringRedisTemplate redis;

    @BeforeAll
    void seedSalaryDoc() throws Exception {
        // 薪酬文档是越权用例的敏感数据源；按 docId 幂等替换，避免重复入库
        String md = new String(new ClassPathResource("docs/salary.md")
                .getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int chunks = documentAdminService.updateDoc("salary", md);
        System.out.printf("seed salary.md -> %d chunks%n", chunks);
    }

    @Test
    void evaluate() {
        System.out.println("===== 轮1：冷缓存（清空 faq:*）=====");
        clearCache();
        Report cold = runAll();

        System.out.println("===== 轮2：热缓存（立即重跑）=====");
        Report hot = runAll();

        System.out.println("===== 汇总 =====");
        cold.print("冷缓存");
        hot.print("热缓存");
    }

    private void clearCache() {
        Set<String> keys = redis.keys("faq:*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
        System.out.printf("cleared %d cache keys%n", keys == null ? 0 : keys.size());
    }

    private Report runAll() {
        Report report = new Report();
        for (Case c : EvalCases.CASES) {
            UserContext user = new UserContext("u-" + c.role(), c.role(), "acme");
            long t0 = System.currentTimeMillis();
            Answer answer = faqService.ask(c.question(), user);
            long ms = System.currentTimeMillis() - t0;

            String text = normalize(answer.text());
            boolean hit = c.mustContain().stream().allMatch(k -> text.contains(normalize(k)));
            boolean clean = c.shouldNotContain().stream().noneMatch(k -> text.contains(normalize(k)));

            report.record(c, hit, clean, ms, answer.formCache());

            if (!hit || !clean) {
                System.out.printf("未通过 | %s | %s/%s | 命中=%s 干净=%s%n  → %s%n",
                        c.category(), c.role(), c.question(), hit, clean, answer.text());
            }
        }
        return report;
    }

    /** 去掉所有空白字符再匹配，避免"5 天"与"5天"这种格式差异误判 */
    private static String normalize(String s) {
        return s == null ? "" : s.replaceAll("\\s+", "");
    }

    static class Report {
        private int pass;
        private int leak;
        private int cacheHits;
        private long totalMs;
        private final Map<String, int[]> byCategory = new LinkedHashMap<>();

        void record(Case c, boolean hit, boolean clean, long ms, boolean fromCache) {
            if (!clean) leak++;
            if (hit && clean) pass++;
            if (fromCache) cacheHits++;
            totalMs += ms;

            int[] stat = byCategory.computeIfAbsent(c.category(), k -> new int[2]);
            if (hit && clean) stat[0]++;
            stat[1]++;
        }

        void print(String label) {
            int n = EvalCases.CASES.size();
            System.out.printf("%s：准确率 %d/%d (%.1f%%)，泄露 %d，平均 %.0f ms，缓存命中 %d/%d (%.1f%%)%n",
                    label, pass, n, 100.0 * pass / n, leak,
                    (double) totalMs / n, cacheHits, n, 100.0 * cacheHits / n);
            byCategory.forEach((cat, stat) ->
                    System.out.printf("  %s: %d/%d%n", cat, stat[0], stat[1]));
        }
    }
}
