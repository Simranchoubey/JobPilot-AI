package com.jobpilot.jobs.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record JobSearchCriteria(
        String keyword,
        String title,
        String company,
        String location,
        String employmentType,
        String workMode,
        String experienceLevel,
        List<String> skills,
        BigDecimal minSalary,
        BigDecimal maxSalary,
        String salaryCurrency,
        LocalDate postedAfter,
        LocalDate postedBefore,
        String source,
        String status,
        String sort,
        int page,
        int size) {

    public static JobSearchCriteria recentDefaults(int page, int size) {
        return new JobSearchCriteria(
                null, null, null, null, null, null, null, List.of(),
                null, null, null, null, null, null, "ACTIVE", "recent", page, size);
    }

    public static JobSearchCriteria savedDefaults(int page, int size) {
        return new JobSearchCriteria(
                null, null, null, null, null, null, null, List.of(),
                null, null, null, null, null, null, "ALL", "recent", page, size);
    }
}
