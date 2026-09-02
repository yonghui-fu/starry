# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 项目概述

Starry 是一个简版的 AI Agent 开发平台（参考 Dify），可本地部署，面向团队内部小规模使用（20-50 人同时在线）。

技术栈：Spring Boot 3.x + MyBatis-Plus + MySQL 8.x + Redis 7.x + pgvector
前端：Vue 3 + TypeScript + Element Plus + Vite
容器化：Docker + K8s

---

## 开发命令

```bash
# 后端构建
mvn clean package -DskipTests

# 后端运行（根目录）
mvn -pl starry-app -am clean compile exec:java

# 前端开发
cd starry-web && npm run dev

# 前端构建
cd starry-web && npm run build

# 完整启动（本地开发）
# 终端1: mvn -pl starry-app -am clean compile exec:java
# 终端2: cd starry-web && npm run dev
```

---

## 架构

### 模块划分
```
starry/
├── starry-app/            # 启动模块，Spring Boot Application
├── starry-provider/       # 模型提供商管理
├── starry-agent/          # Agent 管理与配置
├── starry-chat/           # 对话引擎
├── starry-mcp/            # MCP 工具管理与调用
├── starry-workflow/       # 工作流编排与执行
├── starry-knowledge/      # 知识库与 RAG
├── starry-common/         # 公共模块（工具类、常量、异常、DTO 基类）
├── starry-web/            # Vue 前端
└── deploy/              # Docker + K8s 部署配置
```

### 模块依赖关系
- starry-chat → starry-agent, starry-provider（对话时读取 Agent 配置和模型配置）
- starry-chat → starry-workflow（对话可能触发工作流）
- starry-chat → starry-knowledge（对话可能走 RAG 检索）
- starry-agent → starry-mcp（Agent 绑定工具）
- 所有业务模块 → starry-common
- starry-app → 所有业务模块（启动入口）

### 外部调用处理
- LLM 调用使用独立线程池（llmExecutor），和业务请求隔离
- Resilience4j 熔断，每个提供商独立熔断器
    - slidingWindowSize: 10
    - failureRateThreshold: 50%
    - waitDurationInOpenState: 30s
- 对话 SSE 流 300s 超时（chat.sse.timeout-ms），流式 LLM 单次读 120s 超时（chat.llm.stream-read-timeout-ms），同步 LLM 读超时 120s，连通性测试 10s
- 重试策略按异常类型区分：网络抖动重试，认证失败不重试，限流退避重试
- 流式响应使用 SseEmitter + 独立线程池

### 缓存策略
- Provider / Agent 配置：Redis Cache-Aside，TTL 30min，使用 `@Cacheable` / `@CacheEvict`；JSON 带 `@class` 类型信息，反序列化白名单见 RedisConfig（新增进缓存的字段类型需在白名单内，回归测试见 `RedisCacheRoundTripTest`）
- 对话上下文：Redis，TTL 2h，key = session:{sessionId}；每条消息存 JSON 字符串（无 `@class` 类型信息），读取时显式反序列化为 ChatMessage，不受白名单限制
- 对话消息持久化走 MySQL，不缓存
- MCP Server 配置数量少，不缓存

---

## 代码组织

### 后端模块内部结构
每个业务模块统一结构：
```
src/main/java/com/starry/{module}/
├── controller/        # REST 接口，只做参数校验和调用 Service
├── service/           # 业务逻辑接口
├── service/impl/      # 业务逻辑实现
├── mapper/            # MyBatis-Plus Mapper
├── entity/            # 数据库实体
├── dto/               # 请求/响应对象
├── config/            # 模块级配置类
├── exception/         # 模块级自定义异常
└── constant/          # 模块级常量
```

### 前端结构
```
starry-web/src/
├── api/               # 接口调用，按模块分文件
├── components/        # 公共组件
├── composables/       # 组合式函数
├── router/            # 路由配置
├── types/             # TypeScript 类型定义
├── utils/             # 工具函数（request.ts 等）
├── views/             # 页面组件，按模块分目录
│   ├── provider/
│   ├── agent/
│   └── chat/
└── App.vue
```

### 分层规则
- Controller 只做参数校验和调用 Service，不写业务逻辑
- Service 处理所有业务逻辑
- 跨模块调用走 Service 接口，不直接引用其他模块的 Mapper 或 Entity
- 公共工具类、基类放 starry-common

