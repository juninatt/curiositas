package se.pbt.historyrefinery.person;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;

import java.util.Locale;

/**
 * The order of a list of persons: by name, birth or death, ascending or descending.
 *
 * <p>Dates are ordered by year, then month, then day, so a date known only to the year comes
 * after the dates in that year that are known more precisely. The year of an uncertain date is its
 * middle year, as stored. Unknown dates come last in both directions, since a missing date is
 * neither early nor late. Persons that tie are ordered by name, and then by id, so the pages of a
 * list never overlap or skip anyone.
 *
 * @param by         what to order by
 * @param descending whether the largest value comes first
 */
public record PersonOrder(By by, boolean descending) {

    /** Ordered by name, A to Z; the order when the client asks for none. */
    public static final PersonOrder BY_NAME = new PersonOrder(By.NAME, false);

    /**
     * Reads an order as the API gives it: {@code name}, {@code birth} or {@code death}, with a
     * leading {@code -} for descending.
     *
     * @param value the order, for example {@code -birth}
     * @return the order
     * @throws IllegalArgumentException if the value names no order
     */
    public static PersonOrder parse(String value) {
        boolean descending = value.startsWith("-");
        String name = descending ? value.substring(1) : value;
        return new PersonOrder(By.valueOf(name.toUpperCase(Locale.ROOT)), descending);
    }

    /**
     * Returns the order as a database sort.
     *
     * @return the sort, ending with name and id so ties are always broken the same way
     */
    Sort toSort() {
        Direction direction = descending ? Direction.DESC : Direction.ASC;
        Sort tieBreak = Sort.by("id");
        return switch (by) {
            case NAME -> Sort.by(direction, "name").and(tieBreak);
            case BIRTH -> byDate("birth", direction).and(Sort.by("name")).and(tieBreak);
            case DEATH -> byDate("death", direction).and(Sort.by("name")).and(tieBreak);
        };
    }

    /** Orders by the year, month and day of a date, with unknown parts last. */
    private static Sort byDate(String date, Direction direction) {
        return Sort.by(
                new Sort.Order(direction, date + ".year").nullsLast(),
                new Sort.Order(direction, date + ".month").nullsLast(),
                new Sort.Order(direction, date + ".day").nullsLast());
    }

    /** What a list of persons can be ordered by. */
    public enum By {
        /** The name the person is most commonly known by. */
        NAME,
        /** The date of birth. */
        BIRTH,
        /** The date of death. */
        DEATH
    }
}
