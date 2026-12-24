package com.jobpilot.recommendations;

import com.jobpilot.common.error.BadRequestException;
import com.jobpilot.jobs.dto.JobSummaryResponse;
import com.jobpilot.jobs.repository.JobDiscoveryRepository;
import com.jobpilot.jobs.repository.JobRecommendationRepository;
import com.jobpilot.jobs.repository.JobRecommendationRepository.CachePage;
import com.jobpilot.jobs.repository.JobRecommendationRepository.CacheState;
import com.jobpilot.jobs.repository.JobRecommendationRepository.CachedRecommendation;
import com.jobpilot.jobs.repository.JobRecommendationRepository.JobSignals;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecommendationService {

    private final JobRecommendationRepository recommendationRepository;
    private final JobDiscoveryRepository jobDiscoveryRepository;
    private final RecommendationScoringEngine scoringEngine;
    private final long cacheTtlSeconds;

    public RecommendationService(
            JobRecommendationRepository recommendationRepository,
            JobDiscoveryRepository jobDiscoveryRepository,
            RecommendationScoringEngine scoringEngine,
            @Value("${jobpilot.recommendations.cache-ttl-seconds:300}") long cacheTtlSeconds) {
        if (cacheTtlSeconds < 1) {
            throw new IllegalArgumentException("Recommendation cache TTL must be positive.");
        }
        this.recommendationRepository = recommendationRepository;
        this.jobDiscoveryRepository = jobDiscoveryRepository;
        this.scoringEngine = scoringEngine;
        this.cacheTtlSeconds = cacheTtlSeconds;
    }

    @Transactional
    public RecommendationPageResponse getRecommendations(UUID userId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequestException("Page must be non-negative and size must be between 1 and 100.");
        }

        CacheState state = recommendationRepository.lockCacheState(userId);
        long catalogRevision = recommendationRepository.catalogRevision();
        Instant now = Instant.now();
        boolean cacheIsFresh = state.catalogRevision() == catalogRevision
                && state.generatedAt().isAfter(now.minusSeconds(cacheTtlSeconds));
        if (!cacheIsFresh) {
            refreshCache(userId, catalogRevision, now);
        }

        CachePage cachedPage = recommendationRepository.cachedPage(userId, page, size);
        List<UUID> jobIds = cachedPage.entries().stream().map(CachedRecommendation::jobId).toList();
        Map<UUID, JobSummaryResponse> jobsById = new HashMap<>();
        jobDiscoveryRepository.findSummariesByIds(jobIds, userId)
                .forEach(job -> jobsById.put(job.id(), job));
        List<RecommendedJobResponse> content = cachedPage.entries().stream()
                .map(entry -> {
                    JobSummaryResponse job = jobsById.get(entry.jobId());
                    return job == null ? null : new RecommendedJobResponse(
                            job, entry.score(), entry.explanation(), entry.scoreBreakdown());
                })
                .filter(item -> item != null)
                .toList();
        int totalPages = cachedPage.totalElements() == 0
                ? 0
                : (int) Math.ceil((double) cachedPage.totalElements() / size);
        return new RecommendationPageResponse(
                content, page, size, cachedPage.totalElements(), totalPages, cachedPage.generatedAt());
    }

    private void refreshCache(UUID userId, long catalogRevision, Instant now) {
        RecommendationCandidateContext candidate = recommendationRepository.loadCandidateContext(userId);
        List<JobSummaryResponse> jobs = jobDiscoveryRepository.findAllActiveForRecommendations(userId);
        Map<UUID, JobSignals> signalsById = recommendationRepository.loadJobSignals(
                userId, jobs.stream().map(JobSummaryResponse::id).toList());
        List<RecommendationJob> candidates = jobs.stream()
                .map(job -> {
                    JobSignals signals = signalsById.get(job.id());
                    if (signals == null) {
                        throw new IllegalStateException("Recommendation signals are missing for job " + job.id());
                    }
                    return new RecommendationJob(
                            job,
                            signals.canonicalIdentifier(),
                            signals.contentFingerprint(),
                            signals.semanticScore(),
                            signals.durationMinMonths(),
                            signals.durationMaxMonths());
                })
                .toList();
        List<RankedRecommendation> ranked = scoringEngine.rank(candidate, candidates, now);
        recommendationRepository.replaceCache(userId, catalogRevision, ranked);
    }
}
