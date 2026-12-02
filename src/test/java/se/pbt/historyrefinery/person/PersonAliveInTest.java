package se.pbt.historyrefinery.person;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import se.pbt.historyrefinery.TestcontainersConfiguration;
import se.pbt.historyrefinery.date.HistoricalDate;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies which persons may have been alive in a year, against the real database: uncertainty
 * widens a life, and a person without both birth and death counts only for the years of their
 * floruit, since a lifespan is never guessed.
 */
@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class PersonAliveInTest {

    @Autowired
    private PersonRepository repository;

    /** Stores persons whose dates are exact, uncertain, partly unknown or only a floruit. */
    @BeforeEach
    void storePersons() {
        repository.deleteAll();
        repository.saveAll(List.of(
                person("Julius Caesar", new HistoricalDate(-99, 7, null, 0), new HistoricalDate(-43, 3, 15, 0), null),
                person("Seneca", new HistoricalDate(-3, null, null, 5), new HistoricalDate(65, 4, 12, 0), null),
                person("Boudica", new HistoricalDate(30, null, null, 5), new HistoricalDate(62, null, null, 1), null),
                person("Anne Bonny", new HistoricalDate(1697, null, null, 5), null, null),
                person("Calico Jack", null, null, new HistoricalDate(1718, null, null, 2)),
                person("Nobody Known", null, null, null)));
        repository.flush();
    }

    /**
     * Lists the persons who may have been alive in the year: Caesar from his birth to his death,
     * Seneca from five years before his likely birth, Boudica until a year after her likely death,
     * and Calico Jack only around his floruit. Anne Bonny, without a known death, never counts.
     */
    @ParameterizedTest(name = "alive in {0}: {1}")
    @CsvSource(delimiter = '|', textBlock = """
            -100 |
             -99 | Julius Caesar
             -44 | Julius Caesar
             -43 | Julius Caesar
             -42 |
              -8 | Seneca
              -9 |
              25 | Boudica, Seneca
              63 | Boudica, Seneca
              64 | Seneca
              66 |
            1700 |
            1716 | Calico Jack
            1720 | Calico Jack
            1721 |
            """)
    void listsPersonsWhoMayHaveBeenAlive(int year, String expected) {
        List<String> names = repository.findAll(
                        PersonSpecifications.matching(new PersonFilter(null, null, null, year)), Sort.by("name"))
                .stream().map(Person::getName).toList();

        assertThat(names).isEqualTo(expected == null ? List.of() : Arrays.asList(expected.split(", ")));
    }

    /** Creates a person with the given dates. */
    private static Person person(String name, HistoricalDate birth, HistoricalDate death, HistoricalDate floruit) {
        Person person = new Person(name, Gender.UNKNOWN);
        person.setBirth(birth);
        person.setDeath(death);
        person.setFloruit(floruit);
        return person;
    }
}
