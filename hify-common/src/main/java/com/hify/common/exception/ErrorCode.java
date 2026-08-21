package com.hify.common.exception;

import lombok.Getter;

/**
 * 统一错误码。四位数字，按模块分段：
 * 1000-1999 通用，2000-2999 Provider，3000-3999 Agent，4000-4999 Chat，
 * 5000-5999 MCP，6000-6999 Workflow，7000-7999 Knowledge。
 * 各模块错误码按分段追加到本枚举。
 */
@Getter
public enum ErrorCode {

    SYSTEM_ERROR(1000, "系统内部错误"),
    PARAM_ERROR(1001, "参数错误"),
    UNAUTHORIZED(1002, "未授权"),
    NOT_FOUND(1004, "资源不存在");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}