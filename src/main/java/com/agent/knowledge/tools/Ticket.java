package com.agent.knowledge.tools;

/** 工单信息：编号、状态、预计完成时间 */
public record Ticket(String ticketId, String status, String eta) {
}
