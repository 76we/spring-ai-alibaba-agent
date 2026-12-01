package com.agent.knowledge.service;

import java.util.*;
import java.util.stream.Collectors;

public class RerankService {

    // 生成二元组bigram
    private Set<String> bigrams(String s) {
        String n = s.replaceAll("\\s+", "").toLowerCase();
        Set<String> out = new HashSet<>();
        for (int i = 0; i + 1 < n.length(); i++) {
            out.add(n.substring(i, i + 2));
        }
        return out;
    }

    // 二元组Jaccard打分
    public double score(String q, String text) {
        Set<String> a = bigrams(q);
        Set<String> b = bigrams(text);
        if (a.isEmpty()) return 0;
        long hit = b.stream().filter(a::contains).count();
        return (double) hit / a.size();
    }

    // 重排入口
    public List<Document> rerank(String question, List<Document> docs, int topK) {
        return docs.stream()
                .sorted(Comparator.comparingDouble((Document d) -> score(question, d.getText())).reversed())
                .limit(topK)
                .toList();
    }

    // 复用之前的Document
    public static class Document {
        private String text;
        private Map<String, Object> metadata = new HashMap<>();

        private Document(Builder builder) {
            this.text = builder.text;
            this.metadata = builder.metadata;
        }

        public static Builder builder() {
            return new Builder();
        }

        public String getText() {
            return text;
        }

        public Map<String, Object> getMetadata() {
            return metadata;
        }

        public static class Builder {
            private String text;
            private Map<String, Object> metadata = new HashMap<>();

            public Builder text(String text) {
                this.text = text;
                return this;
            }
            public Builder metadata(String k, Object v) {
                this.metadata.put(k, v);
                return this;
            }
            public Document build() {
                return new Document(this);
            }
        }
    }
}
