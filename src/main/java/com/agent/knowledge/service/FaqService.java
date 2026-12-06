package com.agent.knowledge.service;

import com.agent.knowledge.domain.Answer;
import com.agent.knowledge.monitor.Metrics;
import com.agent.knowledge.security.UserContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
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

    /** M8.1 缓存：制度问答变化慢，10 分钟足够，改制度后能较快生效 */
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);
    private static final String CACHE_PREFIX = "faq:";

    private final VectorStore vectorStore;
    private final HybridRetriever hybridRetriever;
    private final RerankService rerankService;
    private final ModelGateway modelGateway;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final Metrics metrics;

    public FaqService(VectorStore vectorStore, HybridRetriever hybridRetriever,
                      RerankService rerankService, ModelGateway modelGateway,
                      StringRedisTemplate redis, ObjectMapper objectMapper, Metrics metrics) {
        this.vectorStore = vectorStore;
        this.hybridRetriever = hybridRetriever;
        this.rerankService = rerankService;
        this.modelGateway = modelGateway;
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    /**
     * M8.1 缓存 key：租户 + 角色 + 问题摘要，三段缺一不可。
     * key 少了 role，HR 的答案会被普通员工从缓存里直接读到——缓存绕过了检索层，
     * 是最容易漏的越权通道。摘要用 MD5（hashCode 只有 32 位，碰撞即串答案）。
     */
    static String cacheKey(String question, UserContext user) {
        String digest = DigestUtils.md5DigestAsHex(question.getBytes(StandardCharsets.UTF_8));
        String tenant = user == null || user.tenantId() == null ? "" : user.tenantId();
        String role = user == null || user.role() == null ? "" : user.role();
        return CACHE_PREFIX + tenant + ":" + role + ":" + digest;
    }

    /**
     * 完整问答链路：缓存 → 检索 → 二次校验 → 空召回拒答 → 拼 context → 调模型 → 统计耗时。
     */
    public Answer ask(String question, UserContext user) {
        // 每个问题记一次，含缓存命中的请求，用于算缓存命中率 = cache.hits / questions
        metrics.onQuestion();
        String key = cacheKey(question, user);

        // 缓存命中：重建 Answer，formCache=true、elapsedMs=0，前端显示"秒回"
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                try {
                    Answer a = objectMapper.readValue(cached, Answer.class);
                    // 只有真正反序列化成功的命中才算 hit，坏数据不算
                    metrics.onCacheHit();
                    return new Answer(a.text(), a.source(), true, 0);
                } catch (JsonProcessingException ignored) {
                    // 缓存里是旧格式/坏数据，当未命中，不要让它影响本次请求
                }
            }
        } catch (RuntimeException ignored) {
            // Redis 挂了不能让问答跟着挂，直接走下面的实时查询
        }

        Answer fresh = doAsk(question, user);

        // 降级答案不写缓存：模型只是暂时挂了，下次请求应该重新尝试，
        // 否则 10 分钟内所有请求都被钉死在"系统繁忙"上。
        if (ModelGateway.FALLBACK_TEXT.equals(fresh.text())) {
            return fresh;
        }

        // 写缓存失败不能影响已经算好的答案
        try {
            redis.opsForValue().set(key, objectMapper.writeValueAsString(fresh), CACHE_TTL);
        } catch (JsonProcessingException | RuntimeException ignored) {
            // 同上：缓存是加速手段，不是主链路
        }
        return fresh;
    }

    /** 真正的检索 + 生成逻辑，与缓存解耦 */
    private Answer doAsk(String question, UserContext user) {
        long t0 = System.currentTimeMillis();

        List<Document> docs = retrieve(question, user);

        // 5.5 空召回直接返回，不给大模型编造的机会，也省一次调用
        if (docs.isEmpty()) {
            return new Answer(NO_ANSWER, List.of(), false, System.currentTimeMillis() - t0);
        }

        String context = buildContext(docs);
        String text = generate(question, context);

        // 降级话术不能挂来源，否则会出现"系统繁忙"却列一堆引用的荒诞结果；
        // 降级答案也不该写进缓存，下次请求应重新尝试模型。
        if (ModelGateway.FALLBACK_TEXT.equals(text)) {
            return new Answer(text, List.of(), false, 0);
        }

        return new Answer(text, sourcesOf(docs), false, System.currentTimeMillis() - t0);
    }

    /**
     * 外部已经自己准备好 context 时，直接生成回答。
     */
    public String ask(String question, String context) {
        return generate(question, context);
    }

    private String generate(String question, String context) {
        return modelGateway.generate(SYSTEM,
                "【知识库内容】\n" + context + "\n\n【问题】\n" + question);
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
     * 主干检索（M6）：向量召回 + 关键词召回 → RRF 融合 → 字符二元组重排。
     *
     * 权限是三层：hybrid() 内两路各自做库内 filter + 召回复核；
     * 这里在重排后再兜一次 isAllowed()，保证任何一环配置失效都不会泄露敏感文档。
     */
    public List<Document> retrieve(String question, UserContext user) {
        // RRF 融合两路召回，取 TOP_K 条候选
        List<Document> fused = hybridRetriever.hybrid(question, user, TOP_K);
        // 轻量重排后仍取 TOP_K 条进入上下文
        List<Document> reranked = rerankService.rerank(question, fused, TOP_K);
        // 最后一层权限兜底（fail-close）
        return reranked.stream().filter(d -> isAllowed(d, user)).toList();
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
