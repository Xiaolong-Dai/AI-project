package com.team.rag.service;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.dashscope.QwenStreamingChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.pinecone.PineconeEmbeddingStore;
import com.team.rag.util.BM25Retriever;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.*;
import java.util.stream.Collectors;

/**
 * RAG 问答服务：实现 BM25+ 向量混合检索，将检索结果拼接为提示词，传给大模型生成答案
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RagQAService {

    private final PineconeEmbeddingStore pineconeEmbeddingStore;
    private final BM25Retriever bm25Retriever;
    private final QwenStreamingChatModel streamingChatModel;
    private final EmbeddingModel embeddingModel;

    @Value("${rag.hybrid-retrieval.vector-top-k}")
    private Integer vectorTopK;

    @Value("${rag.hybrid-retrieval.final-top-k}")
    private Integer finalTopK;

    @Value("${rag.vector-retrieval.min-score}")
    private Double minScore;

    @Value("${pinecone.namespace}")
    private String pineconeNamespace;

    /**
     * 流式问答
     * @param query 用户问题
     * @return 流式响应
     */
    public Flux<String> qa(String query) {
        log.info("开始 RAG 问答，问题：{}", query);

        Sinks.Many<String> sink = Sinks.many().unicast().onBackpressureBuffer();

        // 1. 混合检索：BM25 + 向量检索
        List<TextSegment> retrievedSegments = hybridRetrieve(query);

        if (retrievedSegments.isEmpty()) {
            // 无相关知识，返回提示
            sink.tryEmitNext("抱歉，知识库中未找到与\"" + query + "\"相关的信息。请上传相关文档后再试。");
            sink.tryEmitComplete();
            return sink.asFlux();
        }

        // 2. 构建提示词
        String userPrompt = buildUserPrompt(retrievedSegments, query);

        // 3. 调用大模型生成流式答案
        streamingChatModel.generate(UserMessage.from(userPrompt), new dev.langchain4j.model.StreamingResponseHandler<dev.langchain4j.data.message.AiMessage>() {
            @Override
            public void onNext(String token) {
                sink.tryEmitNext(token);
            }

            @Override
            public void onComplete(dev.langchain4j.data.response.Response<dev.langchain4j.data.message.AiMessage> response) {
                log.info("问答完成");
                sink.tryEmitComplete();
            }

            @Override
            public void onError(Throwable error) {
                log.error("问答失败", error);
                sink.tryEmitError(error);
            }
        });

        return sink.asFlux();
    }

    /**
     * 混合检索：BM25 + 向量检索
     */
    private List<TextSegment> hybridRetrieve(String query) {
        log.info("开始混合检索：BM25 + 向量检索");

        // BM25 检索
        List<TextSegment> bm25Results = bm25Retriever.retrieve(query);
        log.info("BM25 检索结果：{}条", bm25Results.size());

        // 向量检索
        List<TextSegment> vectorResults = vectorRetrieve(query);
        log.info("向量检索结果：{}条", vectorResults.size());

        // 合并去重
        Set<String> seenTexts = new HashSet<>();
        List<TextSegment> mergedResults = new ArrayList<>();

        for (TextSegment segment : bm25Results) {
            if (!seenTexts.contains(segment.text())) {
                mergedResults.add(segment);
                seenTexts.add(segment.text());
            }
        }

        for (TextSegment segment : vectorResults) {
            if (!seenTexts.contains(segment.text())) {
                mergedResults.add(segment);
                seenTexts.add(segment.text());
            }
        }

        // 截取前 K 条
        List<TextSegment> finalResults = mergedResults.stream()
                .limit(finalTopK)
                .collect(Collectors.toList());

        log.info("混合检索最终结果：{}条", finalResults.size());
        return finalResults;
    }

    /**
     * 向量检索
     */
    private List<TextSegment> vectorRetrieve(String query) {
        try {
            // 向量化查询
            EmbeddingSearchRequest searchRequest = EmbeddingSearchRequest.builder()
                    .queryEmbedding(embeddingModel.embed(query).content())
                    .maxResults(vectorTopK)
                    .minScore(minScore)
                    .build();

            EmbeddingSearchResult searchResult = pineconeEmbeddingStore.search(searchRequest);

            List<TextSegment> result = new ArrayList<>();
            for (Object matchObj : searchResult.matches()) {
                // 0.35.0 版本返回的是 EmbeddingMatch 类型
                if (matchObj != null) {
                    // 使用反射获取 embedded 对象
                    try {
                        Object embedded = matchObj.getClass().getMethod("embedded").invoke(matchObj);
                        if (embedded instanceof TextSegment) {
                            result.add((TextSegment) embedded);
                        }
                    } catch (Exception e) {
                        log.warn("无法获取 embedded 对象", e);
                    }
                }
            }
            return result;
        } catch (Exception e) {
            log.error("向量检索失败", e);
            return Collections.emptyList();
        }
    }

    /**
     * 构建用户提示词（包含检索到的上下文和问题）
     */
    private String buildUserPrompt(List<TextSegment> segments, String question) {
        StringBuilder contextBuilder = new StringBuilder();
        contextBuilder.append("以下是从知识库中检索到的相关信息：\n\n");

        for (int i = 0; i < segments.size(); i++) {
            TextSegment segment = segments.get(i);
            contextBuilder.append("【参考资料 ").append(i + 1).append("】\n");
            contextBuilder.append(segment.text()).append("\n\n");
        }

        contextBuilder.append("请根据以上参考资料回答用户的问题。\n");
        contextBuilder.append("要求：\n");
        contextBuilder.append("1. 仅基于参考资料回答，不要编造信息\n");
        contextBuilder.append("2. 如果参考资料中没有相关信息，请明确说明\n");
        contextBuilder.append("3. 回答要准确、简洁、有条理\n");
        contextBuilder.append("4. 如果涉及代码或命令，请准确引用\n\n");
        contextBuilder.append("用户问题：").append(question);

        return contextBuilder.toString();
    }
}
