package se.pbt.historyrefinery.person;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import se.pbt.historyrefinery.TestcontainersConfiguration;
import se.pbt.historyrefinery.date.HistoricalDate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies the orders of the person list against the real database: dates by year, month and day,
 * unknown dates last in both directions, and ties broken by name so pages never overlap.
 */
@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class PersonOrderTest {

    @Autowired
    private PersonRepository repository;

    /**
     * Stores persons born before Christ and in 1697 with different precisions, and one with an
     * unknown birth. Two persons share a date of death, to show how ties are broken.
     */
    @BeforeEach
    void storePersons() {
        repository.deleteAll();
        repository.saveAll(List.of(
                person("Julius Caesar", new HistoricalDate(-99, 7, null, 0), new HistoricalDate(-43, 3, 15, 0)),
                person("Augustus", new HistoricalDate(-62, 9, 23, 0), new HistoricalDate(14, 8, 19, 0)),
                person("Livia", new HistoricalDate(-57, null, null, 1), new HistoricalDate(29, 9, 28, 0)),
                person("Anne Bonny", new HistoricalDate(1697, null, null, 5), null),
                person("Mary Read", new HistoricalDate(1697, 3, null, 0), new HistoricalDate(1721, 4, 28, 0)),
                person("Calico Jack", new HistoricalDate(1697, 3, 8, 0), new HistoricalDate(1721, 4, 28, 0)),
                person("Nobody Known", null, null)));
        repository.flush();
    }

    /**
     * Orders births by year, month and day, so a date known only to the month or year comes after
     * the more precise dates of the same month or year, and an unknown birth comes last.
     */
    @Test
    void ordersByBirth() {
        assertThat(names("birth")).containsExactly(
                "Julius Caesar", "Augustus", "Livia", "Calico Jack", "Mary Read", "Anne Bonny", "Nobody Known");
    }

    /** Reverses the known births, but still puts the unknown birth last. */
    @Test
    void ordersByBirthDescending() {
        assertThat(names("-birth")).containsExactly(
                "Calico Jack", "Mary Read", "Anne Bonny", "Livia", "Augustus", "Julius Caesar", "Nobody Known");
    }

    /** Breaks ties by name, so persons with the same date always come in the same order. */
    @Test
    void breaksTiesByName() {
        assertThat(names("death")).containsExactly(
                "Julius Caesar", "Augustus", "Livia", "Calico Jack", "Mary Read", "Anne Bonny", "Nobody Known");
    }

    /** Orders by name in both directions. */
    @Test
    void ordersByName() {
        assertThat(names("name")).startsWith("Anne Bonny", "Augustus");
        assertThat(names("-name")).startsWith("Nobody Known", "Mary Read");
    }

    /** Reads the orders the API accepts. */
    @Test
    void readsOrders() {
        assertThat(PersonOrder.parse("name")).isEqualTo(PersonOrder.BY_NAME);
        assertThat(PersonOrder.parse("-birth")).isEqualTo(new PersonOrder(PersonOrder.By.BIRTH, true));
        assertThat(PersonOrder.parse("death")).isEqualTo(new PersonOrder(PersonOrder.By.DEATH, false));
    }

    /** Refuses orders the API does not have. */
    @ParameterizedTest
    @ValueSource(strings = {"age", "--name", "-", ""})
    void refusesUnknownOrders(String value) {
        assertThatThrownBy(() -> PersonOrder.parse(value)).isInstanceOf(IllegalArgumentException.class);
    }

    /** Returns every name in the given order. */
    private List<String> names(String order) {
        return repository.findAll(PersonSpecifications.matching(PersonFilter.NONE),
                        PageRequest.of(0, 20, PersonOrder.parse(order).toSort()))
                .stream().map(Person::getName).toList();
    }

    /** Creates a person with the given birth and death. */
    private static Person person(String name, HistoricalDate birth, HistoricalDate death) {
        Person person = new Person(name, Gender.UNKNOWN);
        person.setBirth(birth);
        person.setDeath(death);
        return person;
    }
}
