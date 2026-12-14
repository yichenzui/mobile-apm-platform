package com.monitor.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * JwtUtil 单元测试（白盒：直接注入密钥与有效期，不依赖 Spring 上下文）
 */
class JwtUtilTest {

    /** HS256 要求密钥不少于 256 bit，这里使用 44 字节字符串 */
    private static final String SECRET = "mobile-apm-platform-unit-test-secret-key-2026";

    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", SECRET);
        ReflectionTestUtils.setField(jwtUtil, "expiration", 86_400_000L);
        ReflectionTestUtils.setField(jwtUtil, "refreshExpiration", 604_800_000L);
    }

    private Map<String, Object> claims() {
        Map<String, Object> claims = new HashMap<>();
        claims.put("username", "admin");
        claims.put("role", "ADMIN");
        return claims;
    }

    @Test
    @DisplayName("正常签发：能从访问令牌中解析出用户名并通过校验")
    void generateTokenThenParseUsername() {
        String token = jwtUtil.generateToken(claims());

        assertNotNull(token, "令牌不应为空");
        assertEquals("admin", jwtUtil.getUsernameFromToken(token));
        assertTrue(jwtUtil.validateToken(token));
    }

    @Test
    @DisplayName("正常签发：刷新令牌同样可解析且校验通过")
    void generateRefreshToken() {
        String refreshToken = jwtUtil.generateRefreshToken(claims());

        assertNotNull(refreshToken);
        assertEquals("admin", jwtUtil.getUsernameFromToken(refreshToken));
        assertTrue(jwtUtil.validateRefreshToken(refreshToken));
    }

    @Test
    @DisplayName("被篡改的令牌校验失败（签名不匹配）")
    void tamperedTokenIsInvalid() {
        String token = jwtUtil.generateToken(claims());
        String tampered = "x" + token.substring(1);

        assertFalse(jwtUtil.validateToken(tampered));
        assertFalse(jwtUtil.validateRefreshToken(tampered));
    }

    @Test
    @DisplayName("其他密钥签发的令牌校验失败（防止越权）")
    void tokenSignedByAnotherSecretIsInvalid() {
        JwtUtil other = new JwtUtil();
        ReflectionTestUtils.setField(other, "secret", "another-unit-test-secret-key-0123456789abcd");
        ReflectionTestUtils.setField(other, "expiration", 86_400_000L);

        String foreignToken = other.generateToken(claims());

        assertFalse(jwtUtil.validateToken(foreignToken));
    }

    @Test
    @DisplayName("非法字符串不会抛异常，直接判定为无效")
    void malformedTokenReturnsFalse() {
        assertFalse(jwtUtil.validateToken("not-a-jwt"));
        assertFalse(jwtUtil.validateToken(""));
    }
}
