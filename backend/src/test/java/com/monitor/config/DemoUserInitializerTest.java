package com.monitor.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.monitor.entity.User;
import com.monitor.repository.UserRepository;

/**
 * 演示账号初始化：验证幂等性（已存在不重复创建）与失败不阻塞启动
 */
class DemoUserInitializerTest {

    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private DemoUserInitializer initializer;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        initializer = new DemoUserInitializer(passwordEncoder, userRepository);
    }

    @Test
    @DisplayName("账号不存在时创建普通用户 demo，密码加密且角色为 USER")
    void createsDemoUserWhenAbsent() {
        when(userRepository.findByUsername("demo")).thenReturn(null);

        initializer.run();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).insert(captor.capture());
        User saved = captor.getValue();

        assertEquals("demo", saved.getUsername());
        assertEquals("USER", saved.getRole());
        assertEquals(Integer.valueOf(1), saved.getStatus());
        assertEquals(Boolean.FALSE, saved.getDeleted());
        // 数据库中不能出现明文密码
        assertFalse("123456".equals(saved.getPassword()));
        assertTrue(passwordEncoder.matches("123456", saved.getPassword()));
    }

    @Test
    @DisplayName("账号已存在时不重复插入（幂等）")
    void skipsWhenUserExists() {
        User existing = new User();
        existing.setUsername("demo");
        when(userRepository.findByUsername("demo")).thenReturn(existing);

        initializer.run();

        verify(userRepository, never()).insert(any(User.class));
    }

    @Test
    @DisplayName("查询或插入异常时不阻塞应用启动")
    void swallowsException() {
        when(userRepository.findByUsername("demo")).thenThrow(new RuntimeException("table not ready"));

        assertDoesNotThrow(() -> initializer.run());
    }
}
