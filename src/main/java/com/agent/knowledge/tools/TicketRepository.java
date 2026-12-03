package com.agent.knowledge.tools;

import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;

/**
 * 工单仓库
 */
@Repository
public class TicketRepository {

    private final Map<String, Ticket> tickets = Map.of(
            "T123", new Ticket("T123", "处理中", "2026-12-05 18:00"),
            "T456", new Ticket("T456", "待受理", "2026-12-08 12:00"),
            "T789", new Ticket("T789", "已完成", "2026-11-30 15:00")
    );

    public Optional<Ticket> findById(String ticketId) {
        return Optional.ofNullable(tickets.get(ticketId));
    }
}
