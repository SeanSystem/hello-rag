# Hello RAG

一个前后端分离的 RAG 知识库问答项目骨架，后端使用 Spring Boot + Spring AI，前端使用 React + Vite + TypeScript。

## 功能范围

- OpenAI 兼容 Chat 和 Embedding 配置
- Milvus 本地向量库
- 文件上传后通过 MinerU API 统一解析为 Markdown，再切分、向量化入库
- 多轮会话问答
- 答案来源片段展示

## 项目结构

```text
hello-rag/
  backend/              # Spring Boot + Spring AI
  frontend/             # React + Vite
  docker-compose.yml    # Milvus Standalone 本地向量库
  .env.example          # 环境变量示例
```

## 启动方式

1. 准备环境变量：

```bash
cp .env.example .env
```

后端会自动读取根目录 `.env`。默认模型配置为阿里百炼：对话模型 `deepseek-v4-flash` 使用 OpenAI 兼容接口，向量模型 `tongyi-embedding-vision-plus-2026-03-06` 使用 DashScope 原生多模态 Embedding 接口，Milvus 向量维度 `1152`。

如果本机开启了代理或 VPN，并且 MinerU 返回的 Markdown CDN 链接下载时报 TLS 握手错误，可以在 `.env` 中配置 `MINERU_PROXY_HOST` 和 `MINERU_PROXY_PORT`。例如 macOS 系统代理是 `127.0.0.1:7890` 时：

```properties
MINERU_PROXY_HOST=127.0.0.1
MINERU_PROXY_PORT=7890
```

2. 启动向量库：

```bash
docker compose up -d milvus-standalone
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

前端默认运行在 `http://localhost:5173`，并通过 Vite 代理访问 `http://localhost:8080/api`。Milvus gRPC 端口为 `19530`，Web/健康检查端口为 `9091`，MinIO 控制台为 `http://localhost:9001`。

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

上传接口会调用 MinerU Agent 轻量解析 API：先申请签名上传地址，再上传文件，轮询任务完成后下载 Markdown，最后按 Markdown 标题和长度切块写入向量库。默认支持 PDF、图片、Docx、PPTx、Xlsx；受 MinerU 轻量接口限制，文件大小上限为 10MB。

### 查询会话历史

```http
GET /api/conversations/{sessionId}
```

## 后续可扩展方向

- 将会话历史从内存迁移到 MySQL/PostgreSQL/Redis
- 将 Milvus 从本地 Standalone 迁移到远程 Milvus/Zilliz Cloud
- 增加用户体系和知识库空间隔离
- 增加文档解析队列和索引进度查询
