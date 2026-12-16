package com.gzgs.health.config;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.gzgs.health.user.entity.User;
import com.gzgs.health.user.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BootstrapDataInitializerTest {
    @Mock private UserMapper userMapper;
    @Mock private PasswordEncoder passwordEncoder;

    @Test
    void shouldRequireInitialPasswordWhenAdminDoesNotExist() {
        when(userMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        BootstrapDataInitializer initializer = new BootstrapDataInitializer(userMapper, passwordEncoder, "short");
        assertThrows(IllegalStateException.class, initializer::run);
        verify(userMapper, never()).insert(any(User.class));
    }

    @Test
    void shouldCreateAdminWithConfiguredPassword() {
        when(userMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        when(passwordEncoder.encode("Strong-Admin@2026")).thenReturn("encoded-admin");
        BootstrapDataInitializer initializer = new BootstrapDataInitializer(userMapper, passwordEncoder,
                "Strong-Admin@2026");

        initializer.run();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(captor.capture());
        assertEquals("admin", captor.getValue().getUsername());
        assertEquals("ADMIN", captor.getValue().getRole());
        assertEquals("encoded-admin", captor.getValue().getPassword());
    }
}
