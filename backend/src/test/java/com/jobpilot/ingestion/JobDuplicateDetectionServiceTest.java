package com.jobpilot.ingestion;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

class JobDuplicateDetectionServiceTest {

    private static final UUID SOURCE_ONE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID SOURCE_TWO = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID JOB_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final String DESCRIPTION =
            "We build reliable distributed systems and support customers across teams with robust tooling.";

    private final JobDuplicateDetectionService service = new JobDuplicateDetectionService();

    @Test
    void normalizesCompanyLegalSuffixAndPunctuation() {
        assertThat(JobDuplicateDetectionService.normalizeCompanyName("  Acme & Sons, Inc. "))
                .isEqualTo("acme and sons");
    }

    @Test
    void normalizesJobTitleCaseAccentsAndPunctuation() {
        assertThat(JobDuplicateDetectionService.normalizeJobTitle("  Sénior, Platform-Engineer! "))
                .isEqualTo("senior platform engineer");
    }

    @Test
    void canonicalizesHostDefaultPortTrackingParametersAndFragment() {
        assertThat(JobDuplicateDetectionService.canonicalizeApplicationUrl(
                "HTTPS://Example.COM:443/jobs/42/?utm_source=feed&apply=1#application"))
                .isEqualTo("https://example.com/jobs/42?apply=1");
    }

    @Test
    void sortsQueryParametersWithoutDroppingApplicationParameters() {
        assertThat(JobDuplicateDetectionService.canonicalizeApplicationUrl(
                "https://example.com/apply?z=last&job=42&a=first"))
                .isEqualTo("https://example.com/apply?a=first&job=42&z=last");
    }

    @Test
    void removesOnlyKnownTrackingParameters() {
        assertThat(JobDuplicateDetectionService.canonicalizeApplicationUrl(
                "https://example.com/jobs/42?fbclid=tracking&campaign=summer"))
                .isEqualTo("https://example.com/jobs/42?campaign=summer");
    }

