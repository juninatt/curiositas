package se.pbt.historyrefinery.dataset;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import se.pbt.historyrefinery.api.DatasetApi;
import se.pbt.historyrefinery.api.model.CenturyCountDto;
import se.pbt.historyrefinery.api.model.ChangeDto;
import se.pbt.historyrefinery.api.model.ChangeFeedDto;
import se.pbt.historyrefinery.api.model.ChangeSourceDto;
import se.pbt.historyrefinery.api.model.ChangeTypeDto;
import se.pbt.historyrefinery.api.model.CountryCountDto;
import se.pbt.historyrefinery.api.model.DatasetSnapshotDto;
import se.pbt.historyrefinery.api.model.DatasetStatisticsDto;
import se.pbt.historyrefinery.api.model.GenderCountDto;
import se.pbt.historyrefinery.api.model.GenderDto;
import se.pbt.historyrefinery.api.model.RecordTypeDto;
import se.pbt.historyrefinery.person.ChangeType;
import se.pbt.historyrefinery.person.PersonMapper;
import se.pbt.historyrefinery.person.PersonRevision;
import se.pbt.historyrefinery.web.DatasetETag;

import java.time.ZoneOffset;

/**
 * Serves the dataset endpoints described in the OpenAPI contract, for clients that keep their own
 * copy of the data. Paths and models come from the generated {@link DatasetApi}.
 */
@RestController
public class DatasetController implements DatasetApi {

    private final DatasetService service;
    private final DatasetETag datasetETag;

    /**
     * Creates the controller.
     *
     * @param service     reads the whole dataset
     * @param datasetETag makes the ETag of the snapshot
     */
    public DatasetController(DatasetService service, DatasetETag datasetETag) {
        this.service = service;
        this.datasetETag = datasetETag;
    }

    /**
     * Returns the changes after the given version. A deletion only names the person, since there
     * is nothing left to show.
     */
    @Override
    public ResponseEntity<ChangeFeedDto> listChanges(Long after, Integer limit) {
        DatasetService.Changes changes = service.changesAfter(after, limit);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ChangeFeedDto(changes.changes().stream().map(DatasetController::toDto).toList(),
                        changes.version(), changes.hasMore()));
    }

    /** Converts one change to a person. */
    private static ChangeDto toDto(PersonRevision revision) {
        return new ChangeDto(
                revision.getSequenceNumber(),
                RecordTypeDto.PERSON,
                revision.getPersonId(),
                ChangeTypeDto.valueOf(revision.getChangeType().name()),
                ChangeSourceDto.valueOf(revision.getSource().name()),
                revision.getChangedAt().atOffset(ZoneOffset.UTC))
                .person(revision.getChangeType() == ChangeType.DELETED ? null : PersonMapper.toDto(revision));
    }

    /**
     * Returns every person with the version of the dataset they belong to, tagged with exactly that
     * version. Spring answers 304 when the client already has it.
     */
    @Override
    public ResponseEntity<DatasetSnapshotDto> getSnapshot(String ifNoneMatch) {
        DatasetService.Snapshot snapshot = service.snapshot();
        return ResponseEntity.ok()
                .eTag(datasetETag.of(snapshot.version()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(new DatasetSnapshotDto(snapshot.version(),
                        snapshot.persons().stream().map(PersonMapper::toDto).toList()));
    }

    /**
     * Returns the counts of the persons in the dataset, tagged with exactly the version counted.
     * Spring answers 304 when the client already has it.
     */
    @Override
    public ResponseEntity<DatasetStatisticsDto> getStatistics(String ifNoneMatch) {
        DatasetStatistics statistics = service.statistics();
        return ResponseEntity.ok()
                .eTag(datasetETag.of(statistics.version()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(new DatasetStatisticsDto(statistics.version(), statistics.persons(),
                        statistics.byGender().entrySet().stream()
                                .map(gender -> new GenderCountDto(GenderDto.valueOf(gender.getKey().name()),
                                        Math.toIntExact(gender.getValue())))
                                .toList(),
                        statistics.byBirthCountry().entrySet().stream()
                                .map(country -> new CountryCountDto(PersonMapper.toCountry(country.getKey()),
                                        Math.toIntExact(country.getValue())))
                                .toList(),
                        Math.toIntExact(statistics.withoutBirthCountry()),
                        statistics.byBirthCentury().entrySet().stream()
                                .map(century -> new CenturyCountDto(century.getKey(), centuryText(century.getKey()),
                                        Math.toIntExact(century.getValue())))
                                .toList(),
                        Math.toIntExact(statistics.withoutBirth())));
    }

    /**
     * Writes a century as text, such as "18th century" or "1st century BC".
     *
     * @param century the century, negative before Christ
     * @return the text
     */
    static String centuryText(int century) {
        int number = Math.abs(century);
        String suffix = switch (number % 100) {
            case 11, 12, 13 -> "th";
            default -> switch (number % 10) {
                case 1 -> "st";
                case 2 -> "nd";
                case 3 -> "rd";
                default -> "th";
            };
        };
        return number + suffix + " century" + (century < 0 ? " BC" : "");
    }
}
