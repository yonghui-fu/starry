-- Starry 数据库建表 DDL
-- 字符集: utf8mb4
-- 主键: id bigint 自增
-- 时间字段: created_at, updated_at datetime
-- 逻辑删除: deleted tinyint 默认 0

-- ============================================
-- provider (模型提供商)
-- ============================================
CREATE TABLE provider (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    name         VARCHAR(100) NOT NULL COMMENT '供应商名称，唯一',
    type         VARCHAR(30) NOT NULL COMMENT 'OPENAI/ANTHROPIC/OLLAMA/OPENAI_COMPATIBLE',
    base_url     VARCHAR(500) NOT NULL COMMENT 'API 基础地址',
    auth_config  JSON COMMENT '鉴权配置，结构按 type 不同',
    enabled      TINYINT DEFAULT 1 COMMENT '0=禁用 1=启用',
    deleted      TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE INDEX uk_provider_name (name),
    INDEX idx_provider_deleted (deleted),
    INDEX idx_provider_type (type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模型提供商';

-- ============================================
-- model_config (模型配置)
-- ============================================
CREATE TABLE model_config (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    provider_id       BIGINT NOT NULL COMMENT '所属供应商 ID',
    name              VARCHAR(100) NOT NULL COMMENT '展示名，如 GPT-4o',
    model_id          VARCHAR(100) NOT NULL COMMENT '调用时传给 API 的值',
    context_size      INT COMMENT '上下文窗口大小（token 数）',
    extra_params      JSON COMMENT '模型级别扩展参数',
    enabled           TINYINT DEFAULT 1 COMMENT '0=禁用 1=启用',
    deleted           TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_model_config_provider_id (provider_id),
    INDEX idx_model_config_deleted (deleted),
    INDEX idx_model_config_model_id (model_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='模型配置';

-- ============================================
-- provider_health (供应商健康状态)
-- ============================================
CREATE TABLE provider_health (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    provider_id     BIGINT NOT NULL COMMENT '供应商 ID',
    status          VARCHAR(20) DEFAULT 'UNKNOWN' COMMENT 'UP/DOWN/DEGRADED/UNKNOWN',
    last_check_at   DATETIME COMMENT '最后探测时间',
    last_success_at DATETIME COMMENT '最后成功时间',
    fail_count      INT DEFAULT 0 COMMENT '连续失败次数',
    latency_ms      INT COMMENT '最近一次延迟 ms',
    error_message   VARCHAR(500) COMMENT '最近失败原因',
    updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE INDEX idx_provider_health_provider_id (provider_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='供应商健康状态';

-- ============================================
-- mcp_server (MCP 工具服务器)
-- ============================================
CREATE TABLE mcp_server (
    id          BIGINT          NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(100)    NOT NULL,
    endpoint    VARCHAR(500)    NOT NULL,
    description VARCHAR(500)    DEFAULT '',
    enabled     TINYINT         NOT NULL DEFAULT 1,
    deleted     TINYINT         NOT NULL DEFAULT 0,
    created_at  DATETIME        NOT NULL,
    updated_at  DATETIME        NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='MCP Server 配置表';

-- ============================================
-- mcp_tool (MCP Server 暴露的工具，连通性测试时同步)
-- ============================================
CREATE TABLE mcp_tool (
    id           BIGINT          NOT NULL AUTO_INCREMENT PRIMARY KEY,
    server_id    BIGINT          NOT NULL COMMENT '所属 MCP Server ID',
    name         VARCHAR(100)    NOT NULL COMMENT '工具名称',
    description  VARCHAR(500)    DEFAULT '' COMMENT '工具描述',
    input_schema JSON            COMMENT '入参 JSON Schema',
    deleted      TINYINT         NOT NULL DEFAULT 0,
    created_at   DATETIME        NOT NULL,
    updated_at   DATETIME        NOT NULL,
    INDEX idx_mcp_tool_server_id (server_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='MCP 工具表';

-- ============================================
-- agent (Agent 配置)
-- ============================================
CREATE TABLE agent (
    id                BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name              VARCHAR(100) NOT NULL UNIQUE,
    description       VARCHAR(500) NOT NULL DEFAULT '',
    system_prompt     TEXT COMMENT '角色指令，可以很长',
    model_config_id   BIGINT NOT NULL COMMENT '绑定的模型配置',
    temperature       DECIMAL(3,2) NOT NULL DEFAULT 0.70 COMMENT '0.00~1.00',
    max_tokens        INT NOT NULL DEFAULT 2048,
    max_context_turns INT NOT NULL DEFAULT 10 COMMENT '保留最近几轮上下文',
    knowledge_base_id BIGINT DEFAULT NULL COMMENT '绑定的知识库 ID',
    workflow_id       BIGINT DEFAULT NULL COMMENT '绑定的工作流 ID',
    enabled           TINYINT NOT NULL DEFAULT 1,
    created_at        DATETIME NOT NULL,
    updated_at        DATETIME NOT NULL,
    deleted           TINYINT NOT NULL DEFAULT 0,
    INDEX idx_agent_model_config_id (model_config_id)
) COMMENT 'Agent 配置';

-- ============================================
-- agent_tool (Agent 与工具关联)
-- ============================================
CREATE TABLE agent_tool (
    id            BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    agent_id      BIGINT NOT NULL,
    tool_id       BIGINT NOT NULL COMMENT '关联 mcp_tool.id',
    created_at    DATETIME NOT NULL,
    UNIQUE KEY uk_agent_tool (agent_id, tool_id),
    INDEX idx_agent_tool_agent_id (agent_id)
) COMMENT 'Agent 与工具关联';

-- ============================================
-- chat_session (对话会话)
-- ============================================
CREATE TABLE chat_session (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    agent_id     BIGINT NOT NULL COMMENT '所属 Agent ID',
    title        VARCHAR(200) DEFAULT '' COMMENT '会话标题',
    status       VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE / ARCHIVED',
    deleted      TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_chat_session_agent_id (agent_id),
    INDEX idx_chat_session_deleted (deleted),
    INDEX idx_chat_session_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对话会话表';

-- ============================================
-- chat_message (对话消息)
-- ============================================
CREATE TABLE chat_message (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    session_id      BIGINT NOT NULL COMMENT '所属会话 ID',
    role            VARCHAR(20) NOT NULL COMMENT '消息角色：user / assistant / system',
    content         LONGTEXT NOT NULL COMMENT '消息内容',
    tokens          INT DEFAULT 0 COMMENT '消耗 token 数',
    finish_reason   VARCHAR(50) DEFAULT '' COMMENT 'LLM finish_reason',
    latency_ms      INT DEFAULT 0 COMMENT '首 token 到流结束耗时（ms）',
    deleted         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_chat_message_session_id (session_id),
    INDEX idx_chat_message_deleted (deleted),
    INDEX idx_chat_message_role (role),
    INDEX idx_chat_message_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='对话消息表';

-- ============================================
-- demo_item (示例表)
-- ============================================
CREATE TABLE demo_item (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    name         VARCHAR(100) NOT NULL COMMENT '名称',
    status       TINYINT NOT NULL DEFAULT 0 COMMENT '状态: 0=禁用 1=启用',
    deleted      TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    INDEX idx_demo_item_deleted (deleted),
    INDEX idx_demo_item_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='示例表';

-- ============================================
-- knowledge_base (知识库)
-- ============================================
CREATE TABLE knowledge_base (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    name        VARCHAR(100) NOT NULL COMMENT '知识库名称',
    description VARCHAR(500) DEFAULT '' COMMENT '描述',
    enabled     TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '0=禁用 1=启用',
    deleted     TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at  DATETIME     NOT NULL COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL COMMENT '更新时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='知识库';

-- ============================================
-- document (文档)
-- ============================================
CREATE TABLE document (
    id                BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    knowledge_base_id BIGINT       NOT NULL COMMENT '所属知识库 ID',
    name              VARCHAR(200) NOT NULL COMMENT '文档名称',
    file_type         VARCHAR(20)  NOT NULL COMMENT '文件类型: txt / pdf / md',
    file_size         BIGINT       NOT NULL COMMENT '文件大小(字节)',
    status            VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT '状态: PENDING / PROCESSING / DONE / FAILED',
    error_message     VARCHAR(500) DEFAULT '' COMMENT '错误信息',
    chunk_count       INT          NOT NULL DEFAULT 0 COMMENT '分段数量',
    deleted           TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at        DATETIME     NOT NULL COMMENT '创建时间',
    updated_at        DATETIME     NOT NULL COMMENT '更新时间',
    INDEX idx_document_kb_id (knowledge_base_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='文档';

-- ============================================
-- document_chunk (文档分块) pgvectpr
-- ============================================
CREATE TABLE document_chunk (
    id                BIGSERIAL    PRIMARY KEY,
    knowledge_base_id BIGINT       NOT NULL COMMENT '冗余，检索时免 JOIN',
    document_id       BIGINT       NOT NULL COMMENT '所属文档 ID',
    chunk_index       INT          NOT NULL COMMENT '分块序号',
    content           TEXT         NOT NULL COMMENT '分块内容',
    embedding         VECTOR(1536) NOT NULL COMMENT '向量化后的向量 (text-embedding-3-small)',
    token_count       INT          NOT NULL DEFAULT 0 COMMENT '分块 token 数',
    deleted           SMALLINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='文档分块';

-- ============================================
-- workflow (工作流)
-- ============================================
CREATE TABLE workflow (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    name        VARCHAR(100) NOT NULL COMMENT '工作流名称',
    description VARCHAR(500) DEFAULT '' COMMENT '描述',
    status      VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT '状态: DRAFT / PUBLISHED',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at  DATETIME     NOT NULL COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL COMMENT '更新时间',
    INDEX idx_workflow_deleted (deleted),
    INDEX idx_workflow_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流';

-- ============================================
-- workflow_node (工作流节点)
-- ============================================
CREATE TABLE workflow_node (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    workflow_id BIGINT       NOT NULL COMMENT '所属工作流 ID',
    node_key    VARCHAR(100) NOT NULL COMMENT '节点唯一标识',
    type        VARCHAR(50)  NOT NULL COMMENT '节点类型',
    name        VARCHAR(100) NOT NULL DEFAULT '' COMMENT '节点名称',
    config      JSON         COMMENT '节点配置 JSON',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at  DATETIME     NOT NULL COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL COMMENT '更新时间',
    INDEX idx_workflow_node_workflow_id (workflow_id),
    INDEX idx_workflow_node_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流节点';

-- ============================================
-- workflow_edge (工作流连线)
-- ============================================
CREATE TABLE workflow_edge (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    workflow_id     BIGINT       NOT NULL COMMENT '所属工作流 ID',
    source_node_key VARCHAR(100) NOT NULL COMMENT '源节点 key',
    target_node_key VARCHAR(100) NOT NULL COMMENT '目标节点 key',
    condition_expr  VARCHAR(500) DEFAULT NULL COMMENT '条件表达式',
    deleted         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at      DATETIME     NOT NULL COMMENT '创建时间',
    updated_at      DATETIME     NOT NULL COMMENT '更新时间',
    INDEX idx_workflow_edge_workflow_id (workflow_id),
    INDEX idx_workflow_edge_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流连线';

-- ============================================
-- workflow_run (工作流执行记录)
-- ============================================
CREATE TABLE workflow_run (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    workflow_id BIGINT       NOT NULL COMMENT '所属工作流 ID',
    status      VARCHAR(20) NOT NULL DEFAULT 'RUNNING' COMMENT '状态: RUNNING / SUCCESS / FAILED',
    input       JSON COMMENT '输入参数 JSON',
    output      JSON COMMENT '输出结果 JSON',
    error       VARCHAR(500) COMMENT '错误信息',
    elapsed_ms  INT COMMENT '执行耗时 ms',
    finished_at DATETIME COMMENT '完成时间',
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at  DATETIME     NOT NULL COMMENT '创建时间',
    updated_at  DATETIME     NOT NULL COMMENT '更新时间',
    INDEX idx_workflow_run_workflow_id (workflow_id),
    INDEX idx_workflow_run_deleted (deleted),
    INDEX idx_workflow_run_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流执行记录';

-- ============================================
-- workflow_node_run (工作流节点执行记录)
-- ============================================
CREATE TABLE workflow_node_run (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    workflow_run_id BIGINT       NOT NULL COMMENT '所属工作流执行 ID',
    node_key        VARCHAR(100) NOT NULL COMMENT '节点 key',
    node_type       VARCHAR(50)  NOT NULL COMMENT '节点类型',
    status          VARCHAR(20) NOT NULL DEFAULT 'RUNNING' COMMENT '状态: RUNNING / SUCCESS / FAILED',
    outputs         JSON COMMENT '节点输出 JSON',
    error           VARCHAR(500) COMMENT '错误信息',
    elapsed_ms      INT COMMENT '执行耗时 ms',
    finished_at     DATETIME COMMENT '完成时间',
    deleted         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除: 0=正常 1=删除',
    created_at      DATETIME     NOT NULL COMMENT '创建时间',
    updated_at      DATETIME     NOT NULL COMMENT '更新时间',
    INDEX idx_workflow_node_run_workflow_run_id (workflow_run_id),
    INDEX idx_workflow_node_run_deleted (deleted),
    INDEX idx_workflow_node_run_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作流节点执行记录';
