# Hello RAG

一个前后端分离的 RAG 知识库问答项目骨架，后端使用 Spring Boot + Spring AI，前端使用 React + Vite + TypeScript。

## 功能范围

- OpenAI 兼容 Chat 和 Embedding 配置
- Chroma 本地向量库
- 文件上传、切分、向量化入库
- 多轮会话问答
- 答案来源片段展示

## 项目结构

```text
hello-rag/
  backend/              # Spring Boot + Spring AI
  frontend/             # React + Vite
  docker-compose.yml    # Chroma 本地向量库
  .env.example          # 环境变量示例
```

## 启动方式

1. 准备环境变量：

```bash
cp .env.example .env
export OPENAI_API_KEY=你的密钥
export OPENAI_BASE_URL=https://api.openai.com
export OPENAI_CHAT_MODEL=gpt-4o-mini
export OPENAI_EMBEDDING_MODEL=text-embedding-3-small
```

2. 启动向量库：

```bash
docker compose up -d chroma
```

3. 启动后端：

```bash
cd backend
./mvnw spring-boot:run
```

4. 启动前端：

```bash
cd frontend
npm install
npm run dev
```

前端默认运行在 `http://localhost:5173`，并通过 Vite 代理访问 `http://localhost:8080/api`。

## API

### 多轮问答

```http
POST /api/chat
Content-Type: application/json

{
  "sessionId": "optional-session-id",
  "message": "介绍一下上传文档里的核心内容"
}
```

### 上传知识库文件

```http
POST /api/documents/upload
Content-Type: multipart/form-data

file=<your-file>
```

### 查询会话历史

```http
GET /api/conversations/{sessionId}
```

## 后续可扩展方向

- 将会话历史从内存迁移到 MySQL/PostgreSQL/Redis
- 将 Chroma 替换为 PGVector、Milvus 或 Elasticsearch
- 增加用户体系和知识库空间隔离
- 增加文档解析队列和索引进度查询

