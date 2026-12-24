package com.jobpilot.ingestion;

import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class JobDuplicateDetectionService {

    private static final Set<String> COMPANY_SUFFIXES = Set.of(
            "inc", "incorporated", "corp", "corporation", "llc", "ltd", "limited", "plc");
    private static final Set<String> TRACKING_PARAMETERS = Set.of(
            "fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid", "ref");
    private static final Pattern TRACKING_PARAMETER_PREFIX = Pattern.compile("^utm_.*$");
    private static final double MIN_TITLE_SIMILARITY = 0.80;
    private static final double MIN_LOCATION_SIMILARITY = 0.75;
    private static final double MIN_DESCRIPTION_SIMILARITY = 0.65;

    public NormalizedJob normalize(UUID sourceId, JobListing listing) {
        String company = normalizeCompanyName(listing.companyName());
        String title = normalizeJobTitle(listing.title());
        String location = normalizeText(listing.location());
        String description = normalizeDescription(listing.description());
        String applicationUrl = canonicalizeApplicationUrl(listing.applicationUrl());
        String identifier = description.isBlank()
                ? null
                : sha256(String.join("\u0000", company, title, location, description));
        return new NormalizedJob(
                sourceId,
                listing.externalId(),
                listing.companyName(),
                listing.title(),
                listing.location(),
                listing.description(),
                company,
                title,
                location,
                applicationUrl,
                identifier);
    }

    public Detection detect(NormalizedJob incoming, List<ExistingJob> candidates) {
        for (ExistingJob candidate : candidates) {
            if (incoming.sourceId().equals(candidate.sourceId())
                    && incoming.externalId().equals(candidate.externalId())) {
                return new Detection(Kind.EXACT, candidate.jobId(), "source ID");
            }
        }
        for (ExistingJob candidate : candidates) {
            if (sameNonBlank(incoming.canonicalApplicationUrl(), candidate.canonicalApplicationUrl())) {
                return new Detection(Kind.EXACT, candidate.jobId(), "canonical application URL");
            }
            if (sameNonBlank(incoming.canonicalIdentifier(), candidate.canonicalIdentifier())) {
                return new Detection(Kind.EXACT, candidate.jobId(), "canonical content identifier");
            }
        }

        return candidates.stream()
                .filter(candidate -> !incoming.sourceId().equals(candidate.sourceId()))
                .filter(candidate -> incoming.normalizedCompany().equals(candidate.normalizedCompany()))
                .map(candidate -> new ScoredCandidate(candidate, titleSimilarity(incoming, candidate),
                        locationSimilarity(incoming, candidate), descriptionSimilarity(incoming, candidate)))
                .filter(candidate -> candidate.titleSimilarity() >= MIN_TITLE_SIMILARITY
                        && candidate.locationSimilarity() >= MIN_LOCATION_SIMILARITY
                        && candidate.descriptionSimilarity() >= MIN_DESCRIPTION_SIMILARITY)
                .max(Comparator.comparingDouble(ScoredCandidate::totalSimilarity))
                .map(candidate -> new Detection(Kind.PROBABLE, candidate.job().jobId(),
                        "company, title, location, and description similarity"))
                .orElseGet(() -> new Detection(Kind.NONE, null, null));
    }

    public static String normalizeCompanyName(String value) {
        List<String> words = words(value);
        while (!words.isEmpty() && COMPANY_SUFFIXES.contains(words.get(words.size() - 1))) {
            words.remove(words.size() - 1);
        }
        return String.join(" ", words);
    }

    public static String normalizeJobTitle(String value) {
        return String.join(" ", words(value));
    }

    public static String canonicalizeApplicationUrl(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Application URL is required");
        }
        try {
            URI uri = new URI(value.strip()).normalize();
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (!uri.isAbsolute() || scheme == null || host == null
                    || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
                throw new IllegalArgumentException("Application URL must be an absolute HTTP or HTTPS URL");
            }
            if (uri.getRawUserInfo() != null) {
                throw new IllegalArgumentException("Application URL must not contain credentials");
            }

            scheme = scheme.toLowerCase(Locale.ROOT);
            host = host.indexOf(':') >= 0 ? host.toLowerCase(Locale.ROOT) : IDN.toASCII(host).toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            if ((scheme.equals("http") && port == 80) || (scheme.equals("https") && port == 443)) {
                port = -1;
            }
            String path = uri.getRawPath();
            if (path == null || path.equals("/")) {
                path = "";
            } else if (path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }
            String query = canonicalQuery(uri.getRawQuery());
            return scheme + "://" + host + (port < 0 ? "" : ":" + port) + path
                    + (query.isEmpty() ? "" : "?" + query);
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("Application URL is invalid", exception);
        }
    }

    private static String canonicalQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return "";
        }
        List<String> parameters = new ArrayList<>();
        for (String parameter : rawQuery.split("&")) {
            String name = parameter.split("=", 2)[0];
            String decodedName = URLDecoder.decode(name, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (!TRACKING_PARAMETERS.contains(decodedName)
                    && !TRACKING_PARAMETER_PREFIX.matcher(decodedName).matches()) {
                parameters.add(parameter);
            }
        }
        parameters.sort(Comparator.naturalOrder());
        return String.join("&", parameters);
    }

    private static double titleSimilarity(NormalizedJob incoming, ExistingJob candidate) {
        return similarity(incoming.normalizedTitle(), normalizeJobTitle(candidate.title()));
    }

    private static double locationSimilarity(NormalizedJob incoming, ExistingJob candidate) {
        if (incoming.normalizedLocation().isBlank() || candidate.location() == null || candidate.location().isBlank()) {
            return 0;
        }
        return similarity(incoming.normalizedLocation(), normalizeText(candidate.location()));
    }

    private static double descriptionSimilarity(NormalizedJob incoming, ExistingJob candidate) {
        if (incoming.description() == null || candidate.description() == null) {
            return 0;
        }
        return similarity(normalizeDescription(incoming.description()), normalizeDescription(candidate.description()));
    }

    private static double similarity(String left, String right) {
        Set<String> leftWords = new HashSet<>(List.of(left.split("\\s+")));
        Set<String> rightWords = new HashSet<>(List.of(right.split("\\s+")));
        leftWords.remove("");
        rightWords.remove("");
        if (leftWords.isEmpty() || rightWords.isEmpty()) {
            return 0;
        }
        Set<String> common = new HashSet<>(leftWords);
        common.retainAll(rightWords);
        Set<String> all = new HashSet<>(leftWords);
        all.addAll(rightWords);
        return (double) common.size() / all.size();
    }

    private static List<String> words(String value) {
        String asciiFolded = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replace("&", " and ")
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .strip();
        return new ArrayList<>(asciiFolded.isEmpty() ? List.of() : List.of(asciiFolded.split("\\s+")));
    }

    private static String normalizeText(String value) {
        return String.join(" ", words(value));
    }

    private static String normalizeDescription(String value) {
        String text = value == null ? "" : value.replaceAll("(?is)<(script|style)\\b[^>]*>.*?</\\1>", " ")
                .replaceAll("(?s)<[^>]+>", " ");
        return normalizeText(text);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static boolean sameNonBlank(String left, String right) {
        return left != null && !left.isBlank() && left.equals(right);
    }

    public enum Kind {
        EXACT,
        PROBABLE,
        NONE
    }

    public record NormalizedJob(
            UUID sourceId,
            String externalId,
            String companyName,
            String title,
            String location,
            String description,
            String normalizedCompany,
            String normalizedTitle,
            String normalizedLocation,
            String canonicalApplicationUrl,
            String canonicalIdentifier) {
    }

    public record ExistingJob(
            UUID jobId,
            UUID sourceId,
            String externalId,
            String companyName,
            String title,
            String location,
            String description,
            String normalizedCompany,
            String canonicalApplicationUrl,
            String canonicalIdentifier) {
    }

    public record Detection(Kind kind, UUID matchedJobId, String evidence) {
    }

    private record ScoredCandidate(
            ExistingJob job,
            double titleSimilarity,
            double locationSimilarity,
            double descriptionSimilarity) {
        private double totalSimilarity() {
            return titleSimilarity + locationSimilarity + descriptionSimilarity;
        }
    }
}
