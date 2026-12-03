package com.agent.knowledge.tools;

import com.agent.knowledge.security.UserContext;
import com.agent.knowledge.security.UserContextHolder;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

/** 查年假工具——身份只从服务端上下文取，不给模型传 userId，从根上堵住越权 */
@Component
public class LeaveTool {

    private final LeaveRepository repo;

    public LeaveTool(LeaveRepository repo) {
        this.repo = repo;
    }

    @Tool(description = "查询当前登录员工本人的剩余年假天数。用户问'我还有几天年假'时使用。")
    public int queryMyLeaveBalance() {
        // 方法没有参数：schema 里没有 userId 字段，模型想传也传不了
        UserContext user = UserContextHolder.current();
        return repo.balanceOf(user.userId());
    }
}
