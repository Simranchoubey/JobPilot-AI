package com.jobpilot.ingestion;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;

class JobSourceConnectorTest {

    private static final ConfiguredJobSource SOURCE = new ConfiguredJobSource(
            UUID.randomUUID(), "GREENHOUSE", "Acme Corp", "acme", "{}");
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void greenhouseFetchesBoardListingsAndMapsTheDocumentedFields() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        String endpoint = "https://boards-api.greenhouse.io/v1/boards/acme/jobs?content=true";
        server.expect(requestTo(endpoint))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("temporary"));
        server.expect(requestTo(endpoint))
                .andRespond(withSuccess("""
                        {"jobs":[{"id":42,"title":"Platform Engineer","location":{"name":"Remote"},
                          "absolute_url":"https://boards.greenhouse.io/acme/jobs/42",
                                                                                                        "content":"<p>Build &amp; ship services</p>"}]}
                        """, MediaType.APPLICATION_JSON));

        GreenhouseJobSourceConnector connector = new GreenhouseJobSourceConnector(restTemplate, Duration.ZERO);
        JobListing listing = connector.fetchListings(SOURCE).get(0);

        assertThat(listing.externalId()).isEqualTo("42");
        assertThat(listing.title()).isEqualTo("Platform Engineer");
        assertThat(listing.companyName()).isEqualTo("Acme Corp");
        assertThat(listing.location()).isEqualTo("Remote");
        assertThat(listing.description()).isEqualTo("Build & ship services");
        assertThat(listing.applicationUrl()).isEqualTo("https://boards.greenhouse.io/acme/jobs/42");
        assertThat(listing.postedAt()).isNull();
        server.verify();
    }

    @Test
    void leverFollowsOffsetPaginationAndMapsCategoriesAndApplyUrl() throws Exception {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        ConfiguredJobSource leverSource = new ConfiguredJobSource(
                UUID.randomUUID(), "LEVER", "Acme Corp", "acme", "{}");
        ArrayNode firstPage = objectMapper.createArrayNode();
        for (int index = 0; index < 100; index++) {
            firstPage.add(leverRecord("job-" + index, "Backend Engineer", "Full-time"));
        }
        ArrayNode secondPage = objectMapper.createArrayNode();
        secondPage.add(leverRecord("job-last", "Data Engineer", "Internship"));
        server.expect(requestTo("https://api.lever.co/v0/postings/acme?mode=json&skip=0&limit=100"))
                .andRespond(withSuccess(objectMapper.writeValueAsString(firstPage), MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.lever.co/v0/postings/acme?mode=json&skip=100&limit=100"))
                .andRespond(withSuccess(objectMapper.writeValueAsString(secondPage), MediaType.APPLICATION_JSON));

        LeverJobSourceConnector connector = new LeverJobSourceConnector(restTemplate, Duration.ZERO);
        var listings = connector.fetchListings(leverSource);

        assertThat(listings).hasSize(101);
        assertThat(listings.get(0).employmentType()).isEqualTo("FULL_TIME");
        assertThat(listings.get(0).workplaceType()).isEqualTo("REMOTE");
        assertThat(listings.get(0).applicationUrl()).isEqualTo("https://jobs.lever.co/acme/job-0/apply");
        assertThat(listings.get(100).employmentType()).isEqualTo("INTERNSHIP");
        server.verify();
    }

    @Test
    void ashbyMapsPublishedAtAndUsesThePostingUrlWhenNoIdIsPresent() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        server.expect(requestTo("https://api.ashbyhq.com/posting-api/job-board/acme?includeCompensation=true"))
                .andRespond(withSuccess("""
                        {"apiVersion":"1","jobs":[{"title":"Product Designer","location":"New York, NY",
                          "workplaceType":"Hybrid","employmentType":"FullTime",
                          "descriptionPlain":"Design product workflows.",
                          "publishedAt":"2026-11-02T08:30:00Z",
                          "jobUrl":"https://jobs.ashbyhq.com/acme/design","applyUrl":"https://jobs.ashbyhq.com/acme/design/apply"}]}
                        """, MediaType.APPLICATION_JSON));

        AshbyJobSourceConnector connector = new AshbyJobSourceConnector(restTemplate, Duration.ZERO);
        ConfiguredJobSource ashbySource = new ConfiguredJobSource(
                UUID.randomUUID(), "ASHBY", "Acme Corp", "acme", "{}");
        JobListing listing = connector.fetchListings(ashbySource).get(0);

        assertThat(listing.externalId()).isEqualTo("https://jobs.ashbyhq.com/acme/design");
        assertThat(listing.location()).isEqualTo("New York, NY");
        assertThat(listing.workplaceType()).isEqualTo("HYBRID");
        assertThat(listing.employmentType()).isEqualTo("FULL_TIME");
        assertThat(listing.applicationUrl()).isEqualTo("https://jobs.ashbyhq.com/acme/design/apply");
        assertThat(listing.postedAt()).hasToString("2026-11-02T08:30:00Z");
        server.verify();
    }

    @Test
    void workdayFetchesPaginatedCxsPostingsAndMapsJobs() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
        String cxsUrl = "https://acme.wd5.myworkdayjobs.com/wday/cxs/acme/External/jobs";
        server.expect(requestTo(cxsUrl))
                .andRespond(withSuccess("""
                        {"total":2,"jobPostings":[{"title":"Cloud Engineer","externalPath":"/job/Cloud-Engineer_R1",
                          "locationsText":"Bengaluru, India","bulletFields":["R1"],"postedOn":"Posted Today"}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(cxsUrl))
                .andRespond(withSuccess("""
                        {"total":2,"jobPostings":[{"title":"Site Reliability Engineer","externalPath":"/job/SRE_R2",
                          "locationsText":"Remote","bulletFields":["R2"],"remoteType":"Remote"}]}
                        """, MediaType.APPLICATION_JSON));

        WorkdayJobSourceConnector connector = new WorkdayJobSourceConnector(restTemplate, Duration.ZERO);
        ConfiguredJobSource workdaySource = new ConfiguredJobSource(
                UUID.randomUUID(), "WORKDAY", "Acme", "acme/External",
                "https://acme.wd5.myworkdayjobs.com/External", "{}");
        var listings = connector.fetchListings(workdaySource);

        assertThat(listings).hasSize(2);
        assertThat(listings.get(0).externalId()).isEqualTo("R1");
        assertThat(listings.get(0).applicationUrl())
                .isEqualTo("https://acme.wd5.myworkdayjobs.com/External/job/Cloud-Engineer_R1");
        assertThat(listings.get(1).workplaceType()).isEqualTo("REMOTE");
        server.verify();
    }

    @Test
    void linkedinConnectorRefusesUnauthenticatedScraping() {
        LinkedInJobSourceConnector connector = new LinkedInJobSourceConnector(Duration.ZERO);
        ConfiguredJobSource linkedinSource = new ConfiguredJobSource(
                UUID.randomUUID(), "LINKEDIN", "LinkedIn", "linkedin", "{}");
        assertThatThrownBy(() -> connector.fetchListings(linkedinSource))
                .isInstanceOf(SourceApiException.class)
                .hasMessageContaining("official LinkedIn Partner API credentials");
    }

    private com.fasterxml.jackson.databind.node.ObjectNode leverRecord(String id, String title, String commitment) {
        var record = objectMapper.createObjectNode()
                .put("id", id)
                .put("text", title)
                .put("hostedUrl", "https://jobs.lever.co/acme/" + id)
                .put("applyUrl", "https://jobs.lever.co/acme/" + id + "/apply")
                .put("descriptionPlain", "Build and operate systems.")
                .put("workplaceType", "remote");
        record.putObject("categories")
                .put("location", "Remote")
                .put("commitment", commitment);
        return record;
    }
}