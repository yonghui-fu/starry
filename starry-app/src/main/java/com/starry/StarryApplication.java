package com.starry;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

/**
 * Starry 启动入口。
 * 组件扫描：@SpringBootApplication 默认扫描 com.starry 包及子包，覆盖所有业务模块。
 */
@SpringBootApplication
@EnableCaching
@MapperScan("com.starry.**.mapper")
public class StarryApplication {

    public static void main(String[] args) {
        SpringApplication.run(StarryApplication.class, args);
    }
}
