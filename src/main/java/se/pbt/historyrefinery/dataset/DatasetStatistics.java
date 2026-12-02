package se.pbt.historyrefinery.dataset;

import se.pbt.historyrefinery.date.HistoricalDate;
import se.pbt.historyrefinery.person.Gender;
import se.pbt.historyrefinery.person.Person;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Counts of the persons in the dataset at one version: in all, by gender, by modern country of
 * birth and by century of birth.
 *
 * <p>A birth is counted in the century of its middle year, so 30 ± 5 counts in the first century
 * even though it may lie in the one before. Persons without a birth country or a birth are counted
 * apart instead of being left out, so every count adds up to the total.
 *
 * @param version             the version of the dataset counted
 * @param persons             the number of persons
 * @param byGender            the number of persons by gender, most first; genders without persons
 *                            are left out
 * @param byBirthCountry      the number of persons by modern country of birth, as an ISO code, most
 *                            first and then by code
 * @param withoutBirthCountry the number of persons whose birth country is unknown
 * @param byBirthCentury      the number of persons by century of birth, earliest first; see
 *                            {@link #century(int)} for how centuries are numbered
 * @param withoutBirth        the number of persons whose birth is unknown
 */
public record DatasetStatistics(long version, int persons, Map<Gender, Long> byGender,
                                Map<String, Long> byBirthCountry, long withoutBirthCountry,
                                Map<Integer, Long> byBirthCentury, long withoutBirth) {

    /**
     * Counts the persons.
     *
     * @param version the version of the dataset the persons belong to
     * @param persons every person in the dataset
     * @return the counts
     */
    static DatasetStatistics of(long version, List<Person> persons) {
        List<Person> withCountry = persons.stream().filter(person -> person.getBirthCountry() != null).toList();
        List<HistoricalDate> births = persons.stream().map(Person::getBirth).filter(birth -> birth != null).toList();
        return new DatasetStatistics(version, persons.size(),
                mostFirst(count(persons, Person::getGender), Comparator.comparing(Gender::name)),
                mostFirst(count(withCountry, Person::getBirthCountry), Comparator.naturalOrder()),
                persons.size() - withCountry.size(),
                new TreeMap<>(count(births, birth -> century(birth.year()))),
                persons.size() - births.size());
    }

    /**
     * Returns the century of an astronomical year, counted as historians do: positive after
     * Christ and negative before, without a century 0. Year 1 to 100 is the 1st century, and year
     * 0 to -99, which is 1 BC to 100 BC, is the 1st century BC, numbered -1.
     *
     * @param year the astronomical year
     * @return the century, for example 18 for 1718 and -1 for -43 (44 BC)
     */
    static int century(int year) {
        if (year > 0) {
            return (year + 99) / 100;
        }
        int yearBeforeChrist = 1 - year;
        return -((yearBeforeChrist + 99) / 100);
    }

    /** Counts the items by a key. */
    private static <T, K> Map<K, Long> count(List<T> items, Function<T, K> key) {
        return items.stream().collect(Collectors.groupingBy(key, Collectors.counting()));
    }

    /** Orders counts with the largest first, and equal counts by their key. */
    private static <K> Map<K, Long> mostFirst(Map<K, Long> counts, Comparator<K> byKey) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.<K, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey(byKey)))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (first, second) -> first, LinkedHashMap::new));
    }
}
