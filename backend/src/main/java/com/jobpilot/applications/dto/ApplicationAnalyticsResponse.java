package com.jobpilot.applications.dto;

import com.jobpilot.applications.domain.ApplicationStatus;
import java.math.BigDecimal;
import java.util.Map;

public record ApplicationAnalyticsResponse(
        long total,
        long active,
        long interview,
        long offers,
        long rejections,
        BigDecimal offerRate,
        Map<ApplicationStatus, Long> byStatus) {
}
