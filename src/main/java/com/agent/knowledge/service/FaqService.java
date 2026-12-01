package com.agent.knowledge.service;

import com.agent.knowledge.domain.Answer;
import com.agent.knowledge.security.UserContext;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class FaqService {

    private static final String SYSTEM = """
            你是企业制度问答助手。只能依据【知识库内容】回答，
            禁止使用你自己的常识补充。
            如果【知识库内容】不足以回答，必须只回复：
            抱歉，知识库中没有相关规定，建议咨询 HR。
            回答不超过 200 字，末尾用"来源：文件名 / 章节"标注依据。
            不要编造条款编号、天数、金额。
            """;

    /** 空召回时的固定兜底话术，和 SYSTEM 里的口径保持一致 */
    private static final String NO_ANSWER = "抱歉，知识库中没有相关规定，建议咨询 HR。";

    private static final int TOP_K = 10;
    private static final int CONTEXT_TOP_K = 5;
    private static final double SIMILARITY_THRESHOLD = 0.65;

    private final VectorStore vectorStore;
    private final ChatClient chatClient;

    public FaqService(VectorStore vectorStore, ChatClient chatClient) {
        this.vectorStore = vectorStore;
        this.chatClient = chatClient;
    }

    // ===================== 5.3 检索前的库内权限过滤 =====================

    /**
     * 按角色生成 pgvector 的 filterExpression。
     * 返回 null 表示不加过滤（ADMIN 可见全部）。
     * visibility 取值只有四种：ALL / HR / FINANCE / HR,FINANCE（逗号多值），
     * 与 DocumentIngestService.visibilityOf 写入时的口径必须一致。
     * 注意：Spring AI 的 filter 语法用双等号 ==，单等号 = 会解析失败。
     */
    private String filterFor(String role) {
        if (role == null) {
            return "visibility == 'ALL'";
        }
        return switch (role) {
            case "HR" -> "visibility == 'ALL' || visibility == 'HR' || visibility == 'HR,FINANCE'";
            case "FINANCE" -> "visibility == 'ALL' || visibility == 'FINANCE' || visibility == 'HR,FINANCE'";
            case "ADMIN" -> null; // admin 不过滤
            default -> "visibility == 'ALL'";
        };
    }

    /**
     * 向量召回：库内 filter 预过滤（5.3）+ Java 层二次复核（5.4）两层一起用。
     */
    public List<Document> retrieve(String question, UserContext user) {
        SearchRequest.Builder b = SearchRequest.builder()
                .query(question)
                .topK(TOP_K)
                .similarityThreshold(SIMILARITY_THRESHOLD);
        String f = filterFor(user.role());
        if (f != null) {
            b.filterExpression(f);
        }
        List<Document> docs = vectorStore.similaritySearch(b.build());

        // 5.4 兜底：万一向量层过滤漏了、配置写错，这里再拦一遍
        return docs.stream()
                .filter(d -> isAllowed(d, user))
                .toList();
    }

    // ===================== 5.4 召回后的二次权限校验 =====================

    /**
     * 单条文档的权限复核。visibility 缺失一律拒绝（fail-close，不能默认公开）。
     * visibility 支持 "HR" 单值和 "HR,FINANCE" 逗号多值两种写法。
     */
    private boolean isAllowed(Document doc, UserContext user) {
        Object v = doc.getMetadata().get("visibility");
        if (v == null) {
            return false; // 无标记，不许看
        }
        String s = v.toString().trim();
        if (s.isEmpty()) {
            return false;
        }
        if ("ALL".equals(s)) {
            return true;
        }
        String role = user == null ? null : user.role();
        if (role == null) {
            return false;
        }
        if ("ADMIN".equals(role)) {
            return true; // 管理员全放行，与 filterFor 里 ADMIN 不过滤保持一致
        }
        for (String r : s.split(",")) {
            if (r.trim().equals(role)) {
                return true;
            }
        }
        return false;
    }

    // ===================== 5.5 搜不到就拒答 + 组装 Answer =====================

    /**
     * 完整问答链路：检索 -> 二次校验 -> 空召回拒答 -> 拼 context -> 调模型 -> 统计耗时。
     */
    public Answer ask(String question, UserContext user) {
        long t0 = System.currentTimeMillis();

        List<Document> docs = retrieve(question, user);

        // 5.5 空召回直接返回，不给大模型编造的机会，也省一次调用
        if (docs.isEmpty()) {
            return new Answer(NO_ANSWER, List.of(), false, System.currentTimeMillis() - t0);
        }

        String context = buildContext(docs);
        String text = generate(question, context);

        return new Answer(text, sourcesOf(docs), false, System.currentTimeMillis() - t0);
    }

    /**
     * 外部已经自己准备好 context 时，直接生成回答。
     */
    public String ask(String question, String context) {
        return generate(question, context);
    }

    private String generate(String question, String context) {
        return chatClient.prompt()
                .system(SYSTEM)
                .user("【知识库内容】\n" + context + "\n\n【问题】\n" + question)
                .call()
                .content();
    }

    /**
     * 只做 RAG 召回，不做权限过滤的调试用方法（topK=5，阈值 0.65）。
     */
    public List<Document> retrieveContext(String question) {
        SearchRequest searchRequest = SearchRequest.builder()
                .query(question)
                .topK(CONTEXT_TOP_K)
                .similarityThreshold(SIMILARITY_THRESHOLD)
                .build();
        return vectorStore.similaritySearch(searchRequest);
    }

    private String buildContext(List<Document> docs) {
        StringBuilder sb = new StringBuilder();
        for (Document d : docs) {
            sb.append("[来源：").append(d.getMetadata().get("source"))
                    .append("/").append(d.getMetadata().get("section"))
                    .append("/").append(d.getMetadata().get("version"))
                    .append("]\n").append(d.getText()).append("\n\n");
        }
        return sb.toString();
    }

    /** 前端展示用的引用来源，去重后返回 "文件名 / 章节" */
    private List<String> sourcesOf(List<Document> docs) {
        List<String> out = new ArrayList<>();
        for (Document d : docs) {
            Object src = d.getMetadata().get("source");
            Object sec = d.getMetadata().get("section");
            String s = (src == null ? "未知文件" : src.toString())
                    + " / " + (sec == null ? "未知章节" : sec.toString());
            if (!out.contains(s)) {
                out.add(s);
            }
        }
        return out;
    }
}
