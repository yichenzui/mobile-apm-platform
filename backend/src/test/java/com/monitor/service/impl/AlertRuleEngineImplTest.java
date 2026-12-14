package com.monitor.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.monitor.dto.MetricDataDTO;
import com.monitor.entity.AlertInstance;
import com.monitor.entity.AlertRule;
import com.monitor.service.AlertService;

/**
 * 告警规则引擎单元测试（覆盖阈值规则判定与告警实例创建）
 */
class AlertRuleEngineImplTest {

    private AlertService alertService;
    private AlertRuleEngineImpl engine;

    @BeforeEach
    void setUp() {
        alertService = mock(AlertService.class);
        engine = new AlertRuleEngineImpl(new ObjectMapper(), alertService);
        engine.initEvaluators();
    }

    private AlertRule thresholdRule(String operator, double threshold, int enabled) {
        AlertRule rule = new AlertRule();
        rule.setId(1L);
        rule.setAppKey("test-app");
        rule.setName("崩溃率阈值");
        rule.setRuleName("崩溃率阈值");
        rule.setRuleType(AlertRule.RuleType.THRESHOLD);
        rule.setMetric("CRASH_RATE");
        rule.setSeverity("HIGH");
        rule.setEnabled(enabled);
        rule.setConditionConfig("{\"operator\":\"" + operator + "\",\"threshold\":" + threshold + "}");
        return rule;
    }

    private MetricDataDTO metric(Number value) {
        MetricDataDTO dto = new MetricDataDTO();
        dto.setAppKey("test-app");
        dto.setMetric("CRASH_RATE");
        dto.setValue(value);
        dto.setTimestamp(LocalDateTime.of(2026, 1, 1, 10, 0));
        return dto;
    }

    @Test
    @DisplayName("大于阈值：0.45 > 0.3 命中")
    void greaterThanThresholdTriggers() {
        assertTrue(engine.evaluateRule(thresholdRule("gt", 0.3, 1), metric(0.45)));
    }

    @Test
    @DisplayName("未超过阈值：0.1 不命中")
    void belowThresholdDoesNotTrigger() {
        assertFalse(engine.evaluateRule(thresholdRule("gt", 0.3, 1), metric(0.1)));
    }

    @Test
    @DisplayName("边界值：gte 时 0.3 >= 0.3 命中，gt 时不命中")
    void boundaryValue() {
        assertTrue(engine.evaluateRule(thresholdRule("gte", 0.3, 1), metric(0.3)));
        assertFalse(engine.evaluateRule(thresholdRule("gt", 0.3, 1), metric(0.3)));
    }

    @Test
    @DisplayName("规则被禁用时一律不命中")
    void disabledRuleNeverTriggers() {
        assertFalse(engine.evaluateRule(thresholdRule("gt", 0.3, 0), metric(99)));
    }

    @Test
    @DisplayName("未注册评估器的规则类型（TREND）不命中且不抛异常")
    void unsupportedRuleTypeDoesNotTrigger() {
        AlertRule rule = thresholdRule("gt", 0.3, 1);
        rule.setRuleType(AlertRule.RuleType.TREND);

        assertFalse(engine.evaluateRule(rule, metric(99)));
    }

    @Test
    @DisplayName("规则或指标数据为空时安全返回 false")
    void nullArgumentsAreSafe() {
        assertFalse(engine.evaluateRule(null, metric(1)));
        assertFalse(engine.evaluateRule(thresholdRule("gt", 0.3, 1), null));
    }

    @Test
    @DisplayName("批量评估：命中规则生成 FIRING 告警实例并推送通知")
    void evaluateRulesCreatesAlertInstance() {
        List<AlertInstance> instances = engine.evaluateRules(
                Collections.singletonList(thresholdRule("gt", 0.3, 1)),
                Collections.singletonList(metric(0.45)));

        assertEquals(1, instances.size());
        AlertInstance instance = instances.get(0);
        assertEquals("test-app", instance.getAppKey());
        assertEquals(AlertInstance.AlertStatus.FIRING, instance.getStatus());
        assertEquals("0.3", instance.getThresholdValue());
        // 规则未配置通知渠道时应兜底为 email，避免通知静默失败
        assertEquals("[\"email\"]", instance.getNotifyChannels());
        verify(alertService, times(1)).sendAlertNotification(any(AlertInstance.class));
    }
}
