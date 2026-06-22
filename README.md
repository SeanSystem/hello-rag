# Hello RAG

一个前后端分离的 RAG 知识库问答项目骨架，后端使用 Spring Boot + Spring AI，前端使用 React + Vite + TypeScript。

## 功能范围

- OpenAI 兼容 Chat 和 Embedding 配置
- Milvus 本地向量库
- 文件上传后通过 MinerU API 统一解析为 Markdown，再切分、向量化入库
- **图片感知与多模态 OCR 识别增强**：内置规则打分过滤低价值装饰图，仅对核心架构图、流程图或页面截图进行 OCR 并通过大模型（如 DeepSeek-OCR）分析总结，将结果混入对应文本切片以提高图像语义检索召回率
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

如果 DashScope Embedding 额度受限，可以切换到 Gitee AI OpenAI 兼容 Embedding 接口：

```properties
EMBEDDING_PROVIDER=gitee
GITEE_AI_BASE_URL=https://ai.gitee.com/v1
GITEE_AI_API_TOKEN=your-gitee-ai-token
GITEE_AI_EMBEDDING_MODEL=Qwen3-Embedding-0.6B
```

也可以切换到硅基流动 OpenAI 兼容 Embedding 接口：

```properties
EMBEDDING_PROVIDER=siliconflow
SILICONFLOW_BASE_URL=https://api.siliconflow.cn/v1
SILICONFLOW_API_KEY=your-siliconflow-key
SILICONFLOW_EMBEDDING_MODEL=BAAI/bge-m3
MILVUS_COLLECTION=hello_rag_siliconflow_bge_m3_1024
MILVUS_EMBEDDING_DIMENSION=1024
```

Gitee AI Embedding 接口文档见 `https://ai.gitee.com/docs/openapi/v1#tag/特征抽取/post/embeddings`，硅基流动 Embedding 接口文档见 `https://docs.siliconflow.cn/api-reference/embeddings/create-embeddings`。切换 Embedding 模型时，需确保返回向量维度与 `MILVUS_EMBEDDING_DIMENSION` 以及现有 Milvus collection 一致；当前项目默认使用 `1152`。硅基流动 `Qwen/Qwen3-Embedding-8B` 不支持 `1152` 维，建议使用 `1024` 维并切换到新的 Milvus collection。

MinerU 默认优先使用免登录的 Agent 轻量解析接口。轻量接口限制为 10MB / 20 页；当 PDF 本地页数或文件大小超过轻量限制，或轻量接口返回页数限制错误时，后端会自动切换到 MinerU 精准解析 API。精准解析 API 需要在 `.env` 中配置 MinerU API 管理页面创建的 Token：

```properties
MINERU_API_TOKEN=your-mineru-token
MINERU_PRECISE_BASE_URL=https://mineru.net/api/v4
MINERU_PRECISE_MODEL_VERSION=vlm
```

当前精准解析阈值默认为 200MB / 200 页，可通过 `MINERU_PRECISE_MAX_FILE_SIZE_BYTES` 和 `MINERU_PRECISE_MAX_PAGES` 调整。

3. 图片感知与多模态 OCR 配置（可选）：
系统内置了基于规则的高价值图片智能分类筛选机制，自动过滤低价值的 Logo 或装饰图，仅对架构图、流程图或页面截图等关键图表调用多模态大模型进行 OCR 提取和文本总结，并插回对应分块，增强检索的图文关联能力。

可在 `.env` 中进行以下配置：

```properties
# 是否启用图片多模态处理（默认 true）
RAG_IMAGES_ENABLED=true
# 高价值图片筛选评分阈值（默认 0.6，技术架构图、流程图等将自动得到 0.65d 以上评分）
RAG_IMAGES_SELECTION_THRESHOLD=0.6
# 单文档最大解析图片数量上限
RAG_IMAGES_MAX_PER_DOCUMENT=20
# 单文档最多选中的高价值图片上限（多模态 OCR 的最大处理数量）
RAG_IMAGES_MAX_SELECTED_PER_DOCUMENT=5
# 提取/总结图片的 API Key（支持硅基流动，默认使用模型 deepseek-ai/DeepSeek-OCR）
RAG_IMAGES_API_KEY=your-siliconflow-api-key
RAG_IMAGES_BASE_URL=https://api.siliconflow.cn/v1
RAG_IMAGES_MODEL=deepseek-ai/DeepSeek-OCR
```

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

前端默认使用流式问答接口：

```http
POST /api/chat/stream
Content-Type: application/json
Accept: text/event-stream

{
  "sessionId": "optional-session-id",
  "message": "介绍一下上传文档里的核心内容"
}
```

SSE 事件包括 `metadata`（会话 ID 与来源片段）、`delta`（答案增量文本）、`done`（结束）和 `error`（流式生成失败）。

### 上传知识库文件

```http
POST /api/documents/upload
Content-Type: multipart/form-data

file=<your-file>
```

上传接口会优先调用 MinerU Agent 轻量解析 API：先申请签名上传地址，再上传文件，轮询任务完成后下载 Markdown，最后按 Markdown 标题和长度切块写入向量库。默认支持 PDF、图片、Docx、PPTx、Xlsx。超过轻量接口限制时会切换到 MinerU 精准解析 API，下载结果 zip 中的 `full.md` 后继续执行同一套切块和入库流程。

### 查询会话历史

```http
GET /api/conversations/{sessionId}
```

## 后续可扩展方向

- 将会话历史从内存迁移到 MySQL/PostgreSQL/Redis
- 将 Milvus 从本地 Standalone 迁移到远程 Milvus/Zilliz Cloud
- 增加用户体系和知识库空间隔离
- 增加文档解析队列和索引进度查询
