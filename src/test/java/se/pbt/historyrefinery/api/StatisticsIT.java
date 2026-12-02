package se.pbt.historyrefinery.api;

import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;

/**
 * Verifies the statistics from end to end: counts that add up to the total, at the version of the
 * dataset, sent again only after the dataset changes. Every exchange is checked against the contract.
 */
class StatisticsIT extends ApiTestBase {

    /** Counts persons by gender, country and century, with unknown values counted apart. */
    @Test
    void countsPersons() {
        create("""
                { "name": "Julius Caesar", "birth": { "year": -99, "month": 7 },
                  "birthCountry": "IT", "gender": "MALE" }""");
        create("""
                { "name": "Livia", "birth": { "year": -57, "uncertaintyYears": 1 },
                  "birthCountry": "IT", "gender": "FEMALE" }""");
        create("{ \"name\": \"Boudica\", \"birth\": { \"year\": 30, \"uncertaintyYears\": 5 }, \"gender\": \"FEMALE\" }");
        create("{ \"name\": \"Edward Teach\", \"birthCountry\": \"GB\", \"gender\": \"MALE\" }");

        client().when().get("/statistics")
                .then().statusCode(200)
                .body("persons", equalTo(4))
                .body("byGender.gender", contains("FEMALE", "MALE"))
                .body("byGender.count", contains(2, 2))
                .body("byBirthCountry.country.code", contains("IT", "GB"))
                .body("byBirthCountry.country.name", contains("Italy", "United Kingdom"))
                .body("withoutBirthCountry", equalTo(1))
                .body("byBirthCentury.display", contains("1st century BC", "1st century"))
                .body("byBirthCentury.count", contains(2, 1))
                .body("withoutBirth", equalTo(1));
    }

    /** Answers 304 until the dataset changes, then sends new counts with a new tag. */
    @Test
    void sendsCountsAgainOnlyAfterTheDatasetChanges() {
        create("{ \"name\": \"Livia\", \"gender\": \"FEMALE\" }");
        String eTag = client().when().get("/statistics")
                .then().statusCode(200)
                .extract().header("ETag");

        client().header("If-None-Match", eTag)
                .when().get("/statistics")
                .then().statusCode(304);

        create("{ \"name\": \"Augustus\", \"gender\": \"MALE\" }");

        client().header("If-None-Match", eTag)
                .when().get("/statistics")
                .then().statusCode(200)
                .header("ETag", not(equalTo(eTag)))
                .body("persons", equalTo(2));
    }

    /** Creates a person as the admin. */
    private void create(String json) {
        admin().body(json).when().post("/persons").then().statusCode(201);
    }
}
