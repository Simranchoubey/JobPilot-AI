package com.jobpilot.jobs.dto;

import java.util.List;

public record JobFilterOptionsResponse(
        List<String> employmentTypes,
        List<String> workModes,
        List<String> experienceLevels,
        List<String> currencies,
        List<String> locations,
        List<String> statuses,
        List<String> skills,
        List<SourceOption> sources) {

    public record SourceOption(String code, String name) {
    }
}
