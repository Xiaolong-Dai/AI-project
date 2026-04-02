package com.team.rag;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

/**
 * 团队 RAG 智能知识库启动类
 * 
 * 基于 LangChain4j 框架，实现文档上传、语义分块、混合检索、向量存储、问答交互全流程
 * 
 * 技术栈：
 * - SpringBoot 3.2.6
 * - LangChain4j 1.0.0-beta3
 * - 阿里百炼 text-embedding-v3（向量模型）
 * - 阿里百炼 qwen-plus（大模型）
 * - Pinecone（向量数据库）
 * - BM25 + 向量混合检索
 * - 语义分块
 * 
 * @author Team RAG
 */
@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class TeamRagApplication {

    public static void main(String[] args) {
        SpringApplication.run(TeamRagApplication.class, args);
        System.out.println("========================================");
        System.out.println("  团队 RAG 智能知识库启动成功！");
        System.out.println("  接口文档：http://localhost:8080/doc.html");
        System.out.println("========================================");
    }
}
