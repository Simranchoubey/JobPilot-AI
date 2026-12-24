package com.jobpilot.jobs.api;

import com.jobpilot.auth.security.AuthUserPrincipal;
import com.jobpilot.common.error.AuthenticationFailedException;
import com.jobpilot.jobs.dto.JobDetailsResponse;
import com.jobpilot.jobs.dto.JobFilterOptionsResponse;
import com.jobpilot.jobs.dto.JobPageResponse;
import com.jobpilot.jobs.dto.JobSearchCriteria;
import com.jobpilot.jobs.dto.JobSummaryResponse;
import com.jobpilot.jobs.service.JobDiscoveryService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/jobs")
public class JobDiscoveryController {

    private final JobDiscoveryService service;

    public JobDiscoveryController(JobDiscoveryService service) {
        this.service = service;
    }

    @GetMapping
    public JobPageResponse search(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String company,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) String employmentType,
            @RequestParam(required = false) String workMode,
            @RequestParam(required = false) String experienceLevel,
            @RequestParam(required = false) List<String> skills,
            @RequestParam(required = false) BigDecimal minSalary,
            @RequestParam(required = false) BigDecimal maxSalary,
            @RequestParam(required = false) String salaryCurrency,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate postedAfter,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate postedBefore,
            @RequestParam(required = false) String source,
            @RequestParam(defaultValue = "ACTIVE") String status,
            @RequestParam(defaultValue = "recent") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.search(criteria(keyword, title, company, location, employmentType, workMode,
                experienceLevel, skills, minSalary, maxSalary, salaryCurrency, postedAfter, postedBefore,
                source, status, sort, page, size), requireUserId(principal));
    }

    @GetMapping("/filters")
    public JobFilterOptionsResponse filterOptions() {
        return service.filterOptions();
    }

    @GetMapping("/recent")
    public List<JobSummaryResponse> recent(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @RequestParam(defaultValue = "8") int limit) {
        return service.recent(limit, requireUserId(principal));
    }

    @GetMapping("/saved")
    public JobPageResponse saved(
            @AuthenticationPrincipal AuthUserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.savedJobs(page, size, requireUserId(principal));
    }

    @GetMapping("/{jobId}")
    public JobDetailsResponse details(
            @PathVariable UUID jobId,
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        return service.getDetails(jobId, requireUserId(principal));
    }

    @PutMapping("/{jobId}/saved")
    public ResponseEntity<Void> save(
            @PathVariable UUID jobId,
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        service.save(jobId, requireUserId(principal));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{jobId}/saved")
    public ResponseEntity<Void> unsave(
            @PathVariable UUID jobId,
            @AuthenticationPrincipal AuthUserPrincipal principal) {
        service.unsave(jobId, requireUserId(principal));
        return ResponseEntity.noContent().build();
    }

    private static JobSearchCriteria criteria(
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
        return new JobSearchCriteria(
                keyword, title, company, location, employmentType, workMode, experienceLevel,
                skills, minSalary, maxSalary, salaryCurrency, postedAfter, postedBefore,
                source, status, sort, page, size);
    }

    private static UUID requireUserId(AuthUserPrincipal principal) {
        if (principal == null) {
            throw new AuthenticationFailedException("Authentication is required.");
        }
        return principal.userId();
    }
}