    @Test
    void rejectsNonHttpApplicationUrls() {
        assertThatThrownBy(() -> JobDuplicateDetectionService.canonicalizeApplicationUrl("javascript:alert(1)"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsRelativeApplicationUrls() {
        assertThatThrownBy(() -> JobDuplicateDetectionService.canonicalizeApplicationUrl("/jobs/42"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsCredentialsEmbeddedInApplicationUrls() {
        assertThatThrownBy(() -> JobDuplicateDetectionService.canonicalizeApplicationUrl(
                "https://user:password@example.com/jobs/42"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void detectsAnExactSourceIdEvenWhenListingContentChanged() {
        var incoming = job(SOURCE_ONE, "source-42", "Different title", "Different description",
                "https://example.com/new-job");

        var detection = service.detect(incoming, List.of(existing(
                SOURCE_ONE, "source-42", "Software Engineer", DESCRIPTION, "https://example.com/old-job")));

        assertThat(detection.kind()).isEqualTo(JobDuplicateDetectionService.Kind.EXACT);
        assertThat(detection.evidence()).isEqualTo("source ID");
    }

    @Test
    void detectsAnExactCanonicalApplicationUrlAcrossSources() {
        var incoming = job(SOURCE_TWO, "another-id", "Different title", "Different description",
                "https://example.com/jobs/42?utm_source=other");

        var detection = service.detect(incoming, List.of(existing(
                SOURCE_ONE, "first-id", "Software Engineer", DESCRIPTION, "https://example.com/jobs/42")));

        assertThat(detection.kind()).isEqualTo(JobDuplicateDetectionService.Kind.EXACT);
        assertThat(detection.evidence()).isEqualTo("canonical application URL");
    }

    @Test
    void detectsAnExactCanonicalContentIdentifierAcrossSources() {
        var incoming = job(SOURCE_TWO, "other-id", "Senior Platform Engineer", DESCRIPTION,
                "https://example.com/apply/other");
        var matching = job(SOURCE_ONE, "first-id", "Senior Platform Engineer", DESCRIPTION,
                "https://example.com/apply/first");

        var detection = service.detect(incoming, List.of(existing(matching)));

        assertThat(detection.kind()).isEqualTo(JobDuplicateDetectionService.Kind.EXACT);
        assertThat(detection.evidence()).isEqualTo("canonical content identifier");
    }

    @Test
    void flagsStrongCrossSourceSimilarityForReviewInsteadOfMerging() {
        var incoming = job(SOURCE_TWO, "source-b", "Senior Platform Engineer", DESCRIPTION + " We value learning.",
                "https://example.com/source-b");

        var detection = service.detect(incoming, List.of(existing(
                SOURCE_ONE, "source-a", "Senior Platform Engineer", DESCRIPTION, "https://example.com/source-a")));

        assertThat(detection.kind()).isEqualTo(JobDuplicateDetectionService.Kind.PROBABLE);
        assertThat(detection.matchedJobId()).isEqualTo(JOB_ID);
    }

    @Test
    void doesNotMatchDifferentCompanies() {
        var incoming = job(SOURCE_TWO, "source-b", "Senior Platform Engineer", DESCRIPTION,
                "https://example.com/source-b");
        var candidate = existing(SOURCE_ONE, "source-a", "Senior Platform Engineer",
                DESCRIPTION, "https://example.com/source-a", "Another Company", "Remote");

        assertThat(service.detect(incoming, List.of(candidate)).kind())
                .isEqualTo(JobDuplicateDetectionService.Kind.NONE);
    }

    @Test
    void doesNotMatchDifferentLocations() {
        var incoming = job(SOURCE_TWO, "source-b", "Senior Platform Engineer", DESCRIPTION,
                "https://example.com/source-b");
        var candidate = existing(SOURCE_ONE, "source-a", "Senior Platform Engineer",
                DESCRIPTION, "https://example.com/source-a", "Acme, Inc.", "London, UK");

        assertThat(service.detect(incoming, List.of(candidate)).kind())
                .isEqualTo(JobDuplicateDetectionService.Kind.NONE);
    }

    @Test
    void doesNotMatchMateriallyDifferentDescriptions() {
        var incoming = job(SOURCE_TWO, "source-b", "Senior Platform Engineer", DESCRIPTION,
                "https://example.com/source-b");
        var candidate = existing(SOURCE_ONE, "source-a", "Senior Platform Engineer",
                "We sell handcrafted furniture and deliver it to homes across the country.", "https://example.com/a");

        assertThat(service.detect(incoming, List.of(candidate)).kind())
                .isEqualTo(JobDuplicateDetectionService.Kind.NONE);
    }

    @Test
    void doesNotInferProbableMatchWhenLocationIsMissing() {
        var incoming = job(SOURCE_TWO, "source-b", "Senior Platform Engineer", DESCRIPTION,
                "https://example.com/source-b", "Acme, Inc.", null);
        var candidate = existing(SOURCE_ONE, "source-a", "Senior Platform Engineer",
                DESCRIPTION + " We value learning.", "https://example.com/source-a", "Acme, Inc.", null);

        assertThat(service.detect(incoming, List.of(candidate)).kind())
                .isEqualTo(JobDuplicateDetectionService.Kind.NONE);
    }

    @Test
    void doesNotGenerateContentIdentifierWhenDescriptionIsBlank() {
        var incoming = job(SOURCE_ONE, "source-a", "Platform Engineer", "  ", "https://example.com/a");

        assertThat(incoming.canonicalIdentifier()).isNull();
    }

    private JobDuplicateDetectionService.NormalizedJob job(
            UUID sourceId, String externalId, String title, String description, String applicationUrl) {
        return job(sourceId, externalId, title, description, applicationUrl, "Acme, Inc.", "Remote, US");
    }

    private JobDuplicateDetectionService.NormalizedJob job(
            UUID sourceId,
            String externalId,
            String title,
            String description,
            String applicationUrl,
            String company,
            String location) {
        return service.normalize(sourceId, new JobListing(
                externalId, title, company, location, description, "UNKNOWN", "UNKNOWN",
                applicationUrl, applicationUrl, null, Map.of()));
    }

    private JobDuplicateDetectionService.ExistingJob existing(
            UUID sourceId, String externalId, String title, String description, String applicationUrl) {
        return existing(sourceId, externalId, title, description, applicationUrl, "Acme, Inc.", "Remote, US");
    }

    private JobDuplicateDetectionService.ExistingJob existing(
            UUID sourceId,
            String externalId,
            String title,
            String description,
            String applicationUrl,
            String company,
            String location) {
        var normalized = job(sourceId, externalId, title, description, applicationUrl, company, location);
        return existing(normalized);
    }

    private JobDuplicateDetectionService.ExistingJob existing(
            JobDuplicateDetectionService.NormalizedJob job) {
        return new JobDuplicateDetectionService.ExistingJob(
                JOB_ID, job.sourceId(), job.externalId(), job.companyName(), job.title(), job.location(),
                job.description(), job.normalizedCompany(), job.canonicalApplicationUrl(),
                job.canonicalIdentifier());
    }
}
