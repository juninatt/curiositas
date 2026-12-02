package se.pbt.curiositas.person;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a {@link PersonFilter} into a database query.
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

    /** Escapes the characters LIKE treats as wildcards, so a search for "100%" finds only that. */
    private static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
