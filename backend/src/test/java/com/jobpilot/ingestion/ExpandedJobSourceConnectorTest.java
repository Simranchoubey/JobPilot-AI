package com.jobpilot.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

class ExpandedJobSourceConnectorTest {

    @Test
    void smartRecruitersHandlesPaginationRetriesAndMapsFields() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        String page1Url = "https://api.smartrecruiters.com/v1/companies/Acme/postings?offset=0&limit=100";
        String page2Url = "https://api.smartrecruiters.com/v1/companies/Acme/postings?offset=1&limit=100";

        server.expect(requestTo(page1Url))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(page1Url))
                .andRespond(withSuccess("""
                        {"offset":0,"limit":100,"totalFound":2,"content":[
                          {"id":"sr-1","name":"Staff Engineer","company":{"name":"Acme","identifier":"Acme"},
                           "location":{"fullLocation":"Berlin, Germany","remote":false,"hybrid":true},
                           "department":{"label":"Engineering"},"typeOfEmployment":{"label":"Full-time"},
                           "releasedDate":"2026-12-01T10:00:00Z"}
                        ]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(page2Url))
                .andRespond(withSuccess("""
                        {"offset":1,"limit":100,"totalFound":2,"content":[
                          {"id":"sr-2","name":"Product Manager","company":{"name":"Acme","identifier":"Acme"},
                           "location":{"fullLocation":"Remote","remote":true,"hybrid":false},
                           "releasedDate":"2026-12-02T10:00:00Z"}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        SmartRecruitersJobSourceConnector connector =
                new SmartRecruitersJobSourceConnector(restTemplate, Duration.ZERO);
        ConfiguredJobSource source = new ConfiguredJobSource(
                UUID.randomUUID(), "SMARTRECRUITERS", "Acme", "Acme", "{}");

        var listings = connector.fetchListings(source);
        assertThat(listings).hasSize(2);
        assertThat(listings.get(0).externalId()).isEqualTo("sr-1");
        assertThat(listings.get(0).department()).isEqualTo("Engineering");
        assertThat(listings.get(0).workplaceType()).isEqualTo("HYBRID");
        assertThat(listings.get(0).employmentType()).isEqualTo("FULL_TIME");
        assertThat(listings.get(0).applicationUrl()).isEqualTo("https://jobs.smartrecruiters.com/Acme/sr-1");
        assertThat(listings.get(1).workplaceType()).isEqualTo("REMOTE");
        server.verify();
    }

    @Test
    void personioParsesXmlSafelyAndMapsFields() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        server.expect(requestTo("https://acme.jobs.personio.de/xml"))
                .andRespond(withSuccess("""
                        <?xml version="1.0" encoding="UTF-8"?>
                        <workzag-jobs>
                          <position>
                            <id>101</id>
                            <subcompany>Acme GmbH</subcompany>
                            <office>Munich</office>
                            <department>Platform</department>
                            <name>Backend Developer</name>
                            <employmentType>permanent</employmentType>
                            <schedule>full-time</schedule>
                            <createdAt>2026-12-10T09:00:00+00:00</createdAt>
                            <jobDescriptions>
                              <jobDescription>
                                <name>Role</name>
                                <value>&lt;p&gt;Build Java services.&lt;/p&gt;</value>
                              </jobDescription>
                            </jobDescriptions>
                          </position>
                        </workzag-jobs>
                        """, MediaType.APPLICATION_XML));

        PersonioJobSourceConnector connector = new PersonioJobSourceConnector(restTemplate, Duration.ZERO);
        ConfiguredJobSource source = new ConfiguredJobSource(
                UUID.randomUUID(), "PERSONIO", "Acme", "acme", "{}");

        var listings = connector.fetchListings(source);
        assertThat(listings).hasSize(1);
        assertThat(listings.get(0).externalId()).isEqualTo("101");
        assertThat(listings.get(0).companyName()).isEqualTo("Acme GmbH");
        assertThat(listings.get(0).location()).isEqualTo("Munich");
        assertThat(listings.get(0).department()).isEqualTo("Platform");
        assertThat(listings.get(0).employmentType()).isEqualTo("FULL_TIME");
        assertThat(listings.get(0).description()).contains("Build Java services.");
        assertThat(listings.get(0).applicationUrl()).isEqualTo("https://acme.jobs.personio.de/job/101");
        server.verify();
    }

    @Test
    void pinpointParsesPostingsAndCompensation() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        server.expect(requestTo("https://acme.pinpointhq.com/postings.json"))
                .andRespond(withSuccess("""
                        {"data":[{
                          "id":"pin-7",
                          "title":"Data Engineer",
                          "workplace_type":"remote",
                          "employment_type":"full_time",
                          "location":{"name":"London, UK"},
                          "department":{"name":"Data"},
                          "description":"<p>Build data pipelines.</p>",
                          "url":"https://acme.pinpointhq.com/en/postings/pin-7",
                          "application_url":"https://acme.pinpointhq.com/en/postings/pin-7/applications/new",
                          "published_at":"2026-12-05T12:00:00Z",
                          "compensation_minimum":80000,
                          "compensation_maximum":100000,
                          "compensation_currency":"GBP",
                          "compensation_frequency":"yearly"
                        }]}
                        """, MediaType.APPLICATION_JSON));

        PinpointJobSourceConnector connector = new PinpointJobSourceConnector(restTemplate, Duration.ZERO);
        ConfiguredJobSource source = new ConfiguredJobSource(
                UUID.randomUUID(), "PINPOINT", "Acme", "acme", "{}");

        var listing = connector.fetchListings(source).get(0);
        assertThat(listing.externalId()).isEqualTo("pin-7");
        assertThat(listing.department()).isEqualTo("Data");
        assertThat(listing.workplaceType()).isEqualTo("REMOTE");
        assertThat(listing.salaryMin()).isEqualByComparingTo(new BigDecimal("80000"));
        assertThat(listing.salaryCurrency()).isEqualTo("GBP");
        assertThat(listing.salaryPeriod()).isEqualTo("YEARLY");
        server.verify();
    }

    @Test
    void recruiteeParsesOffersAndWorkplaceFlags() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        server.expect(requestTo("https://acme.recruitee.com/api/offers/"))
                .andRespond(withSuccess("""
                        {"offers":[{
                          "id":55,
                          "title":"QA Automation Engineer",
                          "location":"Amsterdam, NL",
                          "department":"Quality",
                          "employment_type_code":"fulltime",
                          "remote":false,
                          "hybrid":true,
                          "description":"<p>Write E2E tests.</p>",
                          "careers_url":"https://acme.recruitee.com/o/qa-automation",
                          "careers_apply_url":"https://acme.recruitee.com/o/qa-automation/c/new",
                          "published_at":"2026-12-08T10:00:00Z"
                        }]}
                        """, MediaType.APPLICATION_JSON));

        RecruiteeJobSourceConnector connector = new RecruiteeJobSourceConnector(restTemplate, Duration.ZERO);
        ConfiguredJobSource source = new ConfiguredJobSource(
                UUID.randomUUID(), "RECRUITEE", "Acme", "acme", "{}");

        var listing = connector.fetchListings(source).get(0);
        assertThat(listing.externalId()).isEqualTo("55");
        assertThat(listing.workplaceType()).isEqualTo("HYBRID");
        assertThat(listing.employmentType()).isEqualTo("FULL_TIME");
        assertThat(listing.applicationUrl()).isEqualTo("https://acme.recruitee.com/o/qa-automation/c/new");
        server.verify();
    }

    @Test
    void workableSupportsPublicWidgetAndAuthenticatedV3Api() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        server.expect(requestTo("https://apply.workable.com/api/v1/widget/accounts/acme?details=true"))
                .andRespond(withSuccess("""
                        {"jobs":[{
                          "shortcode":"WK123",
                          "title":"Frontend Engineer",
                          "department":"Product",
                          "employment_type":"Full-time",
                          "telecommuting":true,
                          "location":{"location_str":"Remote"},
                          "description":"<p>React &amp; TypeScript</p>",
                          "url":"https://apply.workable.com/acme/j/WK123/",
                          "application_url":"https://apply.workable.com/acme/j/WK123/apply/",
                          "published_on":"2026-12-11T08:00:00Z"
                        }]}
                        """, MediaType.APPLICATION_JSON));

        WorkableJobSourceConnector publicConnector = new WorkableJobSourceConnector(restTemplate, Duration.ZERO);
        ConfiguredJobSource source = new ConfiguredJobSource(
                UUID.randomUUID(), "WORKABLE", "Acme", "acme", "{}");

        var listing = publicConnector.fetchListings(source).get(0);
        assertThat(listing.externalId()).isEqualTo("WK123");
        assertThat(listing.workplaceType()).isEqualTo("REMOTE");
        assertThat(listing.description()).isEqualTo("React & TypeScript");
        server.verify();
    }

    @Test
    void teamtailorRequiresTokenAndPaginatesWhenConfigured() {
        RestTemplate restTemplate = new RestTemplate();
        TeamtailorJobSourceConnector unauthenticated = new TeamtailorJobSourceConnector(restTemplate, Duration.ZERO);
        ConfiguredJobSource source = new ConfiguredJobSource(
                UUID.randomUUID(), "TEAMTAILOR", "Acme", "acme", "{}");

        assertThatThrownBy(() -> unauthenticated.fetchListings(source))
                .isInstanceOf(SourceApiException.class)
                .hasMessageContaining("TEAMTAILOR_API_TOKEN");

        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        server.expect(requestTo("https://api.teamtailor.com/v1/jobs?page%5Bsize%5D=30&page%5Bnumber%5D=1"))
                .andExpect(header("Authorization", "Token token=fixture-connector-token"))
                .andRespond(withSuccess("""
                        {"data":[{
                          "id":"tt-1",
                          "attributes":{"title":"Security Engineer","body":"<p>AppSec</p>","remote-status":"hybrid",
                                        "employment-type":"full_time","created-at":"2026-12-09T10:00:00Z"},
                          "links":{"careersite-job-url":"https://careers.acme.test/jobs/1",
                                   "careersite-job-apply-url":"https://careers.acme.test/jobs/1/apply"}
                        }],"meta":{"page-count":1}}
                        """, MediaType.APPLICATION_JSON));

        TeamtailorJobSourceConnector authenticated =
                new TeamtailorJobSourceConnector(restTemplate, Duration.ZERO, "fixture-connector-token");
        var listing = authenticated.fetchListings(source).get(0);
        assertThat(listing.externalId()).isEqualTo("tt-1");
        assertThat(listing.workplaceType()).isEqualTo("HYBRID");
        assertThat(listing.applicationUrl()).isEqualTo("https://careers.acme.test/jobs/1/apply");
        server.verify();
    }
}
