package se.pbt.historyrefinery.dataset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import se.pbt.historyrefinery.date.HistoricalDate;
import se.pbt.historyrefinery.person.Gender;
import se.pbt.historyrefinery.person.Person;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the counts of the dataset: by gender, by birth country and by century, with unknown
 * values counted apart so every count adds up to the total.
 */
class DatasetStatisticsTest {

    /** Counts a small set of Romans and pirates in every way, with the largest counts first. */
    @Test
    void countsPersons() {
        DatasetStatistics statistics = DatasetStatistics.of(57, List.of(
                person("Julius Caesar", Gender.MALE, "IT", new HistoricalDate(-99, 7, null, 0)),
                person("Augustus", Gender.MALE, "IT", new HistoricalDate(-62, 9, 23, 0)),
                person("Boudica", Gender.FEMALE, null, new HistoricalDate(30, null, null, 5)),
                person("Anne Bonny", Gender.FEMALE, "IE", new HistoricalDate(1697, null, null, 5)),
                person("Edward Teach", Gender.MALE, "GB", null)));

        assertThat(statistics.version()).isEqualTo(57);
        assertThat(statistics.persons()).isEqualTo(5);
        assertThat(statistics.byGender()).containsExactly(Map.entry(Gender.MALE, 3L), Map.entry(Gender.FEMALE, 2L));
        assertThat(statistics.byBirthCountry()).containsExactly(
                Map.entry("IT", 2L), Map.entry("GB", 1L), Map.entry("IE", 1L));
        assertThat(statistics.withoutBirthCountry()).isEqualTo(1);
        assertThat(statistics.byBirthCentury()).containsExactly(
                Map.entry(-1, 2L), Map.entry(1, 1L), Map.entry(17, 1L));
        assertThat(statistics.withoutBirth()).isEqualTo(1);
    }

    /** Counts an empty dataset as zero everywhere. */
    @Test
    void countsEmptyDataset() {
        DatasetStatistics statistics = DatasetStatistics.of(0, List.of());

        assertThat(statistics.persons()).isZero();
        assertThat(statistics.byGender()).isEmpty();
        assertThat(statistics.byBirthCountry()).isEmpty();
        assertThat(statistics.byBirthCentury()).isEmpty();
    }

    /**
     * Numbers centuries as historians do, without a century 0: the years 1 to 100 are the 1st
     * century, and 100 BC to 1 BC, astronomical years -99 to 0, the 1st century BC.
     */
    @ParameterizedTest(name = "year {0} is in century {1}")
    @CsvSource({"1, 1", "100, 1", "101, 2", "1697, 17", "1700, 17", "1701, 18", "2000, 20",
            "0, -1", "-43, -1", "-99, -1", "-100, -2", "-199, -2", "-200, -3"})
    void numbersCenturies(int year, int century) {
        assertThat(DatasetStatistics.century(year)).isEqualTo(century);
    }

    /** Creates a person. */
    private static Person person(String name, Gender gender, String birthCountry, HistoricalDate birth) {
        Person person = new Person(name, gender);
        person.setBirthCountry(birthCountry);
        person.setBirth(birth);
        return person;
    }
}
