package com.team.rag.util;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 语义分块工具：基于余弦相似度的动态分块，解决固定分块语义断裂问题
 * 步骤：1.初步按句子/段落切分 2.向量化计算相似度 3.高于阈值则合并 4.最终生成语义完整的块
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SemanticSplitter {

    private final EmbeddingModel embeddingModel;

    // 语义分块相似度阈值
    @Value("${rag.semantic-splitter.similarity-threshold}")
    private Double similarityThreshold;

    // 单块最大 token 数
    @Value("${rag.semantic-splitter.max-tokens}")
    private Integer maxTokens;

    // 块间重叠 token
    @Value("${rag.semantic-splitter.overlap-tokens}")
    private Integer overlapTokens;

    /**
     * 对文档进行语义分块
     * @param document 原始文档
     * @return 语义完整的文本块列表
     */
    public List<TextSegment> split(Document document) {
        log.info("开始对文档 [{}] 进行语义分块，相似度阈值：{}，最大 token：{}", 
                document.metadata().get("name"), similarityThreshold, maxTokens);
        
        // 使用 LangChain4j 的 DocumentSplitters 进行基础分块
        int maxSegmentSize = maxTokens / 4;
        List<TextSegment> baseSegments = DocumentSplitters.recursive(maxSegmentSize, 0)
                .split(document);
        
        if (baseSegments.size() <= 1) {
            return baseSegments; // 只有一个片段，无需合并
        }

        // 向量化所有基础片段
        List<Embedding> embeddings = new ArrayList<>();
        for (TextSegment segment : baseSegments) {
            Embedding embedding = embeddingModel.embed(segment.text()).content();
            embeddings.add(embedding);
        }

        // 基于余弦相似度合并片段，生成语义块
        List<TextSegment> semanticSegments = new ArrayList<>();
        StringBuilder currentBlock = new StringBuilder(baseSegments.get(0).text());

        for (int i = 1; i < baseSegments.size(); i++) {
            TextSegment currentSeg = baseSegments.get(i - 1);
            TextSegment nextSeg = baseSegments.get(i);
            Embedding currentEmb = embeddings.get(i - 1);
            Embedding nextEmb = embeddings.get(i);

            // 计算余弦相似度
            double similarity = calculateCosineSimilarity(currentEmb.vector(), nextEmb.vector());

            // 相似度高于阈值则合并
            if (similarity >= similarityThreshold) {
                currentBlock.append("\n").append(nextSeg.text());
            } else {
                // 不满足条件，保存当前块，开始新块
                semanticSegments.add(TextSegment.from(currentBlock.toString()));
                currentBlock = new StringBuilder(nextSeg.text());
            }
        }

        // 保存最后一个块
        semanticSegments.add(TextSegment.from(currentBlock.toString()));
        
        log.info("文档 [{}] 语义分块完成，原始{}个基础片段，生成{}个语义块", 
                document.metadata().get("name"), baseSegments.size(), semanticSegments.size());
        return semanticSegments;
    }

    /**
     * 计算余弦相似度
     * @param vec1 向量 1
     * @param vec2 向量 2
     * @return 余弦相似度（0-1，越高越相似）
     */
    private double calculateCosineSimilarity(float[] vec1, float[] vec2) {
        if (vec1.length != vec2.length) {
            throw new IllegalArgumentException("向量维度不一致，无法计算相似度");
        }
        double dotProduct = 0.0;
        double norm1 = 0.0;
        double norm2 = 0.0;
        for (int i = 0; i < vec1.length; i++) {
            dotProduct += vec1[i] * vec2[i];
            norm1 += Math.pow(vec1[i], 2);
            norm2 += Math.pow(vec2[i], 2);
        }
        return dotProduct / (Math.sqrt(norm1) * Math.sqrt(norm2));
    }
}
