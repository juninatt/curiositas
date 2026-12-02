package se.pbt.historyrefinery.person;

/**
 * Narrows a list of persons. Every condition given must hold; a condition that is {@code null}
 * is left out, so {@link #NONE} lists everyone.
 *
 * @param gender       only persons of this gender, or {@code null} for all
 * @param birthCountry only persons born in this modern country, as an ISO 3166-1 alpha-2 code,
 *                     or {@code null} for all
 * @param name         only persons whose name or other name contains this text, ignoring case
 *                     and accents, or {@code null} for all
 * @param aliveIn      only persons who may have been alive in this astronomical year, or
 *                     {@code null} for all; see {@link PersonSpecifications} for how uncertain
 *                     and unknown dates count
 */
public record PersonFilter(Gender gender, String birthCountry, String name, Integer aliveIn) {

    /** No conditions: every person. */
    public static final PersonFilter NONE = new PersonFilter(null, null, null, null);
}
