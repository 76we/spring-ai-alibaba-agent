package com.agent.knowledge.service;

import com.agent.knowledge.security.UserContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * M8.1 缓存 key 纯单元测试——不依赖 Spring/Redis。
 * 核心是守住红线：key 必须同时带角色和租户，否则就是越权通道。
 */
class FaqCacheKeyTest {

    @Test
    void keyContainsRoleAndTenant() {
        String q = "年假多少天";
        String hr = FaqService.cacheKey(q, new UserContext("u1", "HR", "t1"));
        String emp = FaqService.cacheKey(q, new UserContext("u1", "EMP", "t1"));

        // 同问题、同租户，角色不同 -> key 必须不同，否则 HR 答案会串给普通员工
        assertNotEquals(hr, emp, "缓存 key 缺 role 会导致跨角色越权");
        assertTrue(hr.contains(":HR:"), "key 应包含角色段");
        assertTrue(emp.contains(":EMP:"), "key 应包含角色段");
    }

    @Test
    void keyIsolatedByTenant() {
        String q = "报销标准";
        String t1 = FaqService.cacheKey(q, new UserContext("u1", "HR", "t1"));
        String t2 = FaqService.cacheKey(q, new UserContext("u2", "HR", "t2"));

        // 同问题、同角色，租户不同 -> key 必须不同
        assertNotEquals(t1, t2, "缓存 key 缺 tenantId 会导致跨租户数据泄露");
        assertTrue(t1.startsWith("faq:t1:HR:"));
        assertTrue(t2.startsWith("faq:t2:HR:"));
    }

    @Test
    void sameQuestionSameIdentitySameKey() {
        String q = "考勤规则";
        UserContext u = new UserContext("u1", "HR", "t1");
        assertEquals(FaqService.cacheKey(q, u), FaqService.cacheKey(q, u),
                "相同问题与身份必须命中同一个 key");
    }

    @Test
    void differentQuestionDifferentKey() {
        UserContext u = new UserContext("u1", "HR", "t1");
        assertNotEquals(FaqService.cacheKey("年假", u), FaqService.cacheKey("报销", u));
    }
}
