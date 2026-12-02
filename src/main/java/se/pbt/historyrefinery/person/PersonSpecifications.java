package se.pbt.historyrefinery.person;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;
import se.pbt.historyrefinery.date.HistoricalDate;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a {@link PersonFilter} into a database query.
 *
 * <p>A person may have been alive in a year when the year lies between the earliest possible
 * birth and the latest possible death, so 1697 ± 5 counts from 1692. A person whose birth or death
 * is unknown counts only for the years of their floruit, with its uncertainty; a lifespan is never
 * guessed.
 */
final class PersonSpecifications {

    /** Marks a wildcard character in a search text as meant literally. */
    private static final char ESCAPE = '!';

    /** Not instantiable; all methods are static. */
    private PersonSpecifications() {
    }

    /**
     * Returns the query for the persons that meet every condition of the filter.
     *
     * @param filter the conditions
     * @return the query
     */
    static Specification<Person> matching(PersonFilter filter) {
        return (person, query, builder) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (filter.gender() != null) {
                conditions.add(builder.equal(person.get("gender"), filter.gender()));
            }
            if (filter.birthCountry() != null) {
                conditions.add(builder.equal(person.get("birthCountry"), filter.birthCountry()));
            }
            if (filter.name() != null) {
                String pattern = "%" + escapeLike(PersonNames.normalize(filter.name())) + "%";
                // A subquery, not a join, so a person whose names match several times is listed once.
                Subquery<Integer> otherName = query.subquery(Integer.class);
                Root<Person> same = otherName.correlate(person);
                Join<Person, AlternativeName> names = same.join("alsoKnownAs");
                otherName.select(builder.literal(1))
                        .where(builder.like(folded(builder, names.get("name")), pattern, ESCAPE));
                conditions.add(builder.or(
                        builder.like(folded(builder, person.get("name")), pattern, ESCAPE),
                        builder.exists(otherName)));
            }
            if (filter.aliveIn() != null) {
                conditions.add(builder.or(
                        builder.and(
                                builder.le(earliest(builder, person.get("birth")), filter.aliveIn()),
                                builder.ge(latest(builder, person.get("death")), filter.aliveIn())),
                        builder.and(
                                builder.le(earliest(builder, person.get("floruit")), filter.aliveIn()),
                                builder.ge(latest(builder, person.get("floruit")), filter.aliveIn()))));
            }
            return builder.and(conditions.toArray(Predicate[]::new));
        };
    }

    /**
     * Returns a name in lower case without accents, as {@link PersonNames#normalize} does, so it
     * can be compared with a normalised search text.
     */
    private static Expression<String> folded(CriteriaBuilder builder, Expression<String> name) {
        return builder.function("unaccent", String.class, builder.lower(name));
    }

    /** Returns the earliest year a date may be, given its uncertainty; null when the date is unknown. */
    private static Expression<Integer> earliest(CriteriaBuilder builder, Path<HistoricalDate> date) {
        return builder.diff(date.<Integer>get("year"), date.<Integer>get("uncertaintyYears"));
    }

    /** Returns the latest year a date may be, given its uncertainty; null when the date is unknown. */
    private static Expression<Integer> latest(CriteriaBuilder builder, Path<HistoricalDate> date) {
        return builder.sum(date.<Integer>get("year"), date.<Integer>get("uncertaintyYears"));
    }

    /** Escapes the characters LIKE treats as wildcards, so a search for "100%" finds only that. */
    private static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
