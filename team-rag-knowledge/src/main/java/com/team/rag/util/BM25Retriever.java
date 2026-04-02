package com.team.rag.util;

import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.pinecone.PineconeEmbeddingStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * BM25 关键词检索工具：基于词频的精确检索，弥补向量检索专业术语、代码命令检索的不足
 * 与向量检索结合实现混合检索，提升团队知识库检索准确性
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BM25Retriever {

    private final PineconeEmbeddingStore pineconeEmbeddingStore;

    // BM25 返回前 K 条
    @Value("${rag.hybrid-retrieval.bm25-top-k}")
    private Integer bm25TopK;

    // BM25 参数
    private static final double K1 = 1.5;  // 词频饱和度参数
    private static final double B = 0.75;  // 文档长度归一化参数

    // 存储所有文本片段（用于 BM25 检索）
    private final List<TextSegment> allSegments = Collections.synchronizedList(new ArrayList<>());

    /**
     * 添加文本片段到索引
     * @param segments 文本片段列表
     */
    public void addSegments(List<TextSegment> segments) {
        if (segments != null) {
            allSegments.addAll(segments);
        }
    }

    /**
     * 清空索引
     */
    public void clear() {
        allSegments.clear();
    }

    /**
     * BM25 关键词检索
     * @param query 用户查询词
     * @return 按相关性排序的文本片段列表
     */
    public List<TextSegment> retrieve(String query) {
        log.info("开始 BM25 关键词检索，查询词：{}，返回前{}条", query, bm25TopK);

        // 1. 获取所有文本片段
        List<TextSegment> segments = new ArrayList<>(allSegments);
        if (segments.isEmpty()) {
            log.warn("BM25 检索：向量库中无文本片段");
            return Collections.emptyList();
        }

        // 2. 计算每个片段与查询词的 BM25 相似度
        Map<TextSegment, Double> scoreMap = new ConcurrentHashMap<>();
        for (TextSegment segment : segments) {
            double score = calculateBM25Score(query, segment.text());
            if (score > 0) {
                scoreMap.put(segment, score);
            }
        }

        // 3. 按相似度降序排序，取前 K 条
        List<TextSegment> result = scoreMap.entrySet().stream()
                .sorted((e1, e2) -> Double.compare(e2.getValue(), e1.getValue()))
                .limit(bm25TopK)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());

        log.info("BM25 检索完成，匹配到{}条相关片段", result.size());
        return result;
    }

    /**
     * 计算 BM25 相似度
     * BM25 公式：
     * score(q, d) = Σ IDF(qi) * (f(qi, d) * (k1 + 1)) / (f(qi, d) + k1 * (1 - b + b * |d|/avgdl))
     * 
     * @param query 查询词
     * @param text 文本片段
     * @return BM25 得分
     */
    private double calculateBM25Score(String query, String text) {
        // 分词
        List<String> queryWords = splitToWords(query);
        List<String> textWords = splitToWords(text);
        
        if (queryWords.isEmpty() || textWords.isEmpty()) {
            return 0.0;
        }

        // 计算平均文档长度
        double avgDocLength = allSegments.stream()
                .mapToDouble(s -> splitToWords(s.text()).size())
                .average()
                .orElse(100.0);

        // 计算文档频率（包含查询词的文档数）
        Map<String, Integer> docFreq = new HashMap<>();
        for (TextSegment segment : allSegments) {
            List<String> words = splitToWords(segment.text());
            Set<String> uniqueWords = new HashSet<>(words);
            for (String word : uniqueWords) {
                docFreq.put(word, docFreq.getOrDefault(word, 0) + 1);
            }
        }

        double score = 0.0;
        int textLength = textWords.size();

        // 对每个查询词计算 BM25 分数
        for (String queryWord : queryWords) {
            // 计算词频
            int termFreq = Collections.frequency(textWords, queryWord);
            if (termFreq == 0) {
                continue;
            }

            // 计算 IDF
            int df = docFreq.getOrDefault(queryWord, 0);
            int n = allSegments.size();
            double idf = Math.log((n - df + 0.5) / (df + 0.5) + 1.0);

            // 计算 BM25 词频部分
            double numerator = termFreq * (K1 + 1);
            double denominator = termFreq + K1 * (1 - B + B * textLength / avgDocLength);
            
            score += idf * numerator / denominator;
        }

        return score;
    }

    /**
     * 文本分词（简单实现，生产环境可替换为 IK 分词器/结巴分词，提升中文分词效果）
     */
    private List<String> splitToWords(String text) {
        if (text == null || text.trim().isEmpty()) {
            return Collections.emptyList();
        }
        // 去除标点、转小写、按空格分割
        String cleanText = text.replaceAll("[\\pP\\pS]", " ").toLowerCase().trim();
        String[] words = cleanText.split("\\s+");
        List<String> result = new ArrayList<>();
        for (String word : words) {
            if (!word.isEmpty()) {
                result.add(word);
            }
        }
        return result;
    }
}
