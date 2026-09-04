package com.starry.common.exception;

import lombok.Getter;

/**
 * 统一错误码。四位数字，按模块分段：
 * 1000-1999 通用，2000-2999 Provider，3000-3999 Agent，4000-4999 Chat，
 * 5000-5999 MCP，6000-6999 Workflow，7000-7999 Knowledge。
 * 各模块错误码按分段追加到本枚举。
 */
@Getter
public enum ErrorCode {

    // 通用（1000-1999）
    INTERNAL_ERROR(1000, "系统内部错误"),
    PARAM_ERROR(1001, "参数错误"),
    UNAUTHORIZED(1002, "未授权"),
    NOT_FOUND(1004, "资源不存在"),

    // LLM 调用异常（1901-1905）
    LLM_TIMEOUT(1901, "LLM 请求超时"),
    LLM_AUTH_FAILED(1902, "LLM 认证失败"),
    LLM_RATE_LIMITED(1903, "LLM 请求限流"),
    LLM_BUSINESS_ERROR(1904, "LLM 业务错误"),
    LLM_SYSTEM_ERROR(1905, "LLM 系统错误"),

    // Provider 模块错误码（2000-2999）
    PROVIDER_NOT_FOUND(2001, "提供商不存在"),
    PROVIDER_NAME_DUPLICATE(2002, "提供商名称已存在"),
    PROVIDER_TYPE_UNSUPPORTED(2003, "不支持的提供商类型"),
    PROVIDER_CONNECTION_FAILED(2004, "提供商连接失败"),
    MODEL_CONFIG_NOT_FOUND(2005, "模型配置不存在"),
    MODEL_CONFIG_NAME_DUPLICATE(2006, "模型名称已存在"),
    MODEL_CONFIG_MODEL_ID_DUPLICATE(2007, "模型 ID 已存在"),
    PROVIDER_NOT_ENABLED(2008, "提供商未启用"),

    // MCP 模块错误码（5000-5999）
    MCP_SERVER_NOT_FOUND(5001, "MCP Server 不存在"),
    MCP_SERVER_NAME_DUPLICATE(5002, "MCP Server 名称已存在"),
    MCP_SERVER_CONNECTION_FAILED(5003, "MCP Server 连接失败"),
    MCP_TOOL_CALL_FAILED(5004, "工具调用失败"),
    MCP_SERVER_BOUND_BY_AGENT(5005, "MCP Server 已被 Agent 绑定，无法删除"),
    MCP_SERVER_NOT_ENABLED(5006, "MCP Server 未启用"),
    MCP_TOOL_NOT_FOUND(5007, "工具不存在"),

    // Agent 模块错误码（3000-3999）
    AGENT_NOT_FOUND(3001, "Agent 不存在"),
    AGENT_NAME_DUPLICATE(3002, "Agent 名称已存在"),
    AGENT_MODEL_CONFIG_NOT_FOUND(3003, "绑定的模型配置不存在"),
    AGENT_TOOL_DUPLICATE(3004, "Agent 工具关联已存在"),
    AGENT_TOOL_LIMIT_EXCEEDED(3005, "Agent 绑定工具数超过上限"),

    // Chat 模块错误码（4000-4999）
    CHAT_SESSION_NOT_FOUND(4001, "会话不存在"),
    CHAT_MESSAGE_CONTENT_EMPTY(4003, "消息内容不能为空"),
    CHAT_LLM_CALL_FAILED(4004, "LLM 调用失败"),
    CHAT_STREAM_INTERRUPTED(4005, "流式响应被中断"),
    CHAT_CONTEXT_BUILD_FAILED(4006, "上下文构建失败"),

    // Workflow 模块错误码（6000-6999）
    WORKFLOW_NOT_FOUND(6001, "工作流不存在"),
    WORKFLOW_NAME_DUPLICATE(6002, "工作流名称已存在"),
    WORKFLOW_EXECUTION_FAILED(6003, "工作流执行失败"),
    WORKFLOW_CONDITION_NO_MATCH(6004, "条件分支未匹配到任何路径"),
    WORKFLOW_EMPTY_OUTPUT(6005, "工作流未产生有效输出"),

    // Knowledge 模块错误码（7000-7999）
    KNOWLEDGE_NOT_FOUND(7001, "知识库不存在"),
    KNOWLEDGE_NAME_DUPLICATE(7002, "知识库名称已存在"),
    KNOWLEDGE_DOCUMENT_NOT_FOUND(7003, "文档不存在");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
