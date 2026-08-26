package com.starry.common.log;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 日志相关配置，注册 RequestLogInterceptor。
 */
@Configuration
public class LogConfig implements WebMvcConfigurer {

    private final RequestLogInterceptor requestLogInterceptor;

    public LogConfig(RequestLogInterceptor requestLogInterceptor) {
        this.requestLogInterceptor = requestLogInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(requestLogInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns("/actuator/**");
    }
}