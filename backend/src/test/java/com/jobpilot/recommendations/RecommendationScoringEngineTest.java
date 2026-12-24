package com.jobpilot.recommendations;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobpilot.jobs.dto.JobSummaryResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecommendationScoringEngineTest {

    private static final Instant NOW = Instant.parse("2026-12-24T00:00:00Z");
    private final RecommendationScoringEngine engine = new RecommendationScoringEngine();

    @Test
    void ranksUsingAvailableSignalsAndExplainsComponentScores() {
        RecommendationCandidateContext candidate = candidate();
        RecommendationJob strong = job("1", "Backend Engineer", "Java", "PostgreSQL", 90, 1, 2);
        RecommendationJob partial = job("2", "Backend Developer", "Java", null, 70, 2, 1);

        List<RankedRecommendation> ranked = engine.rank(candidate, List.of(partial, strong), NOW);

        assertThat(ranked).extracting(RankedRecommendation::jobId)
                .containsExactly(strong.job().id(), partial.job().id());
        assertThat(ranked.getFirst().score()).isBetween(new BigDecimal("90.00"), new BigDecimal("100.00"));
        assertThat(ranked.getFirst().explanation()).contains("Matches 2 of 2 listed job skills");
        assertThat(ranked.getFirst().scoreBreakdown())
                .extracting(RecommendationScoreComponent::code)
                .contains("semantic", "role", "location", "employment", "work_mode", "experience", "freshness");
        assertThat(ranked.getFirst().scoreBreakdown().stream()
                .map(RecommendationScoreComponent::weight)
                .reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("1.000000");
    }

    @Test
    void excludesPreviouslyAppliedAndExcludedCompanyJobsAndCollapsesDuplicateFingerprints() {
        RecommendationJob applied = job("1", "Backend Engineer", "Java", null, 90, 1, 1);
        RecommendationJob excluded = job("2", "Backend Engineer", "Java", null, 90, 1, 1, "Excluded Corp");
        RecommendationJob canonical = withCanonicalIdentifier(
                job("3", "Backend Engineer", "Java", null, 90, 1, 1), "canonical-posting");
        RecommendationJob fingerprintDuplicate = new RecommendationJob(
                job("4", "Backend Engineer", "Java", null, 90, 1, 1).job(),
                null,
                canonical.contentFingerprint(), BigDecimal.valueOf(90), null, null);
        RecommendationJob canonicalDuplicate = new RecommendationJob(
                job("5", "Backend Engineer", "Java", null, 90, 1, 1).job(),
                "canonical-posting",
                "different-fingerprint", BigDecimal.valueOf(90), null, null);
        RecommendationCandidateContext filteredCandidate = new RecommendationCandidateContext(
                Set.of("java"), BigDecimal.ONE, List.of("Backend Engineer"), List.of(),
                List.of("FULL_TIME"), List.of(), List.of("Excluded Corp"), false,
                null, null, List.of(), Set.of(applied.job().id()));

        List<RankedRecommendation> ranked = engine.rank(
                filteredCandidate,
                List.of(applied, excluded, canonical, fingerprintDuplicate, canonicalDuplicate),
                NOW);

        assertThat(ranked).extracting(RankedRecommendation::jobId)
                .containsExactly(canonical.job().id());
    }

    @Test
    void scoresInternshipDurationAgainstCandidateAvailabilityAndDoesNotInventMissingData() {
        RecommendationCandidateContext available = new RecommendationCandidateContext(
                Set.of("java"), BigDecimal.ZERO, List.of(), List.of(), List.of("INTERNSHIP"),
                List.of(), List.of(), false, 3, 6, List.of(), Set.of());
        RecommendationJob matching = withDuration(
                job("1", "Backend Intern", "Java", null, null, 3, 6), 3, 6);
        RecommendationJob conflicting = withDuration(
                job("2", "Backend Intern", "Java", null, null, 9, 12), 9, 12);
        RecommendationJob unknown = withDuration(
                job("3", "Backend Intern", "Java", null, null, null, null), null, null);

        List<RankedRecommendation> ranked = engine.rank(available, List.of(matching, conflicting, unknown), NOW);

        assertThat(component(find(ranked, matching), "internship_duration").score())
                .isEqualByComparingTo("100.00");
        assertThat(ranked).noneMatch(item -> item.jobId().equals(conflicting.job().id()));
        assertThat(find(ranked, unknown).scoreBreakdown())
                .noneMatch(item -> item.code().equals("internship_duration"));
    }

    @Test
    void usesOnlyPersistedSavedJobSignalsForSavedHistoryAffinity() {
        RecommendationCandidateContext candidate = new RecommendationCandidateContext(
                Set.of("java", "postgresql"), BigDecimal.ONE, List.of(), List.of(),
                List.of(), List.of(), List.of(), false, null, null,
                List.of(new RecommendationCandidateContext.SavedJobProfile(
                        "Backend Engineer", Set.of("java", "postgresql"))),
                Set.of());
        RecommendationJob similar = job("1", "Backend Engineer", "Java", "PostgreSQL", null, 1, 1);
        RecommendationJob different = job("2", "Product Designer", "Figma", null, null, 1, 1);

        List<RankedRecommendation> ranked = engine.rank(candidate, List.of(similar, different), NOW);

        assertThat(component(find(ranked, similar), "saved_history").score()).isEqualByComparingTo("100.00");
        assertThat(component(find(ranked, different), "saved_history").score()).isEqualByComparingTo("0.00");
    }

    @Test
    void evaluatesPrecisionAtKAndNdcgAtKOnManuallyLabeledRelevanceData() {
        RecommendationCandidateContext candidate = candidate();
        List<LabeledJob> dataset = List.of(
                new LabeledJob(job("1", "Backend Engineer", "Java", "PostgreSQL", 90, 1, 1), 3),
                new LabeledJob(job("2", "Backend Developer", "Java", null, 80, 1, 2), 3),
                new LabeledJob(job("3", "Backend Engineer", "Java", "PostgreSQL", 82, 1, 0), 2),
                new LabeledJob(job("4", "Backend Engineer", "Java", "PostgreSQL", 70, 5, 1), 1));

        List<RankedRecommendation> ranked = engine.rank(
                candidate, dataset.stream().map(LabeledJob::job).toList(), NOW);
        List<Integer> relevance = ranked.stream()
                .map(result -> dataset.stream()
                        .filter(labeled -> labeled.job().job().id().equals(result.jobId()))
                        .findFirst()
                        .orElseThrow()
                        .relevance())
                .toList();

        assertThat(precisionAtK(relevance, 3)).isEqualTo(2.0 / 3.0);
        assertThat(ndcgAtK(relevance, 3)).isCloseTo(0.95945, org.assertj.core.data.Offset.offset(0.00001));
    }

    private static RecommendationCandidateContext candidate() {
        return new RecommendationCandidateContext(
                Set.of("java", "postgresql"),
                BigDecimal.valueOf(2),
                List.of("Backend Engineer"),
                List.of("Remote, India"),
                List.of("FULL_TIME"),
                List.of("REMOTE"),
                List.of(),
                false,
                null,
                null,
                List.of(),
                Set.of());
    }

    private static RecommendationJob job(
            String id,
            String title,
            String firstSkill,
            String secondSkill,
            Integer semanticScore,
            Integer minimumExperience,
            Integer postedDaysAgo) {
        UUID jobId = UUID.fromString("00000000-0000-4000-8000-" + String.format("%012d", Integer.parseInt(id)));
        List<String> skills = new ArrayList<>();
        if (firstSkill != null) {
            skills.add(firstSkill);
        }
        if (secondSkill != null) {
            skills.add(secondSkill);
        }
        JobSummaryResponse summary = new JobSummaryResponse(
                jobId,
                title,
                "Example Company",
                "Remote, India",
                "REMOTE",
                "FULL_TIME",
                "MID",
                minimumExperience == null ? null : BigDecimal.valueOf(minimumExperience),
                minimumExperience == null ? null : BigDecimal.valueOf(minimumExperience + 2),
                null,
                null,
                null,
                null,
                "A role description for recommendation tests.",
                "ACTIVE",
                NOW.minusSeconds(86_400L * (postedDaysAgo == null ? 0 : postedDaysAgo)),
                NOW.minusSeconds(86_400L * (postedDaysAgo == null ? 0 : postedDaysAgo)),
                NOW,
                "Test source",
                "https://example.test/jobs/" + id,
                1,
                false,
                skills);
        return new RecommendationJob(
                summary,
                null,
                "fingerprint-" + id,
                semanticScore == null ? null : BigDecimal.valueOf(semanticScore),
                null,
                null);
    }

    private static RecommendationJob job(
            String id,
            String title,
            String firstSkill,
            String secondSkill,
            Integer semanticScore,
            Integer minimumExperience,
            Integer postedDaysAgo,
            String company) {
        RecommendationJob recommendationJob = job(
                id, title, firstSkill, secondSkill, semanticScore, minimumExperience, postedDaysAgo);
        JobSummaryResponse previous = recommendationJob.job();
        JobSummaryResponse changed = new JobSummaryResponse(
                previous.id(), previous.title(), company, previous.location(), previous.workMode(),
                previous.employmentType(), previous.experienceLevel(), previous.minExperienceYears(),
                previous.maxExperienceYears(), previous.salaryMin(), previous.salaryMax(),
                previous.salaryCurrency(), previous.salaryPeriod(), previous.description(), previous.status(),
                previous.postedAt(), previous.firstSeenAt(), previous.lastSeenAt(), previous.sourceName(),
                previous.applicationUrl(), previous.sourceCount(), previous.saved(), previous.skills());
        return new RecommendationJob(
                changed, recommendationJob.canonicalIdentifier(), recommendationJob.contentFingerprint(),
                recommendationJob.semanticScore(),
                recommendationJob.durationMinMonths(), recommendationJob.durationMaxMonths());
    }

    private static RecommendationJob withDuration(RecommendationJob job, Integer min, Integer max) {
        JobSummaryResponse previous = job.job();
        JobSummaryResponse internship = new JobSummaryResponse(
                previous.id(), previous.title(), previous.companyName(), previous.location(),
                previous.workMode(), "INTERNSHIP", "INTERN", previous.minExperienceYears(),
                previous.maxExperienceYears(), previous.salaryMin(), previous.salaryMax(),
                previous.salaryCurrency(), previous.salaryPeriod(), previous.description(),
                previous.status(), previous.postedAt(), previous.firstSeenAt(), previous.lastSeenAt(),
                previous.sourceName(), previous.applicationUrl(), previous.sourceCount(),
                previous.saved(), previous.skills());
        return new RecommendationJob(
                internship, job.canonicalIdentifier(), job.contentFingerprint(),
                job.semanticScore(), min, max);
    }

    private static RecommendationJob withCanonicalIdentifier(RecommendationJob job, String identifier) {
        return new RecommendationJob(
                job.job(), identifier, job.contentFingerprint(), job.semanticScore(),
                job.durationMinMonths(), job.durationMaxMonths());
    }

    private static RankedRecommendation find(List<RankedRecommendation> ranked, RecommendationJob job) {
        return ranked.stream()
                .filter(item -> item.jobId().equals(job.job().id()))
                .findFirst()
                .orElseThrow();
    }

    private static RecommendationScoreComponent component(RankedRecommendation result, String code) {
        return result.scoreBreakdown().stream()
                .filter(item -> item.code().equals(code))
                .findFirst()
                .orElseThrow();
    }

    private static double precisionAtK(List<Integer> relevance, int k) {
        return relevance.stream().limit(k).filter(value -> value >= 3).count() / (double) k;
    }

    private static double ndcgAtK(List<Integer> relevance, int k) {
        double actual = dcgAtK(relevance, k);
        List<Integer> ideal = relevance.stream().sorted(java.util.Comparator.reverseOrder()).toList();
        double best = dcgAtK(ideal, k);
        return best == 0 ? 0 : actual / best;
    }

    private static double dcgAtK(List<Integer> relevance, int k) {
        double result = 0.0;
        for (int index = 0; index < Math.min(k, relevance.size()); index++) {
            int gain = (1 << relevance.get(index)) - 1;
            result += gain / (Math.log(index + 2) / Math.log(2));
        }
        return result;
    }

    private record LabeledJob(RecommendationJob job, int relevance) {
    }
}
