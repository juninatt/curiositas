package se.pbt.historyrefinery.dataset;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import se.pbt.historyrefinery.person.ChangeType;
import se.pbt.historyrefinery.person.Gender;
import se.pbt.historyrefinery.person.Person;
import se.pbt.historyrefinery.security.SecurityConfig;
import se.pbt.historyrefinery.web.DatasetETag;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.LIST;
import static org.mockito.BDDMockito.given;
import static se.pbt.historyrefinery.person.StoredPersons.stored;
import static se.pbt.historyrefinery.person.StoredPersons.storedRevision;

/**
 * Verifies the dataset endpoints at the HTTP level: open to everyone, with persons in the same form
 * as the person endpoints, and the paging the contract describes. The service is replaced by a mock.
 */
@WebMvcTest(DatasetController.class)
@Import({SecurityConfig.class, DatasetETag.class})
@TestPropertySource(properties = {"curiositas.admin.password=test-password", "curiositas.release=test"})
class DatasetControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private DatasetService service;

    /** Returns the version and every person, with derived values, without logging in. */
    @Test
    void returnsSnapshot() {
        Person bonny = stored(new Person("Anne Bonny", Gender.FEMALE), UUID.randomUUID(), 0);
        given(service.snapshot()).willReturn(new DatasetService.Snapshot(57, List.of(bonny)));

        assertThat(mvc.get().uri("/api/v1/snapshot"))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .hasPathSatisfying("$.version", version -> assertThat(version).asNumber().isEqualTo(57))
                .hasPathSatisfying("$.persons[*].name", names -> assertThat(names).asInstanceOf(LIST)
                        .containsExactly("Anne Bonny"))
                .hasPathSatisfying("$.persons[0].createdAt", time -> assertThat(time).asString()
                        .isEqualTo("2026-10-09T12:00:00Z"));
    }

    /** Tags the snapshot with exactly its version, and answers 304 when the client already has it. */
    @Test
    void tagsSnapshotWithItsVersion() {
        given(service.snapshot()).willReturn(new DatasetService.Snapshot(57, List.of()));

        assertThat(mvc.get().uri("/api/v1/snapshot"))
                .hasStatusOk()
                .hasHeader("ETag", "\"57-test\"");
        assertThat(mvc.get().uri("/api/v1/snapshot").header("If-None-Match", "\"57-test\""))
                .hasStatus(HttpStatus.NOT_MODIFIED)
                .body().isEmpty();
        assertThat(mvc.get().uri("/api/v1/snapshot").header("If-None-Match", "\"57-0.1.0\""))
                .as("a tag from another release")
                .hasStatusOk();
    }

    /**
     * Returns the counts with country names and century texts, tagged with the version counted,
     * and answers 304 when the client already has it.
     */
    @Test
    void returnsStatistics() {
        given(service.statistics()).willReturn(new DatasetStatistics(57, 3,
                Map.of(Gender.FEMALE, 2L, Gender.MALE, 1L), Map.of("IT", 2L), 1, Map.of(-1, 3L), 0));

        assertThat(mvc.get().uri("/api/v1/statistics"))
                .hasStatusOk()
                .hasHeader("ETag", "\"57-test\"")
                .bodyJson()
                .hasPathSatisfying("$.persons", persons -> assertThat(persons).asNumber().isEqualTo(3))
                .hasPathSatisfying("$.byBirthCountry[0].country.name", name -> assertThat(name).asString()
                        .isEqualTo("Italy"))
                .hasPathSatisfying("$.byBirthCentury[0].display", text -> assertThat(text).asString()
                        .isEqualTo("1st century BC"))
                .hasPathSatisfying("$.withoutBirthCountry", without -> assertThat(without).asNumber().isEqualTo(1));
        assertThat(mvc.get().uri("/api/v1/statistics").header("If-None-Match", "\"57-test\""))
                .hasStatus(HttpStatus.NOT_MODIFIED);
    }

    /** Writes centuries with the right English ordinal, before and after Christ. */
    @Test
    void writesCenturies() {
        assertThat(List.of(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, -1, -2))
                .map(DatasetController::centuryText)
                .containsExactly("1st century", "2nd century", "3rd century", "4th century", "11th century",
                        "12th century", "13th century", "21st century", "22nd century", "23rd century",
                        "1st century BC", "2nd century BC");
    }

    /** Returns the changes with the version reached and whether more wait; a deletion only names the person. */
    @Test
    void returnsChanges() {
        UUID id = UUID.randomUUID();
        Person bonny = stored(new Person("Anne Bonny", Gender.FEMALE), id, 0);
        given(service.changesAfter(57, 100)).willReturn(new DatasetService.Changes(List.of(
                storedRevision(58, bonny, 1, ChangeType.CREATED),
                storedRevision(59, bonny, 2, ChangeType.DELETED)), 59, true));

        assertThat(mvc.get().uri("/api/v1/changes?after=57"))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .bodyJson()
                .hasPathSatisfying("$.version", version -> assertThat(version).asNumber().isEqualTo(59))
                .hasPathSatisfying("$.hasMore", more -> assertThat(more).asBoolean().isTrue())
                .hasPathSatisfying("$.changes[*].recordType", types -> assertThat(types).asInstanceOf(LIST)
                        .containsExactly("PERSON", "PERSON"))
                .hasPathSatisfying("$.changes[0].person.name", name -> assertThat(name).asString()
                        .isEqualTo("Anne Bonny"))
                .hasPathSatisfying("$.changes[1].id", changed -> assertThat(changed).asString()
                        .isEqualTo(id.toString()))
                .doesNotHavePath("$.changes[1].person");
    }

    /** Asks for every change from the start, 100 at a time, when the client gives nothing else. */
    @Test
    void startsFromTheBeginningByDefault() {
        given(service.changesAfter(0, 100)).willReturn(new DatasetService.Changes(List.of(), 0, false));

        assertThat(mvc.get().uri("/api/v1/changes")).hasStatusOk();
    }

    /** Answers 400 for a version beyond the latest, telling the client to load the snapshot again. */
    @Test
    void answersBadRequestForVersionAhead() {
        given(service.changesAfter(99, 100)).willThrow(new VersionAheadException(99, 57));

        assertThat(mvc.get().uri("/api/v1/changes?after=99"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .hasPathSatisfying("$.detail", detail -> assertThat(detail).asString()
                        .contains("/api/v1/snapshot"));
    }

    /** Answers 400 for paging outside the limits in the contract. */
    @Test
    void answersBadRequestForInvalidPaging() {
        assertThat(mvc.get().uri("/api/v1/changes?after=-1")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.get().uri("/api/v1/changes?limit=1001")).hasStatus(HttpStatus.BAD_REQUEST);
    }
}
