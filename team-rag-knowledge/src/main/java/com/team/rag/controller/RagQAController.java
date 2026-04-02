package com.team.rag.controller;

import com.team.rag.bean.RagQo;
import com.team.rag.service.RagQAService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.HashMap;
import java.util.Map;

/**
 * RAG 问答接口：提供流式问答接口，支持团队成员通过问题查询知识库
 */
@Slf4j
@RestController
@RequestMapping("/api/rag")
@RequiredArgsConstructor
@Tag(name = "RAG 问答", description = "基于知识库的智能问答")
public class RagQAController {

    private final RagQAService ragQAService;

    /**
     * 流式问答
     * @param ragQo 问答请求
     * @return 流式响应
     */
    @PostMapping(value = "/qa", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "RAG 流式问答", description = "基于知识库内容进行智能问答，返回流式响应")
    public Flux<String> qa(@RequestBody RagQo ragQo) {
        log.info("收到 RAG 问答请求：{}", ragQo.getQuery());

        try {
            return ragQAService.qa(ragQo.getQuery());

        } catch (Exception e) {
            log.error("RAG 问答失败", e);
            return Flux.just("抱歉，服务处理失败：" + e.getMessage());
        }
    }

    /**
     * 简单问答（非流式）
     * @param query 查询问题
     * @return 完整答案
     */
    @PostMapping("/qa/simple")
    @Operation(summary = "RAG 简单问答", description = "基于知识库内容进行智能问答，返回完整答案")
    public ResponseEntity<Map<String, Object>> qaSimple(
            @Parameter(description = "查询问题", required = true) @RequestParam("query") String query) {

        log.info("收到 RAG 简单问答请求：{}", query);

        try {
            StringBuilder answer = new StringBuilder();
            ragQAService.qa(query)
                    .doOnComplete(() -> log.info("问答完成"))
                    .blockLast(); // 等待完成

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("query", query);
            result.put("answer", answer.toString());

            return ResponseEntity.ok(result);

        } catch (Exception e) {
            log.error("RAG 问答失败", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "问答失败：" + e.getMessage());

            return ResponseEntity.badRequest().body(result);
        }
    }
}
