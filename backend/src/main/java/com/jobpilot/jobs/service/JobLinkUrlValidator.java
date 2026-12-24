package com.jobpilot.jobs.service;

import com.jobpilot.common.error.BadRequestException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class JobLinkUrlValidator {

    private static final Map<String, Set<String>> PLATFORMS = Map.of(
            "LinkedIn", Set.of("linkedin.com"),
            "Naukri", Set.of("naukri.com"),
            "Foundit", Set.of("foundit.in", "foundit.com"),
            "Instahyre", Set.of("instahyre.com"),
            "Greenhouse", Set.of("greenhouse.io"),
            "Lever", Set.of("lever.co"),
            "Ashby", Set.of("ashbyhq.com"));
    private static final Set<String> REDIRECT_PARAMETERS = Set.of(
            "continue", "dest", "destination", "next", "redirect", "redirect_url",
            "return", "return_url", "target", "url");

    public String validateAndGetPlatform(String submittedUrl) {
        if (submittedUrl == null || submittedUrl.isBlank() || submittedUrl.length() > 2048) {
            throw invalidUrl();
        }

        try {
            URI uri = new URI(submittedUrl.strip());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            boolean https = scheme != null && scheme.equalsIgnoreCase("https");
            if (!uri.isAbsolute() || scheme == null || host == null
                    || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))
                    || uri.getRawUserInfo() != null
                    || (uri.getPort() != -1
                            && !(https && uri.getPort() == 443)
                            && !(!https && uri.getPort() == 80))
                    || hasUnsafeRedirectTarget(uri)) {
                throw invalidUrl();
            }

            String hostName = host.toLowerCase(Locale.ROOT);
            if (hostName.endsWith(".")) {
                hostName = hostName.substring(0, hostName.length() - 1);
            }
            if (isIpLiteral(hostName)
                    || hostName.equals("localhost")
                    || hostName.endsWith(".localhost")
                    || hostName.endsWith(".local")
                    || hostName.endsWith(".internal")) {
                throw invalidUrl();
            }

            String validatedHost = hostName;
            return PLATFORMS.entrySet().stream()
                    .filter(entry -> entry.getValue().stream().anyMatch(domain ->
                            validatedHost.equals(domain) || validatedHost.endsWith("." + domain)))
                    .map(Map.Entry::getKey)
                    .findFirst()
                    .orElseThrow(JobLinkUrlValidator::invalidUrl);
        } catch (URISyntaxException exception) {
            throw invalidUrl();
        }
    }

    private static boolean isIpLiteral(String host) {
        if (host.indexOf(':') >= 0) {
            return true;
        }
        return host.matches("[0-9.]+") || host.matches("(?i)0x[0-9a-f.]+");
    }

    private static boolean hasUnsafeRedirectTarget(URI uri) {
        if (uri.getRawQuery() == null) {
            return false;
        }
        for (String parameter : uri.getRawQuery().split("&")) {
            String[] pair = parameter.split("=", 2);
            String name = URLDecoder.decode(pair[0], StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            if (!REDIRECT_PARAMETERS.contains(name) || pair.length < 2) {
                continue;
            }

            try {
                URI target = new URI(URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
                String scheme = target.getScheme();
                String host = target.getHost();
                if (target.isAbsolute() && (scheme == null
                        || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                        || host == null || target.getRawUserInfo() != null
                        || isUnsafeAddress(host.toLowerCase(Locale.ROOT)))) {
                    return true;
                }
            } catch (URISyntaxException | IllegalArgumentException exception) {
                return true;
            }
        }
        return false;
    }

    private static boolean isUnsafeAddress(String host) {
        return isIpLiteral(host)
                || host.equals("localhost")
                || host.endsWith(".localhost")
                || host.endsWith(".local")
                || host.endsWith(".internal");
    }

    private static BadRequestException invalidUrl() {
        return new BadRequestException(
                "Enter an HTTP or HTTPS job URL from LinkedIn, Naukri, Foundit, Instahyre, Greenhouse, Lever, or Ashby.");
    }
}
