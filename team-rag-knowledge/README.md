# 团队 RAG 智能知识库

基于 LangChain4j 框架的团队 RAG 知识库，实现文档上传、语义分块、混合检索、向量存储、问答交互全流程。

## 技术栈

- **框架**：SpringBoot 3.2.6 + LangChain4j 0.35.0
- **向量模型**：阿里百炼 text-embedding-v3（1024 维度）
- **大模型**：阿里百炼 qwen-plus
- **向量存储**：Pinecone
- **检索策略**：BM25 关键词检索 + 向量语义检索（混合检索）
- **分块策略**：基于余弦相似度的语义分块

## 环境准备

1. **JDK 17+**
2. **Maven 3.9+**
3. **阿里百炼账号**：获取 `DASH_SCOPE_API_KEY`
4. **Pinecone 账号**：获取 `PINECONE_API_KEY`，创建 Index（维度 1024）

## 配置环境变量

```bash
# Windows
set DASH_SCOPE_API_KEY=your_dashscope_api_key
set PINECONE_API_KEY=your_pinecone_api_key
set PINECONE_INDEX=your_index_name
set PINECONE_REGION=us-east-1

# Linux/Mac
export DASH_SCOPE_API_KEY=your_dashscope_api_key
export PINECONE_API_KEY=your_pinecone_api_key
export PINECONE_INDEX=your_index_name
export PINECONE_REGION=us-east-1
```

## 运行项目

```bash
cd team-rag-knowledge
mvn clean install
mvn spring-boot:run
```

启动成功后访问接口文档：http://localhost:8080/doc.html

## 接口说明

### 1. 文档上传

**接口**：`POST /api/document/upload`

**参数**：
- `file`：文档文件（PDF/Word/MD/TXT）
- `docType`：文档类型（可选）
- `description`：文档描述（可选）

**示例**：
```bash
curl -X POST "http://localhost:8080/api/document/upload" \
  -F "file=@/path/to/document.pdf" \
  -F "docType=开发规范" \
  -F "description=Redis 开发规范文档"
```

### 2. RAG 流式问答

**接口**：`POST /api/rag/qa`

**请求体**：
```json
{
  "query": "Redis 缓存穿透如何解决"
}
```

**响应**：流式文本

## 项目结构

```
com.team.rag
├── config/              # 配置类
│   ├── EmbeddingConfig.java
│   ├── PineconeConfig.java
│   └── RAGConfig.java
├── service/             # 业务服务
│   ├── DocumentService.java
│   └── RagQAService.java
├── util/                # 工具类
│   ├── SemanticSplitter.java
│   └── BM25Retriever.java
├── bean/                # 实体类
│   ├── DocumentForm.java
│   └── RagQo.java
├── controller/          # 接口层
│   ├── DocumentController.java
│   └── RagQAController.java
└── TeamRagApplication.java
```

## 核心特性

1. **语义分块**：基于余弦相似度的动态分块，避免语义断裂
2. **混合检索**：BM25 + 向量检索，提升检索准确性
3. **流式输出**：大模型答案流式返回，提升用户体验
4. **低幻觉设计**：强制基于知识库回答，避免编造

## 生产环境优化建议

1. 添加 MySQL 存储文档元数据
2. 使用 IK 分词器提升中文分词准确性
3. 集成聊天记忆功能
4. 添加权限控制
5. 实现批量上传
6. 添加 Redis 缓存
7. 完善日志与监控
