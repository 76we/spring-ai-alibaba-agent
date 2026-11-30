package com.agent.knowledge.service;

import jakarta.annotation.Resource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class FaqService {
    @Resource
    private VectorStore vectorStore;
    @Autowired
    private ChatClient chatClient;
    private static final String SYSTEM = """
    你是企业制度问答助手。只能依据【知识库内容】回答，
    禁止使用你自己的常识补充。
    如果【知识库内容】不足以回答，必须只回复：
    抱歉，知识库中没有相关规定，建议咨询 HR。
    回答不超过 200 字，末尾用"来源：文件名 / 章节"标注依据。
    不要编造条款编号、天数、金额。
    """;


    public FaqService(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    /**
     * RAG召回，topK=5,相似度阈值0.65
     * @param question 用户问题
     * @return 符合条件的文档片段
     * */
    public List<Document> retrieveContext(String question){
        SearchRequest searchRequest = SearchRequest.builder()
                .query(question)
                .topK(5)
                .similarityThreshold(0.65)
                .build();
        return vectorStore.similaritySearch(searchRequest);
    }

    private String buildContext(List<Document> docs){
        StringBuilder sb = new StringBuilder();
        for (Document d:docs){
            sb.append("[来源：").append(d.getMetadata().get("source"))
                    .append("/").append(d.getMetadata().get("section"))
                    .append("/").append(d.getMetadata().get("version"))
                    .append("]\n").append(d.getText()).append("\n\n");
        }
        return sb.toString();
    }
    public String ask(String question, String context) {
        String text = chatClient.prompt()
                .system(SYSTEM)
                .user("【知识库内容】\n" + context + "\n\n【问题】\n" + question)
                .call()
                .content();
        return text;
    }
}

