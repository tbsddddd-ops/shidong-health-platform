package com.gzgs.health.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.common.JsonUtils;
import com.gzgs.health.user.entity.CommunityPost;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.CommunityPostMapper;
import com.gzgs.health.user.mapper.UserMapper;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class CommunityService {
    private static final int POST_MAX_CHARS = 1000;
    private static final int COMMENT_MAX_CHARS = 500;
    private static final int USER_FEED_LIMIT = 50;
    private static final int ADMIN_FEED_LIMIT = 100;
    private static final int ADMIN_PAGE_MAX_SIZE = 50;
    private final CommunityPostMapper postMapper;
    private final UserMapper userMapper;
    private final WechatContentSecurityClient securityClient;

    public CommunityService(CommunityPostMapper postMapper, UserMapper userMapper) {
        this(postMapper, userMapper, null);
    }

    @Autowired
    public CommunityService(CommunityPostMapper postMapper, UserMapper userMapper,
                            WechatContentSecurityClient securityClient) {
        this.postMapper = postMapper;
        this.userMapper = userMapper;
        this.securityClient = securityClient;
    }

    public List<Map<String, Object>> listForUser(Long userId) {
        List<CommunityPost> posts = postMapper.selectList(new LambdaQueryWrapper<CommunityPost>()
                .and(wrapper -> wrapper.eq(CommunityPost::getStatus, "APPROVED")
                        .or().eq(CommunityPost::getUserId, userId))
                .orderByDesc(CommunityPost::getCreatedAt)
                .last("LIMIT " + USER_FEED_LIMIT));
        return toViews(posts, userId, false);
    }

    public List<Map<String, Object>> listForAdmin(String status) {
        LambdaQueryWrapper<CommunityPost> wrapper = adminQuery(status).last("LIMIT " + ADMIN_FEED_LIMIT);
        return toViews(postMapper.selectList(wrapper), null, true);
    }

    public Map<String, Object> listForAdminPage(String status, int page, int pageSize) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(ADMIN_PAGE_MAX_SIZE, pageSize));
        Page<CommunityPost> result = postMapper.selectPage(
                new Page<CommunityPost>(safePage, safeSize), adminQuery(status));
        Map<String, Object> response = new LinkedHashMap<String, Object>();
        response.put("records", toViews(result.getRecords(), null, true));
        response.put("total", result.getTotal());
        response.put("page", safePage);
        response.put("pageSize", safeSize);
        response.put("pages", result.getPages());
        return response;
    }

    @Transactional
    public CommunityPost create(Long userId, String content) {
        String text = requiredText(content, "动态内容", POST_MAX_CHARS);
        scanText(userId, text);
        CommunityPost post = new CommunityPost();
        post.setUserId(userId);
        post.setContent(text);
        post.setComments("[]");
        post.setStatus("PENDING");
        postMapper.insert(post);
        return post;
    }

    @Transactional
    public CommunityPost addComment(Long postId, Long userId, String content) {
        String text = requiredText(content, "评论内容", COMMENT_MAX_CHARS);
        scanText(userId, text);
        CommunityPost post = postMapper.selectById(postId);
        if (post == null || !"APPROVED".equals(post.getStatus())) {
            throw new BusinessException("动态不存在或尚未审核");
        }
        User user = userMapper.selectById(userId);
        List<Map<String, Object>> comments = JsonUtils.read(post.getComments(),
                new TypeReference<List<Map<String, Object>>>() { }, new ArrayList<Map<String, Object>>());
        Map<String, Object> comment = new LinkedHashMap<String, Object>();
        comment.put("id", UUID.randomUUID().toString());
        comment.put("userId", userId);
        comment.put("nickname", user == null ? "用户" : user.getNickname());
        comment.put("content", text);
        comment.put("createdAt", LocalDateTime.now().toString());
        comments.add(comment);
        post.setComments(JsonUtils.toJson(comments));
        postMapper.updateById(post);
        return post;
    }

    @Transactional
    public void delete(Long postId, Long userId, boolean admin) {
        CommunityPost post = postMapper.selectById(postId);
        if (post == null) throw new BusinessException(404, "动态不存在");
        if (!admin && !post.getUserId().equals(userId)) throw new BusinessException(403, "只能删除自己的动态");
        postMapper.deleteById(postId);
    }

    @Transactional
    public void audit(Long postId, String status, String remark) {
        String normalized = normalizeStatus(status);
        if (!"APPROVED".equals(normalized) && !"REJECTED".equals(normalized)) {
            throw new BusinessException("审核状态必须为APPROVED或REJECTED");
        }
        CommunityPost post = postMapper.selectById(postId);
        if (post == null) throw new BusinessException(404, "动态不存在");
        post.setStatus(normalized);
        post.setAuditRemark(remark == null ? null : remark.trim());
        postMapper.updateById(post);
    }

    private List<Map<String, Object>> toViews(List<CommunityPost> posts, Long currentUserId, boolean admin) {
        Set<Long> userIds = new LinkedHashSet<Long>();
        for (CommunityPost post : posts) userIds.add(post.getUserId());
        Map<Long, User> users = new HashMap<Long, User>();
        if (!userIds.isEmpty()) {
            for (User user : userMapper.selectBatchIds(userIds)) users.put(user.getId(), user);
        }
        List<Map<String, Object>> views = new ArrayList<Map<String, Object>>();
        for (CommunityPost post : posts) {
            User user = users.get(post.getUserId());
            Map<String, Object> view = new LinkedHashMap<String, Object>();
            view.put("id", post.getId());
            view.put("userId", post.getUserId());
            view.put("nickname", user == null ? "用户" : user.getNickname());
            view.put("content", post.getContent());
            view.put("comments", JsonUtils.read(post.getComments(),
                    new TypeReference<List<Map<String, Object>>>() { }, new ArrayList<Map<String, Object>>()));
            view.put("status", post.getStatus());
            view.put("auditRemark", post.getAuditRemark());
            view.put("createdAt", post.getCreatedAt());
            view.put("canDelete", admin || (currentUserId != null && currentUserId.equals(post.getUserId())));
            views.add(view);
        }
        return views;
    }

    private String requiredText(String value, String label, int maxChars) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) throw new BusinessException(label + "不能为空");
        if (text.length() > maxChars) throw new BusinessException(label + "不能超过" + maxChars + "字");
        return text;
    }

    private void scanText(Long userId, String text) {
        if (securityClient == null) return;
        User user = userMapper.selectById(userId);
        String openid = user == null ? null : user.getWechatOpenid();
        if (!securityClient.checkText(openid, text)) {
            throw new BusinessException("内容未通过安全检测，请修改后重试");
        }
    }

    private String normalizeStatus(String status) {
        return status == null ? "" : status.trim().toUpperCase();
    }

    private LambdaQueryWrapper<CommunityPost> adminQuery(String status) {
        LambdaQueryWrapper<CommunityPost> wrapper = new LambdaQueryWrapper<CommunityPost>()
                .orderByDesc(CommunityPost::getCreatedAt);
        if (status != null && !status.trim().isEmpty()) {
            wrapper.eq(CommunityPost::getStatus, normalizeStatus(status));
        }
        return wrapper;
    }
}