---

## 数据库规范

- 表名：小写下划线，不加前缀。例如 provider、chat_message
- 字段名：小写下划线。例如 api_key、base_url
- 主键：统一用 id，bigint 自增
- 时间字段：created_at、updated_at，datetime 类型
- 逻辑删除：deleted，tinyint，0=正常 1=删除
- 索引命名：idx_{表名}_{字段名}
- 所有外键在应用层维护，不建数据库级外键约束
- 字符集：utf8mb4
- 大表预判：chat_message 增长最快，提前考虑分页查询性能
- 分页查询避免 SELECT COUNT(*)，用游标分页或估算总数

### 核心数据模型
```
provider (模型提供商)
  └── model_config (模型配置) [1:N]

agent (Agent 配置)
  ├── → model_config [N:1]
  ├── ↔ mcp_server (MCP 工具) [M:N, 通过 agent_tool]
  └── → chat_session (对话会话) [1:N]
        └── → chat_message (对话消息) [1:N]

workflow (工作流定义)
  ├── → workflow_node (节点) [1:N]
  └── → workflow_edge (连线) [1:N]

knowledge_base (知识库)
  └── → document (文档) [1:N]
        └── → document_chunk (文档分块) [1:N]
```

---

## 接口规范

### 路径
RESTful 风格：/api/v1/{资源复数名}
```
GET    /api/v1/providers          # 列表（分页）
POST   /api/v1/providers          # 创建
GET    /api/v1/providers/{id}     # 详情
PUT    /api/v1/providers/{id}     # 更新
DELETE /api/v1/providers/{id}     # 删除
POST   /api/v1/providers/{id}/test-connection  # 非 CRUD 操作用动词
```

### 统一响应
所有接口返回 Result<T>：
```json
{ "code": 200, "message": "success", "data": {...} }
```

### 分页
- 请求：page（从 1 开始）、pageSize（默认 20，最大 100）
- 响应：Result<PageResult<T>>，PageResult 包含 list、total、page、pageSize

### 错误码
四位数字，按模块分段：
```
1000-1999  通用（参数错误、未授权、系统内部错误等）
2000-2999  Provider
3000-3999  Agent
4000-4999  Chat
5000-5999  MCP
6000-6999  Workflow
7000-7999  Knowledge
```

---

## 行为指令

### 写代码时
- 每个功能用最简单直接的方式实现
- 不引入不必要的设计模式，除非我明确要求
- 不做过度抽象，不过度工程化
- 不引入技术栈以外的依赖，需要时先问我
- 所有外部调用必须有超时设置
- 配置项外化到 application.yml，不硬编码
- 异常处理必须使用 ErrorCode 枚举，禁止硬编码错误码和错误信息

### 改代码时
- 先理解相关模块的设计意图
- 不要为了新功能破坏已有接口契约
- 改完确保已有测试通过

### 不确定时
- 架构选择给我 2-3 个方案对比，我来拍板
- 规范没覆盖的情况，先问我，不要自己编规矩

### 依赖注入
使用 `@Autowired` 字段注入，不使用构造器注入（禁止 `@RequiredArgsConstructor` / `private final`）：
```java
@Service
public class ProviderServiceImpl implements ProviderService {
    @Autowired
    ProviderMapper providerMapper;
    @Autowired
    ProviderAdapterFactory providerAdapterFactory;
}
```

### 异常处理
- 统一使用 `BizException(ErrorCode.XXX)`，禁止自定义异常类
- 禁止硬编码错误码和错误信息，必须使用 `ErrorCode` 枚举
- `ErrorCode` 按模块分段追加：1000-1999 通用，2000-2999 Provider，3000-3999 Agent，4000-4999 Chat，5000-5999 MCP，6000-6999 Workflow，7000-7999 Knowledge

### 线程池使用
- LLM 调用必须使用 @Qualifier("llmExecutor") 注入的线程池
- 异步非关键任务使用 @Qualifier("asyncExecutor")
- 禁止在业务代码中 new Thread() 或使用默认线程池

### 缓存使用
- 使用 Spring Cache 注解（`@Cacheable`、`@CacheEvict`）
- Redis Cache-Aside 模式：先查缓存，缓存不存在再查库并回填
- 缓存 key 命名：模块名-cache，如 "provider-cache"
