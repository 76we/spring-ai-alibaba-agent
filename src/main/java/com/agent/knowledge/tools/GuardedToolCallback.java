package com.agent.knowledge.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 工具护栏——装饰器模式，给每个工具加调用次数上限和异常降级。
 * 工具本身不用改任何代码。返回文字优于抛异常：抛异常整个请求就死了，
 * 返回文字模型能改口说"工具暂时不可用"。
 */
public class GuardedToolCallback implements ToolCallback {

    private static final Logger log = LoggerFactory.getLogger(GuardedToolCallback.class);
    private static final int MAX_CALLS = 5;

    private final ToolCallback delegate;
    private final AtomicInteger counter = new AtomicInteger();

    public GuardedToolCallback(ToolCallback delegate) {
        this.delegate = delegate;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public String call(String toolInput) {
        if (counter.incrementAndGet() > MAX_CALLS) {
            return "该工具本轮调用次数已达上限，请基于现有信息回答，或告知用户稍后再试。";
        }
        try {
            return delegate.call(toolInput);
        } catch (Exception e) {
            log.warn("工具执行失败: {}", getToolDefinition().name(), e);
            return "工具暂时不可用（" + e.getClass().getSimpleName()
                    + "），请用其他方式回答或说明无法查询。";
        }
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        if (counter.incrementAndGet() > MAX_CALLS) {
            return "该工具本轮调用次数已达上限，请基于现有信息回答，或告知用户稍后再试。";
        }
        try {
            return delegate.call(toolInput, toolContext);
        } catch (Exception e) {
            log.warn("工具执行失败: {}", getToolDefinition().name(), e);
            return "工具暂时不可用（" + e.getClass().getSimpleName()
                    + "），请用其他方式回答或说明无法查询。";
        }
    }
}
