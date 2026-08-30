package com.starry.common.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * 数据源配置：
 * - MySQL（主数据库）：业务表（chat_session、agent 等），MyBatis-Plus 使用
 * - PostgreSQL（pgvector）：向量检索，只有知识库相关查询才会用到
 */
@Configuration
public class PgVectorConfig {

    /**
     * MySQL 主数据源（@Primary 确保 MyBatis-Plus 默认使用这个）。
     * 使用 spring.datasource.hikari.* 配置（与 HikariCP 属性名一致）。
     */
    @Bean
    @Primary
    @ConfigurationProperties(prefix = "spring.datasource.hikari")
    public DataSource mysqlDataSource() {
        return new HikariDataSource();
    }

    /**
     * PostgreSQL（pgvector）数据源。
     * 只有知识库的向量检索才会注入此 DataSource。
     */
    @Bean("dataSource-pg")
    @ConfigurationProperties(prefix = "spring.pg")
    public DataSource pgDataSource() {
        return new HikariDataSource();
    }

    @Bean("pgJdbcTemplate")
    public JdbcTemplate pgJdbcTemplate(@Qualifier("dataSource-pg") DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }
}
