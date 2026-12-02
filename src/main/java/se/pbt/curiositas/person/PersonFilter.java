package se.pbt.curiositas.person;

/**
 * Narrows a list of persons. Every condition given must hold; a condition that is {@code null}
 * is left out, so {@link #NONE} lists everyone.
 *
 * @param gender       only persons of this gender, or {@code null} for all
 * @param birthCountry only persons born in this modern country, as an ISO 3166-1 alpha-2 code,
 *                     or {@code null} for all
 * @param name         only persons whose name or other name contains this text, ignoring case
 *                     and accents, or {@code null} for all
 */
public record PersonFilter(Gender gender, String birthCountry, String name) {

    /** No conditions: every person. */
    public static final PersonFilter NONE = new PersonFilter(null, null, null);
}
