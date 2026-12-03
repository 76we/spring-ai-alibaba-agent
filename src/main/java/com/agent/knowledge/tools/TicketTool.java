package com.agent.knowledge.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**查工单工具 */
@Component
public class TicketTool {

    private final TicketRepository repo;

    public TicketTool(TicketRepository repo) {
        this.repo = repo;
    }

    @Tool(description = "根据工单号查询工单状态和预计完成时间。用户询问工单进度时使用。")
    public String queryTicket(
            @ToolParam(description = "工单号，格式为大写 T 加数字，例如 T123") String ticketId) {

        if (ticketId == null || !ticketId.matches("T\\d+")) {
            return "工单号格式错误，应为 T 加数字，例如 T123";
        }
        Optional<Ticket> found = repo.findById(ticketId);
        return found.map(t -> "工单 " + t.ticketId() + " 状态：" + t.status()
                        + "，预计完成：" + t.eta())
                .orElseGet(() -> "未找到工单 " + ticketId);
    }
}
