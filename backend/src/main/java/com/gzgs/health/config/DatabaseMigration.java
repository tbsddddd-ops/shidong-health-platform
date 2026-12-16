package com.gzgs.health.config;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;

/** 对已有自托管数据库做幂等增量迁移；新库由 schema.sql 直接创建。 */
@Component
public class DatabaseMigration {
    private final JdbcTemplate jdbcTemplate;

    public DatabaseMigration(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void migrate() {
        ensureColumn("sys_user", "email", "VARCHAR(120) NULL");
        ensureColumn("sys_user", "wechat_openid", "VARCHAR(64) NULL");
        ensureColumn("sys_user", "wechat_unionid", "VARCHAR(64) NULL");
        ensureColumn("sys_user", "token_version", "INT NOT NULL DEFAULT 0");
        ensureIndex("sys_user", "uk_user_email", "UNIQUE KEY uk_user_email (email)");
        ensureIndex("sys_user", "uk_user_wechat_openid", "UNIQUE KEY uk_user_wechat_openid (wechat_openid)");
    }

    private void ensureColumn(String table, String column, String definition) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?",
                Integer.class, table, column);
        if (count == null || count == 0) {
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
    }

    private void ensureIndex(String table, String index, String definition) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.STATISTICS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ?",
                Integer.class, table, index);
        if (count == null || count == 0) {
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD " + definition);
        }
    }
}
