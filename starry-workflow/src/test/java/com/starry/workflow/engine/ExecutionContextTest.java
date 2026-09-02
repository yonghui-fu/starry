package com.starry.workflow.engine;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ExecutionContext 单元测试
 */
class ExecutionContextTest {

    @Test
    void testBasicSetAndGet() {
        ExecutionContext ctx = new ExecutionContext(1L, "用户消息");

        ctx.set("classify", "intent", "售后");

        assertEquals("售后", ctx.get("classify", "intent"));
    }

    @Test
    void testResolve() {
        ExecutionContext ctx = new ExecutionContext(1L, "用户消息");

        ctx.set("classify", "intent", "售后");

        String result = ctx.resolve("你好，{{classify.intent}}客服为您服务");

        assertEquals("你好，售后客服为您服务", result);
    }

    @Test
    void testUserMessagePreWrite() {
        ExecutionContext ctx = new ExecutionContext(1L, "我要退货");

        assertEquals("我要退货", ctx.get("start", "userMessage"));

        String result = ctx.resolve("用户说：{{start.userMessage}}");
        assertEquals("用户说：我要退货", result);
    }

    @Test
    void testResolveWithMissingVariable() {
        ExecutionContext ctx = new ExecutionContext(1L, "消息");

        String result = ctx.resolve("你好，{{unknown.node}}世界");

        assertEquals("你好，{{unknown.node}}世界", result);
    }

    @Test
    void testSnapshot() {
        ExecutionContext ctx = new ExecutionContext(1L, "消息");
        ctx.set("node1", "var1", "value1");

        Map<String, Object> snap = ctx.snapshot();

        assertEquals("消息", snap.get("start.userMessage"));
        assertEquals("value1", snap.get("node1.var1"));

        assertThrows(UnsupportedOperationException.class, () -> {
            snap.put("new", "value");
        });
    }

    @Test
    void testMultipleVariables() {
        ExecutionContext ctx = new ExecutionContext(1L, "原始消息");

        ctx.set("classify", "intent", "售后");
        ctx.set("classify", "category", "退货");
        ctx.set("llm", "response", "正在为您处理");

        String result = ctx.resolve("意图：{{classify.intent}}，类别：{{classify.category}}，回复：{{llm.response}}");

        assertEquals("意图：售后，类别：退货，回复：正在为您处理", result);
    }
}
