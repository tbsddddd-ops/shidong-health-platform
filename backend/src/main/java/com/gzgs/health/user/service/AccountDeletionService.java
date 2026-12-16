package com.gzgs.health.user.service;

import com.gzgs.health.common.BusinessException;
import com.gzgs.health.common.JsonUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;

@Service
public class AccountDeletionService {
    private final JdbcTemplate jdbcTemplate;

    public AccountDeletionService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public Map<String, Object> deleteAccount(Long userId) {
        List<Map<String, Object>> users = jdbcTemplate.queryForList(
                "SELECT email, role FROM sys_user WHERE id = ?", userId);
        if (users.isEmpty()) throw new BusinessException(404, "用户不存在");
        if ("ADMIN".equals(String.valueOf(users.get(0).get("role")))) {
            throw new BusinessException("管理员账号不能自助注销");
        }
        Object email = users.get(0).get("email");
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        int reports = jdbcTemplate.update(
                "DELETE FROM community_report WHERE reporter_id = ? OR post_id IN (SELECT id FROM community_post WHERE user_id = ?)",
                userId, userId);
        int comments = removeCommentsFromOtherPosts(userId);
        int posts = jdbcTemplate.update("DELETE FROM community_post WHERE user_id = ?", userId);
        int diet = jdbcTemplate.update("DELETE FROM diet_record WHERE user_id = ?", userId);
        int fitness = jdbcTemplate.update("DELETE FROM fitness_record WHERE user_id = ?", userId);
        int aiUsage = jdbcTemplate.update("DELETE FROM ai_usage WHERE user_id = ?", userId);
        int codes = email == null ? 0 : jdbcTemplate.update(
                "DELETE FROM email_verification_code WHERE email = ?", email);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
        result.put("posts", posts);
        result.put("dietRecords", diet);
        result.put("fitnessRecords", fitness);
        result.put("aiUsageRecords", aiUsage);
        result.put("emailCodes", codes);
        result.put("communityReports", reports);
        result.put("comments", comments);
        return result;
    }

    private int removeCommentsFromOtherPosts(Long userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, comments FROM community_post WHERE JSON_CONTAINS(comments, JSON_OBJECT('userId', ?))", userId);
        int removed = 0;
        for (Map<String, Object> row : rows) {
            List<Map<String, Object>> comments = JsonUtils.read(String.valueOf(row.get("comments")),
                    new TypeReference<List<Map<String, Object>>>() { }, new ArrayList<Map<String, Object>>());
            int before = comments.size();
            comments.removeIf(comment -> comment.get("userId") != null
                    && String.valueOf(comment.get("userId")).equals(String.valueOf(userId)));
            if (comments.size() != before) {
                removed += before - comments.size();
                jdbcTemplate.update("UPDATE community_post SET comments = ? WHERE id = ?",
                        JsonUtils.toJson(comments), row.get("id"));
            }
        }
        return removed;
    }
}
