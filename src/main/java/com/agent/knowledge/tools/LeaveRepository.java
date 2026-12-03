package com.agent.knowledge.tools;

import org.springframework.stereotype.Repository;

import java.util.Map;

/**
 * 年假余额仓库
 */
@Repository
public class LeaveRepository {

    private final Map<String, Integer> balances = Map.of(
            "u001", 12,
            "u002", 5,
            "anonymous", 0
    );

    /** 取指定用户的剩余年假天数；未知用户返回 0 */
    public int balanceOf(String userId) {
        return balances.getOrDefault(userId, 0);
    }
}
