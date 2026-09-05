package com.starry.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 健康检查接口。
 *
 * <p>返回固定格式 {"code":0,"data":"ok"}，被三类探针共用：
 * <ul>
 *   <li>本地部署：启动后 curl 确认服务起来了</li>
 *   <li>Docker：healthcheck 指令</li>
 *   <li>K8s：liveness / readiness 探针</li>
 * </ul>
 * 不依赖数据库等外部资源，Spring Boot 启动后即可访问。
 */
@RestController
@RequestMapping("/api/v1")
public class HealthController {

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("code", 0, "data", "ok");
    }
}