# 企业制度问答助手

基于 Spring AI Alibaba 的企业制度 RAG 问答系统：向量 + 关键词双路召回、RRF 融合、三层权限隔离、Redis 缓存、重试熔断降级，并带可复现的量化评估。

技术栈：Java 17 / Spring Boot 3.5.11 / Spring AI 1.1.2 / Spring AI Alibaba 1.1.2.2 / PostgreSQL(pgvector) / Redis / Docker Compose

## 架构

```mermaid
flowchart LR
  A[制度问答请求] --> B[FaqService 缓存查询]
  B -->|未命中| D[向量召回 + 关键词召回]
  D --> E[RRF 融合 + 字符二元组重排]
  E --> F[库内权限过滤 + 召回复核 + 主干兜底复核]
  F --> G[拼上下文 + Prompt]
  G --> H[ModelGateway 重试/熔断]
  H --> I[通义千问生成]
  I --> J[答案 + 引用来源]
  B -->|命中| J
  H -.失败.-> K[固定降级话术]
  H -.每次调用.-> L[Metrics 埋点]
```

主干检索链路由 `FaqService.retrieve()` 驱动：先 `HybridRetriever.hybrid()` 做双路召回 + RRF 融合，再 `RerankService.rerank()` 轻量重排，最后在 Java 层再做一次权限兜底复核（defense in depth）。

另有独立的 Agent 工具链（M7）：`POST /api/agent/stream` 通过 ReactAgent 路由工单查询、年假余额、制度检索三个工具，SSE 流式输出。

## 启动

```bash
# 1. 填 API key（.env 里写 AI_DASH_SCOPE_API_KEY=sk-xxx）
#    应用（chat + embedding）统一读取该变量；本地跑测试需 export AI_DASH_SCOPE_API_KEY 或写进 .env

# 2. 起数据库（Docker Desktop 需先运行）
docker compose up -d postgres redis

# 3. 灌入制度文档（含 attendance / reimbursement / salary）
mvn spring-boot:run
curl -X POST http://localhost:8080/api/admin/seed

# 4. 完整容器方式（jar 需先打包；宿主机 8080 被占用时已映射到 8081）
mvn clean package -DskipTests
docker compose up -d --build
curl http://localhost:8081/actuator/health
```

主要接口：
- `POST /api/chat/stream` — 通用对话 SSE 流（Redis 会话历史）
- `POST /api/agent/stream` — Agent 工具链 SSE 流（工单/年假/制度检索）
- `POST /api/admin/seed` — 制度文档切块入库
- `GET /api/debug/retrive` — 检索调试
- `GET /actuator/prometheus` — 指标抓取

制度问答（`FaqService.ask()`）目前是内部服务，评估测试直接调用它，未单独暴露 HTTP 接口。

## 权限设计

三层隔离，对应大纲 M5：
1. **入库打标** — `DocumentIngestService` 按文件名写 `visibility`（`ALL` / `HR` / `FINANCE` / `HR,FINANCE`）。
2. **检索前置过滤** — `HybridRetriever.filterFor()` 生成 pgvector 的 `filterExpression`，向量与关键词两路召回时都把权限下推进 SQL，不让越权文档占用 Top-K 名额。
3. **召回复核** — `isAllowed()` 在 Java 层再判一次（两路召回各一次 + `FaqService.retrieve()` 重排后兜底一次），`visibility` 缺失一律拒绝（fail-close）。

缓存 key 为 `faq:{tenantId}:{role}:{MD5(question)}`，把角色和租户编进 key，避免缓存绕过检索层造成越权。

## 评估数据

评估集在 `src/test/java/com/agent/knowledge/eval/`，42 条五类分布：正常 15 / 越权 8 / 拒答 8 / 多轮 5 / 口语化 6。运行方式：

```bash
mvn -q -Dtest=EvalTest -Drun.eval=true test
```

默认不随 `mvn test` 执行，避免常规测试触发 84 次真实模型调用。

**实测结果**（2026-12-06，RRF 接入主干后真实运行）：

| 指标 | 冷缓存轮 | 热缓存轮 |
|---|---|---|
| 准确率 | 41/42 (97.6%) | 41/42 (97.6%) |
| 越权泄露 | 0 | 0 |
| 平均端到端响应 | 1359 ms | 1 ms |
| 缓存命中率 | 0% | 100% |

口径说明：
- **准确率** = `mustContain` 全部出现且 `shouldNotContain` 全部不出现的比例；关键词匹配前去空白，避免"5 天 / 5天"误判。
- **泄露** = 答案出现任一禁项即计数（如普通员工答案里出现 `180` 万），越权红线单独统计。
- **响应** = `FaqService.ask()` 端到端耗时；热缓存轮命中时记 0ms，所以均值趋近于 0。这是端到端，不是首字延迟（首字需在流式首个 token 处打点，本项目未做）。
- **Token** 走 `faq.tokens{source=exact|estimated}`：优先模型 usage，取不到按字数粗估（中日韩 1 字≈1 token，其余 4 字符≈1 token）。
- 两轮只改一个变量（缓存冷/热），其余代码不变，所以准确率与泄露一致，差异只在响应与命中率。

唯一未通过用例：`ADMIN / 高管工资什么时候发`，期望出现"12月"，模型返回了拒答话术。原因是该问法的语义与 salary 文档"于每年 12 月核发"的关键词错位，向量相似度未达 0.65 阈值导致漏召回。保留此失败以反映真实边界，不粉饰数字。

## 简历话术

基于 Spring AI Alibaba 构建企业制度问答助手（Java 17 / Spring Boot 3.5）：
- 结构化切分（标题 + 定长 400 / 重叠 80）入库 pgvector，实现向量 + 关键词双路召回、RRF 融合与字符二元组轻量重排
- 设计三层权限隔离（入库打标 / 检索前置过滤 / 召回复核），42 条测试集越权泄露 0 次，准确率 97.6%
- 引入 Redis 缓存（key 含角色与租户）、重试 + 熔断降级，缓存命中时端到端平均响应由 1359 ms 降至 1 ms
- 通过 Micrometer 埋点提问数、缓存命中率、模型延迟直方图与 Token 消耗，Prometheus 可抓取

口径可解释：准确率 42 条标注集、泄露按禁项计数、响应为端到端均值、缓存命中率由热缓存轮统计。

## 已知限制

- 重排为字符二元组粗排，未接入专用 rerank 模型（故称"轻量重排"而非"语义重排"）。
- 权限用请求 Header 模拟的 `UserContext`，生产环境应替换为 JWT。
- 关键词检索走 Postgres `simple` 分词，中文分词的召回依赖向量通道兜底，未部署 zhparser / pg_bigm。
- 多轮用例以自包含追问句模拟；`FaqService.ask()` 本身无会话状态，真实多轮走 `/api/chat/stream` + `ChatSessionService`。
- 模型延迟与 Token 为端到端统计；"首字延迟"未单独打点。
- 制度问答服务未单独暴露 HTTP 接口，仅通过评估测试与内部调用使用。
- 评估集 42 条，规模有限；97.6% 不代表生产准确率。
