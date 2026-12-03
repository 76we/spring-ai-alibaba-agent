package com.agent.knowledge.controller;

import com.alibaba.cloud.ai.graph.NodeOutput;
import com.alibaba.cloud.ai.graph.agent.ReactAgent;
import com.alibaba.cloud.ai.graph.streaming.StreamingOutput;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.Map;

/** Agent 流式接口——按节点分流，前端能看到"打字 → 正在查 → 打字" */
@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final ReactAgent agent;

    public AgentController(ReactAgent agent) {
        this.agent = agent;
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> stream(@RequestBody Map<String, String> req) {
        String question = req.get("question");
        if (question == null || question.isBlank()) {
            return Flux.just("问题不能为空");
        }

        Flux<NodeOutput> stream;
        try {
            stream = agent.stream(question);
        } catch (Exception e) {
            return Flux.just("Agent 暂时不可用，请稍后重试。");
        }
        return stream.map(AgentController::toFrame)
                .filter(s -> s != null && !s.isEmpty())
                // 流已开始后全局异常兜不住，这里返回友好文本而不是 500
                .onErrorResume(e -> Flux.just("Agent 暂时不可用，请稍后重试。"));
    }

    /**
     * 节点分流：_AGENT_MODEL_ 是模型逐字输出，_AGENT_TOOL_ 是工具执行。
     * 工具内部信息（参数、状态码）不推给前端，只提示"正在调用工具"。
     */
    @SuppressWarnings("unchecked")
    private static String toFrame(NodeOutput output) {
        if (!(output instanceof StreamingOutput<?> so)) {
            return "";
        }
        String node = output.node();
        if (node != null && node.contains("TOOL")) {
            return "\n[正在调用工具…]\n";
        }
        // 模型节点输出增量文本；chunk() 是逐字片段
        String chunk = so.chunk();
        return chunk == null ? "" : chunk;
    }
}
