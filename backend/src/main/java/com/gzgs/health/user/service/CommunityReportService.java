package com.gzgs.health.user.service;

import com.gzgs.health.common.BusinessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class CommunityReportService {
    private final JdbcTemplate jdbcTemplate;

    public CommunityReportService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public void report(Long postId, Long reporterId, String reason) {
        List<Map<String, Object>> posts = jdbcTemplate.queryForList(
                "SELECT user_id, status FROM community_post WHERE id = ?", postId);
        if (posts.isEmpty() || !"APPROVED".equals(String.valueOf(posts.get(0).get("status")))) {
            throw new BusinessException("动态不存在或尚未公开展示");
        }
        if (((Number) posts.get(0).get("user_id")).longValue() == reporterId) {
            throw new BusinessException("不能举报自己的动态");
        }
        try {
            jdbcTemplate.update("INSERT INTO community_report(post_id, reporter_id, reason) VALUES (?, ?, ?)",
                    postId, reporterId, reason.trim());
        } catch (DuplicateKeyException exception) {
            throw new BusinessException("你已举报过这条动态");
        }
    }

    public List<Map<String, Object>> list(String status) {
        String normalized = status == null || status.trim().isEmpty() ? "" : status.trim().toUpperCase();
        String sql = "SELECT r.id, r.post_id AS postId, r.reporter_id AS reporterId, r.reason, r.status, "
                + "r.created_at AS createdAt, p.content, p.status AS postStatus, p.user_id AS authorId "
                + "FROM community_report r JOIN community_post p ON p.id = r.post_id "
                + (normalized.isEmpty() ? "" : "WHERE r.status = ? ")
                + "ORDER BY r.created_at DESC LIMIT 100";
        return normalized.isEmpty() ? jdbcTemplate.queryForList(sql) : jdbcTemplate.queryForList(sql, normalized);
    }

    @Transactional
    public void handle(Long reportId, String status, Long adminId) {
        int updated = jdbcTemplate.update(
                "UPDATE community_report SET status = ?, handled_by = ?, handled_at = NOW() WHERE id = ?",
                status.trim().toUpperCase(), adminId, reportId);
        if (updated == 0) throw new BusinessException(404, "举报记录不存在");
    }
}
