package se.pbt.historyrefinery.person;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import se.pbt.historyrefinery.TestcontainersConfiguration;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the filters of the person list against the real database, since searching names
 * without regard to case and accents relies on PostgreSQL.
 */
@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
class PersonFilterTest {

    @Autowired
    private PersonRepository repository;

    /** Stores a few persons with different genders, countries and names. */
    @BeforeEach
    void storePersons() {
        repository.deleteAll();
        Person teach = new Person("Edward Teach", Gender.MALE);
        teach.setBirthCountry("GB");
        teach.setAlsoKnownAs(List.of(
                new AlternativeName("Blackbeard", NameType.NICKNAME),
                new AlternativeName("Edward Thatch", NameType.SPELLING_VARIANT)));
        Person agrippina = new Person("Agrippina the Younger", Gender.FEMALE);
        agrippina.setBirthCountry("DE");
        Person livia = new Person("Livia", Gender.FEMALE);
        livia.setBirthCountry("IT");
        Person boucher = new Person("Hélène Boucher", Gender.FEMALE);
        boucher.setBirthCountry("FR");
        Person percent = new Person("Agent 100%", Gender.UNKNOWN);
        repository.saveAll(List.of(teach, agrippina, livia, boucher, percent));
        repository.flush();
    }

    /** Lists everyone without conditions. */
    @Test
    void listsEveryoneWithoutConditions() {
        assertThat(names(PersonFilter.NONE)).hasSize(5);
    }

    /** Keeps only persons of the given gender. */
    @Test
    void filtersByGender() {
        assertThat(names(new PersonFilter(Gender.FEMALE, null, null, null)))
                .containsExactly("Agrippina the Younger", "Hélène Boucher", "Livia");
    }

    /** Keeps only persons born in the given country. */
    @Test
    void filtersByBirthCountry() {
        assertThat(names(new PersonFilter(null, "IT", null, null))).containsExactly("Livia");
    }

    /** Requires every condition to hold. */
    @Test
    void combinesConditions() {
        assertThat(names(new PersonFilter(Gender.FEMALE, "DE", null, null))).containsExactly("Agrippina the Younger");
        assertThat(names(new PersonFilter(Gender.MALE, "IT", null, null))).isEmpty();
    }

    /** Finds a name by any part of it, in any case. */
    @Test
    void findsNameByPartInAnyCase() {
        assertThat(names(new PersonFilter(null, null, "AGRIPP", null))).containsExactly("Agrippina the Younger");
        assertThat(names(new PersonFilter(null, null, "younger", null))).containsExactly("Agrippina the Younger");
    }

    /** Ignores accents both in the search and in the name. */
    @Test
    void ignoresAccents() {
        assertThat(names(new PersonFilter(null, null, "helene", null))).containsExactly("Hélène Boucher");
        assertThat(names(new PersonFilter(null, null, "HÉLÈNE", null))).containsExactly("Hélène Boucher");
    }

    /** Finds a person by another name, and lists the person once even when several names match. */
    @Test
    void findsOtherNamesOnce() {
        assertThat(names(new PersonFilter(null, null, "blackbeard", null))).containsExactly("Edward Teach");
        assertThat(repository.findAll(PersonSpecifications.matching(new PersonFilter(null, null, "edward", null)),
                PageRequest.of(0, 10)).getTotalElements()).as("Edward Teach and Edward Thatch").isEqualTo(1);
    }

    /** Takes wildcard characters in the search literally. */
    @Test
    void takesWildcardsLiterally() {
        assertThat(names(new PersonFilter(null, null, "100%", null))).containsExactly("Agent 100%");
        assertThat(names(new PersonFilter(null, null, "%", null))).containsExactly("Agent 100%");
        assertThat(names(new PersonFilter(null, null, "_", null))).isEmpty();
    }

    /** Returns the names of the persons the filter lets through, ordered by name. */
    private List<String> names(PersonFilter filter) {
        return repository.findAll(PersonSpecifications.matching(filter), Sort.by("name")).stream()
                .map(Person::getName)
                .toList();
    }
}
