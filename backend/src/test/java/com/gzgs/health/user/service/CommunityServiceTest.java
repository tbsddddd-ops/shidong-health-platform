package com.gzgs.health.user.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gzgs.health.common.BusinessException;
import com.gzgs.health.user.entity.CommunityPost;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.CommunityPostMapper;
import com.gzgs.health.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CommunityServiceTest {
    @Mock private CommunityPostMapper postMapper;
    @Mock private UserMapper userMapper;
    private CommunityService communityService;

    @BeforeEach
    void setUp() {
        communityService = new CommunityService(postMapper, userMapper);
    }

    @Test
    void shouldCreatePendingPostBeforeAudit() {
        CommunityPost post = communityService.create(7L, "今天完成了训练");
        assertEquals("PENDING", post.getStatus());
        assertEquals("[]", post.getComments());
        verify(postMapper).insert(post);
    }

    @Test
    void shouldStoreCommentAsJson() {
        CommunityPost post = new CommunityPost();
        post.setId(3L);
        post.setUserId(8L);
        post.setStatus("APPROVED");
        post.setComments("[]");
        User user = new User();
        user.setId(7L);
        user.setNickname("运动者");
        when(postMapper.selectById(3L)).thenReturn(post);
        when(userMapper.selectById(7L)).thenReturn(user);

        CommunityPost updated = communityService.addComment(3L, 7L, "继续保持");
        assertTrue(updated.getComments().contains("继续保持"));
        assertTrue(updated.getComments().trim().startsWith("["));
        verify(postMapper).updateById(post);
    }

    @Test
    void shouldRejectDeletingAnotherUsersPost() {
        CommunityPost post = new CommunityPost();
        post.setId(3L);
        post.setUserId(8L);
        when(postMapper.selectById(3L)).thenReturn(post);
        BusinessException exception = assertThrows(BusinessException.class,
                () -> communityService.delete(3L, 7L, false));
        assertEquals(403, exception.getCode());
    }

    @Test
    void shouldAuditPostAndBatchLoadNicknames() {
        CommunityPost post = new CommunityPost();
        post.setId(3L);
        post.setUserId(7L);
        post.setStatus("PENDING");
        post.setComments("[]");
        when(postMapper.selectById(3L)).thenReturn(post);
        communityService.audit(3L, "APPROVED", "内容合规");
        assertEquals("APPROVED", post.getStatus());
        assertEquals("内容合规", post.getAuditRemark());

        User user = new User();
        user.setId(7L);
        user.setNickname("运动者");
        when(postMapper.selectList(any(Wrapper.class))).thenReturn(Arrays.asList(post));
        when(userMapper.selectBatchIds(any())).thenReturn(Arrays.asList(user));
        List<Map<String, Object>> views = communityService.listForAdmin("APPROVED");
        assertEquals("运动者", views.get(0).get("nickname"));
        ArgumentCaptor<CommunityPost> captor = ArgumentCaptor.forClass(CommunityPost.class);
        verify(postMapper).updateById(captor.capture());
        assertEquals("APPROVED", captor.getValue().getStatus());
    }

    @Test
    void shouldReturnPaginatedAdminPosts() {
        CommunityPost post = new CommunityPost();
        post.setId(3L);
        post.setUserId(7L);
        post.setStatus("PENDING");
        post.setComments("[]");
        Page<CommunityPost> page = new Page<CommunityPost>(2, 50);
        page.setTotal(61L);
        page.setRecords(Arrays.asList(post));
        User user = new User();
        user.setId(7L);
        user.setNickname("运动者");
        when(postMapper.selectPage(any(Page.class), any(Wrapper.class))).thenReturn(page);
        when(userMapper.selectBatchIds(any())).thenReturn(Arrays.asList(user));

        Map<String, Object> result = communityService.listForAdminPage("PENDING", 2, 999);

        assertEquals(2, result.get("page"));
        assertEquals(50, result.get("pageSize"));
        assertEquals(61L, result.get("total"));
        assertEquals(1, ((List<?>) result.get("records")).size());
    }
}
