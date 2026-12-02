package se.pbt.historyrefinery.person;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import se.pbt.historyrefinery.api.PersonsApi;
import se.pbt.historyrefinery.api.model.GenderDto;
import se.pbt.historyrefinery.api.model.PersonDto;
import se.pbt.historyrefinery.api.model.PersonInputDto;
import se.pbt.historyrefinery.api.model.PersonPageDto;
import se.pbt.historyrefinery.api.model.PersonRevisionListDto;
import se.pbt.historyrefinery.web.DatasetETag;

import java.net.URI;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Serves the person endpoints described in the OpenAPI contract. Paths, parameters and models
 * come from the generated {@link PersonsApi}, so this class cannot drift from the contract.
 *
 * <p>Every successful response is sent as {@code application/json}, even to a client that only
 * accepts {@code application/problem+json}, so a result is never labelled as an error.
 */
@RestController
public class PersonController implements PersonsApi {

    /**
     * The only accepted form of {@code If-Match}: a strong ETag holding a version, such as "3".
     * Weak ETags and "*" are rejected, since they cannot prove which version the client read.
     */
    private static final Pattern VERSION_ETAG = Pattern.compile("^\"(\\d{1,18})\"$");

    private final PersonService service;
    private final DatasetETag datasetETag;

    /**
     * Creates the controller.
     *
     * @param service     reads and changes persons
     * @param datasetETag makes the ETags of responses that show many persons
     */
    public PersonController(PersonService service, DatasetETag datasetETag) {
        this.service = service;
        this.datasetETag = datasetETag;
    }

    /**
     * Returns one page of the persons that meet the filters, in the order asked for, tagged with the
     * version of the dataset. The version is read first, so the tag is never newer than the page;
     * Spring answers 304 when the client already has it.
     */
    @Override
    public ResponseEntity<PersonPageDto> listPersons(Integer page, Integer size, GenderDto gender,
                                                     String birthCountry, String name, Integer aliveIn,
                                                     String sort, String ifNoneMatch) {
        String eTag = datasetETag.of(service.version());
        PersonFilter filter = new PersonFilter(gender == null ? null : Gender.valueOf(gender.name()),
                birthCountry, name, aliveIn);
        return ResponseEntity.ok()
                .eTag(eTag)
                .contentType(MediaType.APPLICATION_JSON)
                .body(PersonMapper.toDto(service.list(filter, PersonOrder.parse(sort), page, size)));
    }

    /**
     * Returns one person, with its version as ETag so a later replacement can detect conflicts.
     * Spring answers 304 when the client already has that version.
     */
    @Override
    public ResponseEntity<PersonDto> getPerson(UUID id, String ifNoneMatch) {
        Person person = service.get(id);
        return ResponseEntity.ok()
                .eTag(eTag(person))
                .contentType(MediaType.APPLICATION_JSON)
                .body(PersonMapper.toDto(person));
    }

    /** Returns every revision of a person, oldest first, also for a deleted person. */
    @Override
    public ResponseEntity<PersonRevisionListDto> listPersonRevisions(UUID id) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(PersonMapper.toDto(id, service.revisions(id)));
    }

    /**
     * Creates a person and answers 201 with its URL in {@code Location} and its version as ETag,
     * so the client can read or replace it without searching for it.
     */
    @Override
    public ResponseEntity<PersonDto> createPerson(PersonInputDto personInputDto) {
        Person person = service.create(PersonMapper.toNewPerson(personInputDto));
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}")
                .buildAndExpand(person.getId())
                .toUri();
        return ResponseEntity.created(location)
                .eTag(eTag(person))
                .contentType(MediaType.APPLICATION_JSON)
                .body(PersonMapper.toDto(person));
    }

    /**
     * Replaces a person if {@code If-Match} names its current version, and answers with the new
     * version as ETag. This keeps two clients from overwriting each other's changes.
     */
    @Override
    public ResponseEntity<PersonDto> replacePerson(UUID id, PersonInputDto personInputDto, String ifMatch) {
        long expectedVersion = versionFrom(ifMatch);
        Person person = service.replace(id, expectedVersion, stored -> PersonMapper.copyInput(personInputDto, stored));
        return ResponseEntity.ok()
                .eTag(eTag(person))
                .contentType(MediaType.APPLICATION_JSON)
                .body(PersonMapper.toDto(person));
    }

    /**
     * Deletes a person and answers 204, since there is nothing left to return.
     *
     * <p>Mapped here instead of in the generated interface, which only lets clients accepting
     * {@code application/problem+json} call it, since that is the only media type among the
     * responses. A response without a body must not depend on what the client accepts.
     */
    @Override
    @DeleteMapping(PersonsApi.PATH_DELETE_PERSON)
    public ResponseEntity<Void> deletePerson(UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    /** Returns the person's version as ETag value; Spring adds the surrounding quotes. */
    private static String eTag(Person person) {
        return String.valueOf(person.getVersion());
    }

    /**
     * Reads the version from {@code If-Match}. A missing header is answered with 428, since the
     * client must prove which version it read; an unusable one with 412, since it cannot match.
     */
    private static long versionFrom(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED,
                    "If-Match is required; send the ETag from the latest read of the person");
        }
        Matcher matcher = VERSION_ETAG.matcher(ifMatch.trim());
        if (!matcher.matches()) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_FAILED,
                    "If-Match must be the ETag from a read of the person, such as \"3\"");
        }
        return Long.parseLong(matcher.group(1));
    }
}
