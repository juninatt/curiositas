package se.pbt.historyrefinery.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import se.pbt.historyrefinery.person.PersonController;
import se.pbt.historyrefinery.person.PersonFilter;
import se.pbt.historyrefinery.person.PersonOrder;
import se.pbt.historyrefinery.person.PersonService;
import se.pbt.historyrefinery.web.DatasetETag;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;

/**
 * Verifies how the API answers web pages on other sites: they may read, see the ETag and ask for
 * 304, but never write, since a write would need the admin's password in a page anyone can open.
 */
@WebMvcTest(PersonController.class)
@Import({SecurityConfig.class, DatasetETag.class})
@TestPropertySource(properties = {"curiositas.admin.password=test-password", "curiositas.release=test"})
class CorsTest {

    private static final String OTHER_SITE = "https://conspectus.example";
    private static final String PERSON = "/api/v1/persons/7f1c8a52-0d1e-4f4b-9a7e-3c2b1d0e9f8a";

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private PersonService service;

    /** Lets a page on any site read, and lets it see the ETag it needs to ask for 304 later. */
    @Test
    void letsOtherSitesRead() {
        given(service.version()).willReturn(57L);
        given(service.list(PersonFilter.NONE, PersonOrder.BY_NAME, 0, 20)).willReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(mvc.get().uri("/api/v1/persons").header(HttpHeaders.ORIGIN, OTHER_SITE))
                .hasStatusOk()
                .hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "*")
                .headers().satisfies(headers -> assertThat(headers.get(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS))
                        .as("readable headers").contains(HttpHeaders.ETAG));
    }

    /**
     * Answers the browser's check before a read that sends If-None-Match, which a browser only
     * allows when the API says so.
     */
    @Test
    void allowsReadingWithIfNoneMatch() {
        assertThat(mvc.options().uri("/api/v1/persons")
                .header(HttpHeaders.ORIGIN, OTHER_SITE)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "if-none-match"))
                .hasStatusOk()
                .hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "*")
                .headers().satisfies(headers -> {
                    assertThat(headers.getAccessControlAllowMethods()).extracting(Object::toString)
                            .containsExactlyInAnyOrder("GET", "HEAD");
                    assertThat(headers.getAccessControlAllowHeaders()).anySatisfy(header ->
                            assertThat(header).isEqualToIgnoringCase(HttpHeaders.IF_NONE_MATCH));
                });
    }

    /** Refuses the browser's check before a write from another site, so the browser never sends it. */
    @Test
    void refusesWritesFromOtherSitesBeforeTheyAreSent() {
        assertThat(mvc.options().uri(PERSON)
                .header(HttpHeaders.ORIGIN, OTHER_SITE)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "DELETE"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    /** Refuses a write from another site even with the right password, and changes nothing. */
    @Test
    void refusesWritesFromOtherSitesWithCredentials() {
        assertThat(mvc.delete().uri(PERSON)
                .header(HttpHeaders.ORIGIN, OTHER_SITE)
                .with(httpBasic("admin", "test-password")))
                .hasStatus(HttpStatus.FORBIDDEN);
        verify(service, never()).delete(any(UUID.class));
    }

    /** Leaves writes from the API's own site, such as Swagger UI, to the usual login. */
    @Test
    void allowsWritesFromOwnSite() {
        assertThat(mvc.delete().uri(PERSON)
                .header(HttpHeaders.ORIGIN, "http://localhost")
                .with(httpBasic("admin", "test-password")))
                .hasStatus(HttpStatus.NO_CONTENT);
    }

    /** Adds no browser headers to requests that do not come from a web page, such as curl. */
    @Test
    void leavesOtherClientsAlone() {
        given(service.list(PersonFilter.NONE, PersonOrder.BY_NAME, 0, 20)).willReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(mvc.get().uri("/api/v1/persons"))
                .hasStatusOk()
                .doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }
}
