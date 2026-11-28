package com.agent.knowledge.service;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DocumentAdminService {
    private final JdbcTemplate jdbcTemplate;
    private final VectorStore vectorStore;
    private final DocumentIngestService ingestService;


    public DocumentAdminService(JdbcTemplate jdbcTemplate, VectorStore vectorStore, DocumentIngestService ingestService) {
        this.jdbcTemplate = jdbcTemplate;
        this.vectorStore = vectorStore;
        this.ingestService = ingestService;
    }

    /**
     * 按 docId 整篇替换：先删旧 chunk，再灌新 chunk，返回本次写入的分块数。
     **/
    public int updateDoc(String docId, String markdown) {
        int deleted = deleteByDocId(docId);//删除旧模块
        List<Document> docs = ingestService.chunkAndTag(docId, markdown);//切分新模块
        if (!docs.isEmpty()) {
            vectorStore.add(docs);//写入新模块
        }
        return docs.size();
    }

    private int deleteByDocId(String docId) {
        return jdbcTemplate.update("DELETE FROM vector_store WHERE metadata->>'docId' = ?", docId);
    }
}
