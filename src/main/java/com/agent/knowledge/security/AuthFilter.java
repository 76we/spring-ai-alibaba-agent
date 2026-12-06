package com.agent.knowledge.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** 必须注册为 Spring Bean，否则 Servlet 容器不会加载它，X-Role 头永远读不到。 */
@Component
public class AuthFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        String userId = request.getHeader("X-User-Id");
        String role = request.getHeader("X-Role");

        UserContextHolder.set(new UserContext(
                userId==null?"anonymous":userId,
                role==null?"ALL":role,
                "acme"
        ));
        try {
            filterChain.doFilter(request,response);
        }finally {
            UserContextHolder.clear();
        }
    }
}
