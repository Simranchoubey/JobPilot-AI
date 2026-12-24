package com.jobpilot.recommendations;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class RecommendationScoringEngine {

    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^\\p{L}\\p{N}+#.]+");
    private static final Map<String, Integer> WEIGHTS = Map.of(
            "skills", 30,
            "semantic", 25,
            "role", 8,
            "location", 5,
            "employment", 4,
            "work_mode", 3,
            "experience", 10,
            "internship_duration", 5,
            "saved_history", 5,
            "freshness", 5);

    public List<RankedRecommendation> rank(
            RecommendationCandidateContext candidate,
            List<RecommendationJob> jobs,
            Instant now) {
        List<RecommendationJob> uniqueJobs = new ArrayList<>();
        Set<String> seenDuplicateKeys = new HashSet<>();
        for (RecommendationJob job : jobs) {
            if (!eligibleForRecommendation(candidate, job)) {
                continue;
            }
            List<String> duplicateKeys = duplicateKeys(job);
            if (duplicateKeys.stream().anyMatch(seenDuplicateKeys::contains)) {
                continue;
            }
            seenDuplicateKeys.addAll(duplicateKeys);
            uniqueJobs.add(job);
        }

        return uniqueJobs.stream()
                .map(job -> score(candidate, job, now))
                .sorted(Comparator.comparing(RankedRecommendation::score)
                        .reversed()
                        .thenComparing(RankedRecommendation::jobId))
                .toList();
    }

    private RankedRecommendation score(
            RecommendationCandidateContext candidate,
            RecommendationJob recommendationJob,
            Instant now) {
        var job = recommendationJob.job();
        List<UnweightedComponent> components = new ArrayList<>();
        Set<String> jobSkills = normalizeSet(job.skills());
        Set<String> candidateSkills = normalizeSet(candidate.skills());

        if (!candidateSkills.isEmpty() && !jobSkills.isEmpty()) {
            long matchedCount = jobSkills.stream().filter(candidateSkills::contains).count();
            components.add(component(
                    "skills",
                    "Skill overlap",
                    100.0 * matchedCount / jobSkills.size(),
                    "Matches " + matchedCount + " of " + jobSkills.size() + " listed job skills."));
        }
        addIfPresent(components, "semantic", "Resume similarity", recommendationJob.semanticScore(),
                "Uses the stored sentence-embedding similarity between the primary resume and this job.");
        if (!candidate.desiredRoles().isEmpty()) {
            components.add(component("role", "Preferred role",
                    textPreferenceScore(job.title(), candidate.desiredRoles()),
                    textPreferenceExplanation("role", job.title(), candidate.desiredRoles())));
        }
        if (!candidate.preferredLocations().isEmpty()) {
            double locationScore = candidate.openToRelocation()
                    || "REMOTE".equalsIgnoreCase(job.workMode())
                    ? 100.0
                    : textPreferenceScore(job.location(), candidate.preferredLocations());
            components.add(component("location", "Preferred location", locationScore,
                    locationExplanation(
                            job.location(), job.workMode(), candidate.preferredLocations(),
                            candidate.openToRelocation())));
        }
        if (!candidate.employmentTypes().isEmpty()) {
            components.add(component("employment", "Employment type",
                    choicePreferenceScore(job.employmentType(), candidate.employmentTypes()),
                    "Employment type " + readable(job.employmentType())
                            + (containsIgnoreCase(candidate.employmentTypes(), job.employmentType())
                                    ? " matches your preference."
                                    : " does not match your selected types.")));
        }
        if (!candidate.workModes().isEmpty()) {
            components.add(component("work_mode", "Work mode",
                    choicePreferenceScore(job.workMode(), candidate.workModes()),
                    "Work mode " + readable(job.workMode())
                            + (containsIgnoreCase(candidate.workModes(), job.workMode())
                                    ? " matches your preference."
                                    : " does not match your preference.")));
        }
        if (candidate.experienceYears() != null
                && (job.minExperienceYears() != null || job.maxExperienceYears() != null)) {
            double experienceScore = experienceScore(
                    candidate.experienceYears(), job.minExperienceYears(), job.maxExperienceYears());
            components.add(component("experience", "Experience fit", experienceScore,
                    experienceExplanation(candidate.experienceYears(),
                            job.minExperienceYears(), job.maxExperienceYears())));
        }
        if ("INTERNSHIP".equalsIgnoreCase(job.employmentType())
                && (candidate.internshipMinDurationMonths() != null
                        || candidate.internshipMaxDurationMonths() != null)
                && (recommendationJob.durationMinMonths() != null
                        || recommendationJob.durationMaxMonths() != null)) {
            double durationScore = durationScore(candidate, recommendationJob);
            components.add(component("internship_duration", "Internship duration", durationScore,
                    durationExplanation(candidate, recommendationJob)));
        }
        if (!candidate.savedJobs().isEmpty()) {
            components.add(component("saved_history", "Saved-job similarity",
                    savedHistoryScore(candidate.savedJobs(), job.title(), jobSkills),
                    savedHistoryExplanation(candidate.savedJobs(), job.title(), jobSkills)));
        }
        components.add(component("freshness", "Job freshness", freshnessScore(job, now),
                freshnessExplanation(job, now)));

        double availableWeight = components.stream()
                .mapToInt(item -> WEIGHTS.get(item.code()))
                .sum();
        List<RecommendationScoreComponent> breakdown = components.stream()
                .map(item -> {
                    BigDecimal weight = BigDecimal.valueOf(WEIGHTS.get(item.code()))
                            .divide(BigDecimal.valueOf(availableWeight), 6, RoundingMode.HALF_UP);
                    BigDecimal componentScore = decimal(item.score());
                    BigDecimal weightedPoints = componentScore.multiply(weight)
                            .setScale(2, RoundingMode.HALF_UP);
                    return new RecommendationScoreComponent(
                            item.code(), item.label(), componentScore, weight, weightedPoints, item.explanation());
                })
                .toList();
        BigDecimal overallScore = breakdown.stream()
                .map(RecommendationScoreComponent::weightedPoints)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        String explanation = breakdown.stream()
                .sorted(Comparator.comparing(RecommendationScoreComponent::weightedPoints).reversed())
                .limit(3)
                .map(RecommendationScoreComponent::explanation)
                .reduce((first, second) -> first + " " + second)
                .orElse("Ranked from the profile information available.");
        return new RankedRecommendation(job.id(), overallScore, explanation, breakdown);
    }

    private static boolean eligibleForRecommendation(
            RecommendationCandidateContext candidate,
            RecommendationJob recommendationJob) {
        var job = recommendationJob.job();
        if (candidate.appliedJobIds().contains(job.id())) {
            return false;
        }
        if (!candidate.employmentTypes().isEmpty()
                && !"UNKNOWN".equalsIgnoreCase(job.employmentType())
                && !containsIgnoreCase(candidate.employmentTypes(), job.employmentType())) {
            return false;
        }
        if ("INTERNSHIP".equalsIgnoreCase(job.employmentType())
                && hasDurationPreference(candidate)
                && hasJobDuration(recommendationJob)
                && !durationsOverlap(candidate, recommendationJob)) {
            return false;
        }
        return candidate.excludedCompanies().stream()
                .noneMatch(company -> normalizeCompany(company).equals(normalizeCompany(job.companyName())));
    }

    private static boolean hasDurationPreference(RecommendationCandidateContext candidate) {
        return candidate.internshipMinDurationMonths() != null
                || candidate.internshipMaxDurationMonths() != null;
    }

    private static boolean hasJobDuration(RecommendationJob job) {
        return job.durationMinMonths() != null || job.durationMaxMonths() != null;
    }

    private static boolean durationsOverlap(
            RecommendationCandidateContext candidate,
            RecommendationJob job) {
        int candidateMinimum = candidate.internshipMinDurationMonths() == null
                ? 1 : candidate.internshipMinDurationMonths();
        int candidateMaximum = candidate.internshipMaxDurationMonths() == null
                ? 24 : candidate.internshipMaxDurationMonths();
        int jobMinimum = job.durationMinMonths() == null ? 1 : job.durationMinMonths();
        int jobMaximum = job.durationMaxMonths() == null ? 24 : job.durationMaxMonths();
        return candidateMinimum <= jobMaximum && jobMinimum <= candidateMaximum;
    }

    private static double experienceScore(BigDecimal candidate, BigDecimal minimum, BigDecimal maximum) {
        if (minimum != null && candidate.compareTo(minimum) < 0) {
            return 0.0;
        }
        if (maximum != null && candidate.compareTo(maximum) > 0) {
            return 75.0;
        }
        return 100.0;
    }

    private static String experienceExplanation(BigDecimal candidate, BigDecimal minimum, BigDecimal maximum) {
        String required = minimum == null
                ? "up to " + maximum.stripTrailingZeros().toPlainString()
                : maximum == null
                        ? "at least " + minimum.stripTrailingZeros().toPlainString()
                        : minimum.stripTrailingZeros().toPlainString() + " to "
                                + maximum.stripTrailingZeros().toPlainString();
        return "Your " + candidate.stripTrailingZeros().toPlainString()
                + " years of experience compared with the listed range (" + required + " years).";
    }

    private static double durationScore(
            RecommendationCandidateContext candidate,
            RecommendationJob job) {
        return durationsOverlap(candidate, job) ? 100.0 : 0.0;
    }

    private static String durationExplanation(
            RecommendationCandidateContext candidate,
            RecommendationJob job) {
        double score = durationScore(candidate, job);
        String candidateRange = monthRange(
                candidate.internshipMinDurationMonths(), candidate.internshipMaxDurationMonths());
        String jobRange = monthRange(job.durationMinMonths(), job.durationMaxMonths());
        return score == 100.0
                ? "The listed internship duration (" + jobRange + ") overlaps your availability (" + candidateRange + ")."
                : "The listed internship duration (" + jobRange + ") does not overlap your availability (" + candidateRange + ").";
    }

    private static String monthRange(Integer minimum, Integer maximum) {
        if (minimum != null && maximum != null && minimum.equals(maximum)) {
            return minimum + (minimum == 1 ? " month" : " months");
        }
        if (minimum == null) {
            return "up to " + maximum + " months";
        }
        if (maximum == null) {
            return "at least " + minimum + " months";
        }
        return minimum + " to " + maximum + " months";
    }

    private static double savedHistoryScore(
            List<RecommendationCandidateContext.SavedJobProfile> savedJobs,
            String jobTitle,
            Set<String> jobSkills) {
        double best = 0.0;
        Set<String> titleTokens = tokens(jobTitle);
        for (RecommendationCandidateContext.SavedJobProfile saved : savedJobs) {
            Set<String> savedSkills = normalizeSet(saved.skills());
            double skillMatch = jobSkills.isEmpty() || savedSkills.isEmpty()
                    ? 0.0
                    : 100.0 * intersection(jobSkills, savedSkills).size() / jobSkills.size();
            Set<String> savedTitleTokens = tokens(saved.title());
            double titleMatch = titleTokens.isEmpty() || savedTitleTokens.isEmpty()
                    ? 0.0
                    : 100.0 * intersection(titleTokens, savedTitleTokens).size() / titleTokens.size();
            double combined = (skillMatch + titleMatch) / 2.0;
            if (jobSkills.isEmpty() || savedSkills.isEmpty()) {
                combined = Math.max(skillMatch, titleMatch);
            }
            best = Math.max(best, combined);
        }
        return best;
    }

    private static String savedHistoryExplanation(
            List<RecommendationCandidateContext.SavedJobProfile> savedJobs,
            String jobTitle,
            Set<String> jobSkills) {
        double score = savedHistoryScore(savedJobs, jobTitle, jobSkills);
        return score >= 40.0
                ? "Shares skills or role terms with jobs you actually saved."
                : "Compared with your saved jobs, this listing has limited skill or role overlap.";
    }

    private static double freshnessScore(com.jobpilot.jobs.dto.JobSummaryResponse job, Instant now) {
        Instant reference = job.postedAt() == null ? job.firstSeenAt() : job.postedAt();
        if (reference == null) {
            return 0.0;
        }
        long days = Math.max(0, Duration.between(reference, now).toDays());
        if (days <= 3) {
            return 100.0;
        }
        if (days <= 7) {
            return 85.0;
        }
        if (days <= 14) {
            return 65.0;
        }
        if (days <= 30) {
            return 45.0;
        }
        if (days <= 60) {
            return 25.0;
        }
        return 10.0;
    }

    private static String freshnessExplanation(
            com.jobpilot.jobs.dto.JobSummaryResponse job,
            Instant now) {
        Instant reference = job.postedAt() == null ? job.firstSeenAt() : job.postedAt();
        if (reference == null) {
            return "The posting date is not available.";
        }
        long days = Math.max(0, Duration.between(reference, now).toDays());
        String dateLabel = job.postedAt() == null ? "first seen" : "posted";
        return "This job was " + dateLabel + " " + days + (days == 1 ? " day ago." : " days ago.");
    }

    private static double textPreferenceScore(String actual, List<String> preferred) {
        if (actual == null || actual.isBlank()) {
            return 50.0;
        }
        String normalizedActual = normalize(actual);
        double best = 0.0;
        Set<String> actualTokens = tokens(actual);
        for (String value : preferred) {
            String normalizedPreferred = normalize(value);
            if (normalizedPreferred.isBlank()) {
                continue;
            }
            if (normalizedActual.contains(normalizedPreferred)) {
                return 100.0;
            }
            Set<String> preferredTokens = tokens(value);
            if (!preferredTokens.isEmpty()) {
                best = Math.max(best, 100.0 * intersection(actualTokens, preferredTokens).size()
                        / preferredTokens.size());
            }
        }
        return best;
    }

    private static String textPreferenceExplanation(String label, String actual, List<String> preferred) {
        double score = textPreferenceScore(actual, preferred);
        return actual == null || actual.isBlank()
                ? "The " + label + " is not listed, so preference fit cannot be confirmed."
                : score >= 100.0
                        ? "The " + label + " \"" + actual + "\" matches your preferred roles."
                        : score > 0.0
                                ? "The " + label + " \"" + actual + "\" shares terms with your preferred roles."
                                : "The " + label + " \"" + actual + "\" does not match your preferred roles.";
    }

    private static String locationExplanation(
            String location,
            String workMode,
            List<String> preferredLocations,
            boolean openToRelocation) {
        if (openToRelocation) {
            return "You are open to relocation, so the listed location does not reduce preference fit.";
        }
        if ("REMOTE".equalsIgnoreCase(workMode)) {
            return "The job is remote, so it can fit your preferred locations.";
        }
        if (location == null || location.isBlank()) {
            return "The job location is not listed, so location preference fit cannot be confirmed.";
        }
        return textPreferenceScore(location, preferredLocations) >= 100.0
                ? "The listed location \"" + location + "\" matches a preferred location."
                : "The listed location \"" + location + "\" does not match a preferred location.";
    }

    private static double choicePreferenceScore(String actual, List<String> preferred) {
        if (actual == null || "UNKNOWN".equalsIgnoreCase(actual)) {
            return 50.0;
        }
        return containsIgnoreCase(preferred, actual) ? 100.0 : 0.0;
    }

    private static void addIfPresent(
            List<UnweightedComponent> components,
            String code,
            String label,
            BigDecimal score,
            String explanation) {
        if (score != null) {
            components.add(component(code, label, score.doubleValue(), explanation));
        }
    }

    private static UnweightedComponent component(
            String code,
            String label,
            double score,
            String explanation) {
        return new UnweightedComponent(code, label, clamp(score), explanation);
    }

    private static BigDecimal decimal(double value) {
        return BigDecimal.valueOf(clamp(value)).setScale(2, RoundingMode.HALF_UP);
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(100.0, value));
    }

    private static Set<String> normalizeSet(Iterable<String> values) {
        Set<String> normalized = new HashSet<>();
        for (String value : values) {
            String candidate = normalize(value);
            if (!candidate.isBlank()) {
                normalized.add(candidate);
            }
        }
        return normalized;
    }

    private static Set<String> tokens(String value) {
        String normalized = normalize(value);
        if (normalized.isBlank()) {
            return Set.of();
        }
        return new HashSet<>(List.of(normalized.split("\\s+")));
    }

    private static Set<String> intersection(Set<String> first, Set<String> second) {
        Set<String> common = new HashSet<>(first);
        common.retainAll(second);
        return common;
    }

    private static boolean containsIgnoreCase(List<String> values, String expected) {
        return values.stream().anyMatch(value -> value.equalsIgnoreCase(expected));
    }

    private static String normalizeCompany(String value) {
        String normalized = normalize(value);
        return normalized.replaceAll("\\s+(inc|incorporated|corp|corporation|llc|ltd|limited|plc)$", "");
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return NON_ALPHANUMERIC.matcher(Normalizer.normalize(value, Normalizer.Form.NFKD)
                        .replaceAll("\\p{M}+", "")
                        .toLowerCase(Locale.ROOT))
                .replaceAll(" ")
                .strip();
    }

    private static List<String> duplicateKeys(RecommendationJob job) {
        List<String> keys = new ArrayList<>();
        addDuplicateKey(keys, "canonical:", job.canonicalIdentifier());
        addDuplicateKey(keys, "fingerprint:", job.contentFingerprint());
        if (keys.isEmpty()) {
            keys.add("job:" + job.job().id());
        }
        return keys;
    }

    private static void addDuplicateKey(List<String> keys, String prefix, String value) {
        if (value != null && !value.isBlank()) {
            keys.add(prefix + value.strip());
        }
    }

    private static String readable(String value) {
        return value == null ? "unknown" : value.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private record UnweightedComponent(String code, String label, double score, String explanation) {
    }
}
