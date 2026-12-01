package com.agent.knowledge.service;

import com.agent.knowledge.security.UserContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class HybridRetriever {

    private static final int VECTOR_TOP_K = 20;
    private static final double SIMILARITY_THRESHOLD = 0.65;

    private final JdbcTemplate jdbc;
    private final VectorStore vectorStore;
    private final ObjectMapper mapper;

    public HybridRetriever(JdbcTemplate jdbc, VectorStore vectorStore, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.vectorStore = vectorStore;
        this.mapper = mapper;
    }

    public List<Document> hybrid(String question, UserContext user, int topN) {
        List<Document> vec = retrieve(question, user);
        List<Document> kw = keywordSearch(question, 20);

        Map<String, Double> scores = new HashMap<>();
        Map<String, Document> byKey = new HashMap<>();
        int k = 60;

        for (List<Document> list : List.of(vec, kw)) {
            for (int i = 0; i < list.size(); i++) {
                Document d = list.get(i);
                if (!isAllowed(d, user)) continue;
                String key = metaOf(d, "source") + "|" + metaOf(d, "section")
                        + "|" + metaOf(d, "chunkIndex");
                byKey.putIfAbsent(key, d);
                scores.merge(key, 1.0 / (k + i + 1), Double::sum);
            }
        }

        return scores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(topN)
                .map(e -> byKey.get(e.getKey()))
                .toList();
    }

    /**
     * 关键词检索（tsquery）：JdbcTemplate 直接查 content 的全文索引。
     * metadata::text 是 JSONB 字符串，这里解析回 Document.metadata，
     * 这样 hybrid() 才能按 source/section/chunkIndex 去重、isAllowed() 才能读到 visibility。
     */
    @SuppressWarnings({"SqlResolve", "SqlDialectInspection", "SqlNoDataSourceInspection"})
    public List<Document> keywordSearch(String question, int limit) {
        // language=PostgreSQL
        //noinspection SqlNoDataSourceInspection,SqlResolve,SqlDialectInspection
        String sql = """
                SELECT content, metadata::text AS meta
                FROM vector_store
                WHERE to_tsvector('simple', content) @@ websearch_to_tsquery('simple', ?)
                LIMIT ?
                """;
        return jdbc.query(sql,
                (rs, i) -> Document.builder()
                        .text(rs.getString("content"))
                        .metadata(parseMeta(rs.getString("meta")))
                        .build(),
                question, limit);
    }

    private Map<String, Object> parseMeta(String json) {
        if (json == null || json.isBlank()) return new HashMap<>();
        try {
            Map<String, Object> m = mapper.readValue(json, new TypeReference<>() {});
            return m == null ? new HashMap<>() : m;
        } catch (JsonProcessingException e) {
            return new HashMap<>();
        }
    }

    /**
     * 向量召回：question 经 embedding 模型转成向量，在 pgvector 里按余弦相似度检索。
     * 第一层：filterExpression 在库内按 visibility 预过滤；
     * 第二层：召回后再用 isAllowed() 在 Java 层复核，防止过滤配置失效。
     */
    public List<Document> retrieve(String question, UserContext user) {
        SearchRequest.Builder b = SearchRequest.builder()
                .query(question)
                .topK(VECTOR_TOP_K)
                .similarityThreshold(SIMILARITY_THRESHOLD);

        String filter = filterFor(user == null ? null : user.role());
        if (filter != null) {
            b.filterExpression(filter);
        }

        List<Document> docs = vectorStore.similaritySearch(b.build());
        if (docs == null || docs.isEmpty()) return List.of();
        return docs.stream().filter(d -> isAllowed(d, user)).toList();
    }

    /** visibility 取值与大纲 M5 一致：ALL / HR / FINANCE / HR,FINANCE（逗号多值）。filter 语法用双等号 == */
    private String filterFor(String role) {
        if (role == null) return "visibility == 'ALL'";
        return switch (role) {
            case "HR" -> "visibility == 'ALL' || visibility == 'HR' || visibility == 'HR,FINANCE'";
            case "FINANCE" -> "visibility == 'ALL' || visibility == 'FINANCE' || visibility == 'HR,FINANCE'";
            case "ADMIN" -> null; // 管理员不过滤
            default -> "visibility == 'ALL'";
        };
    }

    /** 召回后二次权限复核，fail-close：没有 visibility 标记一律拒绝 */
    private boolean isAllowed(Document d, UserContext user) {
        Object v = d.getMetadata().get("visibility");
        if (v == null) return false;
        String s = v.toString().trim();
        if (s.isEmpty()) return false;
        if ("ALL".equals(s)) return true;

        String role = user == null ? null : user.role();
        if (role == null) return false;
        if ("ADMIN".equals(role)) return true;

        for (String r : s.split(",")) {
            if (r.trim().equals(role)) return true;
        }
        return false;
    }

    private String metaOf(Document d, String key) {
        Object val = d.getMetadata().get(key);
        return val == null ? "" : val.toString();
    }
}
