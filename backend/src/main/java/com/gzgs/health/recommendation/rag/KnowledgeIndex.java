package com.gzgs.health.recommendation.rag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 应用内构建的检索索引：对切分后的知识块做词项向量化（TF-IDF 权重、L2 归一化），
 * 检索时按余弦相似度返回最相关的知识块。索引常驻内存，不依赖外部向量数据库。
 */
public class KnowledgeIndex {
    private final List<KnowledgeChunk> chunks;
    private final Map<String, Double> idf;
    private final List<Map<String, Double>> vectors;

    public KnowledgeIndex(List<KnowledgeChunk> chunks) {
        this.chunks = new ArrayList<KnowledgeChunk>(chunks);
        Map<String, Integer> documentFrequency = new HashMap<String, Integer>();
        List<List<String>> tokenized = new ArrayList<List<String>>();
        for (KnowledgeChunk chunk : this.chunks) {
            List<String> tokens = tokenize(chunk.retrievalText());
            tokenized.add(tokens);
            for (String token : new HashSet<String>(tokens)) {
                Integer count = documentFrequency.get(token);
                documentFrequency.put(token, count == null ? 1 : count + 1);
            }
        }
        this.idf = new HashMap<String, Double>();
        for (Map.Entry<String, Integer> entry : documentFrequency.entrySet()) {
            this.idf.put(entry.getKey(), Math.log((this.chunks.size() + 1.0) / (entry.getValue() + 1.0)) + 1.0);
        }
        this.vectors = new ArrayList<Map<String, Double>>();
        for (List<String> tokens : tokenized) {
            this.vectors.add(normalize(weight(tokens)));
        }
    }

    public int size() {
        return chunks.size();
    }

    public List<Hit> search(String query, int topK) {
        List<Hit> hits = new ArrayList<Hit>();
        if (query == null || query.trim().isEmpty()) {
            return hits;
        }
        Map<String, Double> queryVector = normalize(weight(tokenize(query)));
        for (int index = 0; index < chunks.size(); index++) {
            double score = cosine(queryVector, vectors.get(index));
            if (score > 0) {
                hits.add(new Hit(chunks.get(index), score));
            }
        }
        Collections.sort(hits, (left, right) -> Double.compare(right.getScore(), left.getScore()));
        int limit = Math.max(1, Math.min(topK, hits.size()));
        return hits.isEmpty() ? hits : new ArrayList<Hit>(hits.subList(0, limit));
    }

    private Map<String, Double> weight(List<String> tokens) {
        Map<String, Double> counts = new LinkedHashMap<String, Double>();
        for (String token : tokens) {
            Double count = counts.get(token);
            counts.put(token, count == null ? 1.0 : count + 1.0);
        }
        Map<String, Double> weights = new HashMap<String, Double>();
        for (Map.Entry<String, Double> entry : counts.entrySet()) {
            Double inverse = idf.get(entry.getKey());
            double factor = inverse == null ? Math.log(chunks.size() + 1.0) + 1.0 : inverse.doubleValue();
            weights.put(entry.getKey(), entry.getValue() * factor);
        }
        return weights;
    }

    private static Map<String, Double> normalize(Map<String, Double> vector) {
        double norm = 0;
        for (Double value : vector.values()) {
            norm += value * value;
        }
        if (norm == 0) {
            return vector;
        }
        norm = Math.sqrt(norm);
        Map<String, Double> normalized = new HashMap<String, Double>();
        for (Map.Entry<String, Double> entry : vector.entrySet()) {
            normalized.put(entry.getKey(), entry.getValue() / norm);
        }
        return normalized;
    }

    private static double cosine(Map<String, Double> left, Map<String, Double> right) {
        if (left.isEmpty() || right.isEmpty()) {
            return 0;
        }
        Map<String, Double> small = left.size() <= right.size() ? left : right;
        Map<String, Double> large = small == left ? right : left;
        double dot = 0;
        for (Map.Entry<String, Double> entry : small.entrySet()) {
            Double other = large.get(entry.getKey());
            if (other != null) {
                dot += entry.getValue() * other.doubleValue();
            }
        }
        return dot;
    }

    /** 分词：拉丁字母与数字按连续片段整体成词，中文按二元切分（单字片段保留单字）。 */
    public static List<String> tokenize(String text) {
        List<String> tokens = new ArrayList<String>();
        if (text == null) {
            return tokens;
        }
        StringBuilder latin = new StringBuilder();
        StringBuilder cjk = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (isLatin(character)) {
                flushCjk(cjk, tokens);
                latin.append(Character.toLowerCase(character));
            } else if (isCjk(character)) {
                flushLatin(latin, tokens);
                cjk.append(character);
            } else {
                flushLatin(latin, tokens);
                flushCjk(cjk, tokens);
            }
        }
        flushLatin(latin, tokens);
        flushCjk(cjk, tokens);
        return tokens;
    }

    private static void flushLatin(StringBuilder buffer, List<String> tokens) {
        if (buffer.length() > 0) {
            tokens.add(buffer.toString());
            buffer.setLength(0);
        }
    }

    private static void flushCjk(StringBuilder buffer, List<String> tokens) {
        if (buffer.length() == 1) {
            tokens.add(buffer.toString());
        } else if (buffer.length() > 1) {
            for (int index = 0; index + 1 < buffer.length(); index++) {
                tokens.add(buffer.substring(index, index + 2));
            }
        }
        buffer.setLength(0);
    }

    private static boolean isLatin(char character) {
        return (character >= 'a' && character <= 'z') || (character >= 'A' && character <= 'Z')
                || (character >= '0' && character <= '9') || character == '%' || character == '.';
    }

    private static boolean isCjk(char character) {
        return character >= '\u4e00' && character <= '\u9fff';
    }

    public static class Hit {
        private final KnowledgeChunk chunk;
        private final double score;

        Hit(KnowledgeChunk chunk, double score) {
            this.chunk = chunk;
            this.score = score;
        }

        public KnowledgeChunk getChunk() {
            return chunk;
        }

        public double getScore() {
            return score;
        }
    }
}
