package com.jobpilot.jobs.service;

import com.jobpilot.common.error.BadRequestException;
import com.jobpilot.common.error.NotFoundException;
import com.jobpilot.jobs.dto.JobDetailsResponse;
import com.jobpilot.jobs.dto.JobFilterOptionsResponse;
import com.jobpilot.jobs.dto.JobPageResponse;
import com.jobpilot.jobs.dto.JobSearchCriteria;
import com.jobpilot.jobs.dto.JobSummaryResponse;
import com.jobpilot.jobs.dto.JobSkillRequirementResponse;
import com.jobpilot.jobs.repository.JobDiscoveryRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobDiscoveryService {

    private static final Set<String> EMPLOYMENT_TYPES = Set.of(
            "FULL_TIME", "PART_TIME", "INTERNSHIP", "CONTRACT", "FELLOWSHIP");
    private static final Set<String> WORK_MODES = Set.of("REMOTE", "HYBRID", "ONSITE");
    private static final Set<String> EXPERIENCE_LEVELS = Set.of("INTERN", "ENTRY", "MID", "SENIOR", "LEAD");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "EXPIRED", "CLOSED", "ALL");
    private static final Set<String> SORTS = Set.of(
            "recent", "oldest", "salary_asc", "salary_desc", "title_asc", "company_asc");

    private final JobDiscoveryRepository repository;

    public JobDiscoveryService(JobDiscoveryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public JobPageResponse search(JobSearchCriteria criteria, UUID userId) {
        return repository.search(validate(criteria), userId, false);
    }

    @Transactional(readOnly = true)
    public JobPageResponse savedJobs(int page, int size, UUID userId) {
        return repository.search(
                validate(JobSearchCriteria.savedDefaults(page, size)), userId, true);
    }

    @Transactional(readOnly = true)
    public List<JobSummaryResponse> recent(int limit, UUID userId) {
        if (limit < 1 || limit > 50) {
            throw new BadRequestException("Recent job limit must be between 1 and 50.");
        }
        return repository.recent(userId, limit);
    }

    @Transactional(readOnly = true)
    public JobDetailsResponse getDetails(UUID jobId, UUID userId) {
        JobDetailsResponse details = repository.findDetails(jobId, userId);
        if (details == null) {
            throw new NotFoundException("Job listing not found.");
        }
        return details;
    }

    @Transactional(readOnly = true)
    public List<JobSkillRequirementResponse> getSkillRequirements(UUID jobId) {
        if (!repository.exists(jobId)) {
            throw new NotFoundException("Job listing not found.");
        }
        return repository.findSkillRequirements(jobId);
    }

    @Transactional(readOnly = true)
    public String getEligibilityRequirements(UUID jobId) {
        if (!repository.exists(jobId)) {
            throw new NotFoundException("Job listing not found.");
        }
        return repository.findEligibilityRequirements(jobId);
    }

    @Transactional(readOnly = true)
    public JobFilterOptionsResponse filterOptions() {
        return repository.filterOptions();
    }

    @Transactional
    public void save(UUID jobId, UUID userId) {
        ensureJobExists(jobId);
        repository.save(userId, jobId);
    }

    @Transactional
    public void unsave(UUID jobId, UUID userId) {
        repository.unsave(userId, jobId);
    }

    private void ensureJobExists(UUID jobId) {
        if (!repository.exists(jobId)) {
            throw new NotFoundException("Job listing not found.");
        }
    }

    private static JobSearchCriteria validate(JobSearchCriteria criteria) {
        if (criteria.page() < 0 || criteria.size() < 1 || criteria.size() > 100) {
            throw new BadRequestException("Page must be non-negative and size must be between 1 and 100.");
        }
        String status = normalizeEnum(criteria.status(), "ACTIVE");
        String requestedSort = cleanText(criteria.sort());
        String sort = requestedSort == null ? "recent" : requestedSort.toLowerCase(Locale.ROOT);
        if (!STATUSES.contains(status)) {
            throw new BadRequestException("Unsupported job status filter.");
        }
        if (!SORTS.contains(sort)) {
            throw new BadRequestException("Unsupported job sort option.");
        }

        BigDecimal minSalary = criteria.minSalary();
        BigDecimal maxSalary = criteria.maxSalary();
        if ((minSalary != null && minSalary.signum() < 0)
                || (maxSalary != null && maxSalary.signum() < 0)
                || (minSalary != null && maxSalary != null && maxSalary.compareTo(minSalary) < 0)) {
            throw new BadRequestException("Salary filters must be non-negative and minimum cannot exceed maximum.");
        }
        if (criteria.postedAfter() != null && criteria.postedBefore() != null
                && criteria.postedAfter().isAfter(criteria.postedBefore())) {
            throw new BadRequestException("Posting date start cannot be after its end.");
        }

        String employmentType = normalizeEnum(criteria.employmentType(), null);
        String workMode = normalizeEnum(criteria.workMode(), null);
        String experienceLevel = normalizeEnum(criteria.experienceLevel(), null);
        validateEnum(employmentType, EMPLOYMENT_TYPES, "employment type");
        validateEnum(workMode, WORK_MODES, "work mode");
        validateEnum(experienceLevel, EXPERIENCE_LEVELS, "experience level");
        List<String> skills = criteria.skills() == null
                ? List.of()
                : criteria.skills().stream()
                        .map(JobDiscoveryService::cleanText)
                        .filter(value -> value != null)
                        .map(value -> value.toLowerCase(Locale.ROOT))
                        .distinct()
                        .limit(20)
                        .toList();
        if (criteria.skills() != null && criteria.skills().size() > 20) {
            throw new BadRequestException("At most 20 skills can be selected.");
        }
        String currency = normalizeEnum(criteria.salaryCurrency(), null);
        if (currency != null && !currency.matches("[A-Z]{3}")) {
            throw new BadRequestException("Salary currency must be a three-letter code.");
        }

        return new JobSearchCriteria(
                cleanText(criteria.keyword()),
                cleanText(criteria.title()),
                cleanText(criteria.company()),
                cleanText(criteria.location()),
                employmentType,
                workMode,
                experienceLevel,
                skills,
                minSalary,
                maxSalary,
                currency,
                criteria.postedAfter(),
                criteria.postedBefore(),
                cleanText(criteria.source()),
                status,
                sort,
                criteria.page(),
                criteria.size());
    }

    private static String normalizeEnum(String value, String defaultValue) {
        String cleaned = cleanText(value);
        return cleaned == null ? defaultValue : cleaned.toUpperCase(Locale.ROOT);
    }

    private static String cleanText(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    private static void validateEnum(String value, Set<String> allowed, String label) {
        if (value != null && !allowed.contains(value)) {
            throw new BadRequestException("Unsupported " + label + " filter.");
        }
    }
}
