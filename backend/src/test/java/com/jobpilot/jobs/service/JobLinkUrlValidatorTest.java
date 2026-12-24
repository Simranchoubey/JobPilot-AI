package com.jobpilot.jobs.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jobpilot.common.error.BadRequestException;
import org.junit.jupiter.api.Test;

class JobLinkUrlValidatorTest {

    private final JobLinkUrlValidator validator = new JobLinkUrlValidator();

    @Test
    void acceptsSupportedPlatformsOverHttpAndHttps() {
        assertThat(validator.validateAndGetPlatform("https://www.linkedin.com/jobs/view/123"))
                .isEqualTo("LinkedIn");
        assertThat(validator.validateAndGetPlatform("http://www.naukri.com/job-listings/123"))
                .isEqualTo("Naukri");
        assertThat(validator.validateAndGetPlatform("https://jobs.ashbyhq.com/acme/123"))
                .isEqualTo("Ashby");
    }

    @Test
    void rejectsPrivateAddressesUnsupportedHostsAndMalformedUrls() {
        for (String url : new String[] {
                "http://localhost/admin",
                "http://127.0.0.1/jobs",
                "http://192.168.1.10/jobs",
                "http://[::1]/jobs",
                "https://linkedin.com.evil.example/jobs",
                "javascript:alert(1)",
                "https://user:password@linkedin.com/jobs",
                "not a url"
        }) {
            assertThatThrownBy(() -> validator.validateAndGetPlatform(url))
                    .isInstanceOf(BadRequestException.class);
        }
    }

    @Test
    void rejectsRedirectTargetsThatPointToPrivateAddresses() {
        assertThatThrownBy(() -> validator.validateAndGetPlatform(
                "https://www.linkedin.com/redir/redirect?url=http%3A%2F%2F127.0.0.1%2Fadmin"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void permitsSafeRedirectShapedLinksWithoutFollowingThem() {
        assertThat(validator.validateAndGetPlatform(
                "https://www.linkedin.com/redir/redirect?url=https%3A%2F%2Fwww.linkedin.com%2Fjobs"))
                .isEqualTo("LinkedIn");
    }
}
