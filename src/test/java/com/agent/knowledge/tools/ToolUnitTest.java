package com.agent.knowledge.tools;

import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;

import static org.junit.jupiter.api.Assertions.*;

/** M7 工具层纯单元测试：不依赖 Spring 上下文、不需要数据库 */
class ToolUnitTest {

    @Test
    void ticketToolValidAndInvalid() {
        TicketTool tool = new TicketTool(new TicketRepository());
        assertTrue(tool.queryTicket("T123").contains("处理中"));
        assertTrue(tool.queryTicket("T999").contains("未找到"));
        assertTrue(tool.queryTicket("abc").contains("格式错误"));
    }

    @Test
    void leaveRepositoryReturnsBalance() {
        LeaveRepository repo = new LeaveRepository();
        assertEquals(12, repo.balanceOf("u001"));
        assertEquals(0, repo.balanceOf("unknown"));
    }

    @Test
    void guardedToolCallbackLimitsCalls() {
        TicketTool tool = new TicketTool(new TicketRepository());
        ToolCallback[] raw = MethodToolCallbackProvider.builder()
                .toolObjects(tool).build().getToolCallbacks();
        GuardedToolCallback guarded = new GuardedToolCallback(raw[0]);
        for (int i = 0; i < 5; i++) {
            assertFalse(guarded.call("T123").contains("上限"));
        }
        assertTrue(guarded.call("T123").contains("上限"));
    }
}
