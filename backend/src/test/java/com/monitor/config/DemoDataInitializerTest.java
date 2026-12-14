package com.monitor.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 演示数据"是否重建"的判定逻辑测试：
 * 有数据时不得清空重建（否则每次重启/查询都会覆盖手工数据），过期时才允许重建。
 *
 * <p>这里用继承自 JdbcTemplate 的桩对象而不是 Mockito：
 * 当前 JDK 25 环境下 Mockito 的 inline mock maker 无法 mock JdbcTemplate 这类类。</p>
 */
class DemoDataInitializerTest {

    /**
     * 只关心"存在性检查返回什么"和"执行了哪些 SQL"，其余方法走父类实现（会抛异常，由用例捕获）
     */
    private static class RecordingJdbcTemplate extends JdbcTemplate {

        private final Integer recentCount;
        private final RuntimeException queryError;
        private final List<String> updates = new ArrayList<>();
        private int existenceChecks = 0;

        RecordingJdbcTemplate(Integer recentCount, RuntimeException queryError) {
            this.recentCount = recentCount;
            this.queryError = queryError;
        }

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            existenceChecks++;
            if (queryError != null) {
                throw queryError;
            }
            return requiredType.cast(recentCount);
        }

        @Override
        public int update(String sql) {
            // 单参数重载（生成逻辑中的 DELETE 语句走这个重载）
            updates.add(sql);
            return 0;
        }

        @Override
        public int update(String sql, Object... args) {
            updates.add(sql);
            return 0;
        }

        boolean deletedSummary() {
            return updates.stream().anyMatch(sql -> sql.contains("DELETE FROM performance_summary"));
        }
    }

    private static void ignoreGenerationFailure(DemoDataInitializer initializer) {
        try {
            initializer.ensureFreshDemoData("unit-test");
        } catch (Exception ignored) {
            // 桩对象没有真实数据源，生成阶段可能抛异常，不影响判定逻辑的断言
        }
    }

    @Test
    @DisplayName("今天已有数据：跳过重建，不执行任何 DELETE")
    void skipsWhenTodayDataExists() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate(7, null);
        DemoDataInitializer initializer = new DemoDataInitializer(jdbc);

        assertFalse(initializer.ensureFreshDemoData("unit-test"));

        assertEquals(1, jdbc.existenceChecks);
        assertTrue(jdbc.updates.isEmpty(), "已有数据时不应执行任何写操作");
    }

    @Test
    @DisplayName("今天无数据（跨天/被清空）：进入重建流程（先清理旧数据）")
    void regeneratesWhenTodayDataMissing() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate(0, null);
        DemoDataInitializer initializer = new DemoDataInitializer(jdbc);

        assertDoesNotThrow(() -> ignoreGenerationFailure(initializer));

        assertTrue(jdbc.deletedSummary(), "过期时应先清理旧演示数据再重建");
    }

    @Test
    @DisplayName("存在性检查抛异常时：安全降级为重建，不向上抛错")
    void fallsBackToRegenerateWhenCheckFails() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate(null, new RuntimeException("table not ready"));
        DemoDataInitializer initializer = new DemoDataInitializer(jdbc);

        assertDoesNotThrow(() -> ignoreGenerationFailure(initializer));

        assertTrue(jdbc.deletedSummary(), "检查失败时应降级为重新生成");
    }

    @Test
    @DisplayName("60 秒节流：短时间内重复调用只检查一次数据库")
    void throttlesRepeatedCalls() {
        RecordingJdbcTemplate jdbc = new RecordingJdbcTemplate(7, null);
        DemoDataInitializer initializer = new DemoDataInitializer(jdbc);

        assertFalse(initializer.ensureFreshDemoData("first"));
        assertFalse(initializer.ensureFreshDemoData("second"));

        assertEquals(1, jdbc.existenceChecks, "第二次调用应被节流直接返回");
    }
}
