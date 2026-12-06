package com.agent.knowledge.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 守住权限链路的入口：过滤器必须被 Spring 注册，且必须把 header 读进上下文。
 *
 * 这是纯单测（不启 Spring、不连 Docker），跑得快且稳定。
 * 最关键的是 registeredAsSpringBean()：之前 AuthFilter 忘了加 @Component，
 * 42 条 RAG 评估全绿也没发现——因为评估直接 new UserContext 绕过了过滤器。
 *
 * 注意：过滤器在 finally 里 clear() 上下文，所以断言必须在 chain 内部
 * （请求处理期间、上下文仍存活时）捕获，doFilter 返回后只能读到默认值。
 */
class AuthFilterTest {

    @AfterEach
    void clear() {
        UserContextHolder.clear();
    }

    /** 反射断言 @Component 存在：防止有人改代码时把注册注解删掉而测试仍通过 */
    @Test
    void registeredAsSpringBean() {
        assertNotNull(AnnotationUtils.findAnnotation(AuthFilter.class, Component.class),
                "AuthFilter 必须标 @Component，否则 Servlet 容器不加载它，X-Role 头永远读不到");
    }

    @Test
    void readsRoleAndUserFromHeader() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Role", "HR");
        request.addHeader("X-User-Id", "u-42");

        AtomicReference<UserContext> seen = new AtomicReference<>();
        FilterChain chain = (ServletRequest req, ServletResponse resp) -> seen.set(UserContextHolder.current());

        new AuthFilter().doFilter(request, new MockHttpServletResponse(), chain);

        // 在 chain 内捕获：此刻过滤器刚 set 完上下文，还没到 finally 清理
        UserContext ctx = seen.get();
        assertNotNull(ctx);
        assertEquals("HR", ctx.role());
        assertEquals("u-42", ctx.userId());
        assertEquals("acme", ctx.tenantId());
    }

    @Test
    void defaultsToAnonymousAllWhenHeaderMissing() throws ServletException, IOException {
        AtomicReference<UserContext> seen = new AtomicReference<>();
        FilterChain chain = (ServletRequest req, ServletResponse resp) -> seen.set(UserContextHolder.current());

        new AuthFilter().doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        UserContext ctx = seen.get();
        assertNotNull(ctx);
        assertEquals("anonymous", ctx.userId());
        assertEquals("ALL", ctx.role());
    }

    @Test
    void clearsContextAfterRequest() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Role", "HR");
        FilterChain chain = (ServletRequest req, ServletResponse resp) ->
                assertEquals("HR", UserContextHolder.current().role());

        new AuthFilter().doFilter(request, new MockHttpServletResponse(), chain);

        // current() 在无上下文时返回默认值 anonymous/ALL，而不是残留的 HR
        assertEquals("anonymous", UserContextHolder.current().userId());
    }
}
