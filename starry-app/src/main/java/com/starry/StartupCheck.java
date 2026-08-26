package com.starry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import javax.sql.DataSource;

/**
 * 临时启动检查：验证 MySQL / Redis 连接。检查完成后删除。
 */
@Configuration
public class StartupCheck {

    private static final Logger log = LoggerFactory.getLogger(StartupCheck.class);

    @Bean
    CommandLineRunner infraCheck(DataSource dataSource, RedisConnectionFactory redisConnectionFactory) {
        return args -> {
            try (var conn = dataSource.getConnection()) {
                var meta = conn.getMetaData();
                log.info("[infra-check] MySQL 连接成功: {} {}", meta.getDatabaseProductName(), meta.getDatabaseProductVersion());
            }
            try (var redisConn = redisConnectionFactory.getConnection()) {
                log.info("[infra-check] Redis 连接成功: {}", redisConn.ping());
            }
        };
    }
}