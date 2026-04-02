package com.team.rag.service;

import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.loader.FileSystemDocumentLoader;
import dev.langchain4j.data.document.parser.apache.pdfbox.ApachePdfBoxDocumentParser;
import dev.langchain4j.data.document.parser.apache.poi.ApachePoiDocumentParser;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.pinecone.PineconeEmbeddingStore;
import com.team.rag.util.SemanticSplitter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

/**
 * 文档服务：实现文档上传、解析、语义分块、向量化、入库全流程
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    private final SemanticSplitter semanticSplitter;
    private final EmbeddingModel embeddingModel;
    private final PineconeEmbeddingStore pineconeEmbeddingStore;

    @Value("${pinecone.namespace}")
    private String pineconeNamespace;

    // 临时文件存储目录
    private static final String UPLOAD_DIR = System.getProperty("java.io.tmpdir") + "/team-rag-docs";

    /**
     * 上传并处理文档
     * @param file 上传的文件
     * @param docType 文档类型
     * @param description 文档描述
     * @return 处理的语义块数量
     */
    public int uploadDocument(MultipartFile file, String docType, String description) {
        log.info("开始上传文档：{}, 类型：{}, 描述：{}", file.getOriginalFilename(), docType, description);

        try {
            // 创建临时目录
            Path uploadPath = Paths.get(UPLOAD_DIR);
            if (!Files.exists(uploadPath)) {
                Files.createDirectories(uploadPath);
            }

            // 保存临时文件
            String fileName = UUID.randomUUID() + "_" + file.getOriginalFilename();
            Path filePath = uploadPath.resolve(fileName);
            Files.write(filePath, file.getBytes());

            // 解析文档
            Document document = parseDocument(filePath.toFile(), file.getOriginalFilename(), docType, description);
            
            // 语义分块
            List<TextSegment> segments = semanticSplitter.split(document);

            // 向量化并入库
            int embeddedCount = embedAndStore(segments);

            // 删除临时文件
            Files.deleteIfExists(filePath);

            log.info("文档 [{}] 处理完成，共生成{}个语义块，成功入库{}个", 
                    file.getOriginalFilename(), segments.size(), embeddedCount);
            return embeddedCount;

        } catch (IOException e) {
            log.error("文档上传失败：{}", file.getOriginalFilename(), e);
            throw new RuntimeException("文档上传失败：" + e.getMessage(), e);
        }
    }

    /**
     * 解析文档
     */
    private Document parseDocument(File file, String fileName, String docType, String description) {
        log.info("开始解析文档：{}", fileName);

        Document document;
        String lowerFileName = fileName.toLowerCase();

        if (lowerFileName.endsWith(".pdf")) {
            document = FileSystemDocumentLoader.loadDocument(file.toPath(), new ApachePdfBoxDocumentParser());
        } else if (lowerFileName.endsWith(".doc") || lowerFileName.endsWith(".docx")) {
            document = FileSystemDocumentLoader.loadDocument(file.toPath(), new ApachePoiDocumentParser());
        } else {
            // MD/TXT 等文本文件
            document = FileSystemDocumentLoader.loadDocument(file.toPath());
        }

        // 添加元数据
        document.metadata().put("name", fileName);
        document.metadata().put("type", docType != null ? docType : "未知");
        document.metadata().put("description", description != null ? description : "");
        document.metadata().put("uploadTime", System.currentTimeMillis());

        return document;
    }

    /**
     * 向量化并存储到 Pinecone
     */
    private int embedAndStore(List<TextSegment> segments) {
        log.info("开始向量化并存储{}个文本片段", segments.size());

        int count = 0;
        for (TextSegment segment : segments) {
            try {
                // 生成向量
                Embedding embedding = embeddingModel.embed(segment.text()).content();

                // 存储到 Pinecone（0.35.0 版本使用 add(Embedding, TextSegment) 方法）
                pineconeEmbeddingStore.add(embedding, segment);
                count++;
            } catch (Exception e) {
                log.error("向量化失败：{}", segment.text().substring(0, Math.min(50, segment.text().length())), e);
            }
        }

        return count;
    }

    /**
     * 删除文档（根据命名空间清理）
     * @param docType 文档类型
     */
    public void deleteByDocType(String docType) {
        log.info("删除文档类型 [{}] 的所有文档", docType);
        // 注：Pinecone 删除操作需要通过其 SDK 实现，此处为简化版本
        // 生产环境建议记录文档 ID 到 MySQL，通过 ID 删除
    }
}
