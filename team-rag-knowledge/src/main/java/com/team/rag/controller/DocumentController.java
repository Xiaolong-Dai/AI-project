package com.team.rag.controller;

import com.team.rag.bean.DocumentForm;
import com.team.rag.service.DocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.Map;

/**
 * 文档管理接口：提供文档上传接口，支持团队上传 PDF/Word/MD/TXT 等格式的文档
 */
@Slf4j
@RestController
@RequestMapping("/api/document")
@RequiredArgsConstructor
@Tag(name = "文档管理", description = "文档上传、删除等操作")
public class DocumentController {

    private final DocumentService documentService;

    /**
     * 上传文档
     * @param file 文档文件
     * @param docType 文档类型
     * @param description 文档描述
     * @return 处理结果
     */
    @PostMapping("/upload")
    @Operation(summary = "上传文档", description = "上传 PDF/Word/MD/TXT 等格式的文档到知识库")
    public ResponseEntity<Map<String, Object>> uploadDocument(
            @Parameter(description = "文档文件", required = true) @RequestParam("file") MultipartFile file,
            @Parameter(description = "文档类型（如：项目资料/开发规范/新人培训/问题排查）") @RequestParam(value = "docType", required = false) String docType,
            @Parameter(description = "文档描述") @RequestParam(value = "description", required = false) String description) {

        log.info("收到文档上传请求：{}, 类型：{}", file.getOriginalFilename(), docType);

        try {
            int segmentCount = documentService.uploadDocument(file, docType, description);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("message", "文档上传成功");
            result.put("fileName", file.getOriginalFilename());
            result.put("segmentCount", segmentCount);

            return ResponseEntity.ok(result);

        } catch (Exception e) {
            log.error("文档上传失败", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "文档上传失败：" + e.getMessage());

            return ResponseEntity.badRequest().body(result);
        }
    }

    /**
     * 删除文档（按类型）
     * @param docType 文档类型
     * @return 处理结果
     */
    @DeleteMapping("/delete")
    @Operation(summary = "删除文档", description = "按文档类型删除知识库中的文档")
    public ResponseEntity<Map<String, Object>> deleteDocument(
            @Parameter(description = "文档类型", required = true) @RequestParam("docType") String docType) {

        log.info("收到文档删除请求，类型：{}", docType);

        try {
            documentService.deleteByDocType(docType);

            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("message", "文档删除成功");

            return ResponseEntity.ok(result);

        } catch (Exception e) {
            log.error("文档删除失败", e);

            Map<String, Object> result = new HashMap<>();
            result.put("success", false);
            result.put("message", "文档删除失败：" + e.getMessage());

            return ResponseEntity.badRequest().body(result);
        }
    }
}
