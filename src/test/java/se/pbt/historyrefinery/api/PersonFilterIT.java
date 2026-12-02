package se.pbt.historyrefinery.api;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;

/**
 * Verifies the filters and orders of the person list from end to end, as a client uses them, with every
 * exchange checked against the contract.
 */
class PersonFilterIT extends ApiTestBase {

    /** Creates persons that differ in gender, birth country and names. */
    @BeforeEach
    void createPersons() {
        create("""
                { "name": "Edward Teach", "alsoKnownAs": [ { "name": "Blackbeard", "type": "NICKNAME" } ],
                  "birthCountry": "GB", "gender": "MALE" }""");
        create("{ \"name\": \"Livia\", \"birthCountry\": \"IT\", \"gender\": \"FEMALE\" }");
        create("{ \"name\": \"Agrippina the Younger\", \"birthCountry\": \"DE\", \"gender\": \"FEMALE\" }");
        create("{ \"name\": \"Constantine the Great\", \"birthPlace\": \"Niš\", \"birthCountry\": \"RS\", \"gender\": \"MALE\" }");
    }

    /** Combines filters, counting only the persons that meet all of them across the pages. */
    @Test
    void combinesFilters() {
        client().queryParam("gender", "FEMALE").queryParam("birthCountry", "IT")
                .when().get("/persons")
                .then().statusCode(200)
                .body("content.name", contains("Livia"))
                .body("totalElements", equalTo(1));
        client().queryParam("gender", "FEMALE").queryParam("size", 1)
                .when().get("/persons")
                .then().statusCode(200)
                .body("content.name", contains("Agrippina the Younger"))
                .body("totalElements", equalTo(2));
    }

    /** Finds persons by part of a name or another name, in any case. */
    @Test
    void findsByName() {
        client().queryParam("name", "BLACKBEARD")
                .when().get("/persons")
                .then().statusCode(200)
                .body("content.name", contains("Edward Teach"));
        client().queryParam("name", "the")
                .when().get("/persons")
                .then().statusCode(200)
                .body("content.name", contains("Agrippina the Younger", "Constantine the Great"));
        client().queryParam("name", "nobody")
                .when().get("/persons")
                .then().statusCode(200)
                .body("content", empty());
    }

    /** Finds the persons who may have been alive in a year before Christ, uncertainty included. */
    @Test
    void findsPersonsAliveInYear() {
        create("""
                { "name": "Julius Caesar", "birth": { "year": -99, "month": 7 },
                  "death": { "year": -43, "month": 3, "day": 15 }, "gender": "MALE" }""");
        create("""
                { "name": "Seneca", "birth": { "year": -3, "uncertaintyYears": 5 },
                  "death": { "year": 65 }, "gender": "MALE" }""");

        client().queryParam("aliveIn", -43)
                .when().get("/persons")
                .then().statusCode(200)
                .body("content.name", contains("Julius Caesar"));
        client().queryParam("aliveIn", -8)
                .when().get("/persons")
                .then().statusCode(200)
                .body("content.name", contains("Seneca"));
    }

    /** Orders the list by birth, oldest or youngest first, with unknown births last both ways. */
    @Test
    void ordersByBirth() {
        create("{ \"name\": \"Julius Caesar\", \"birth\": { \"year\": -99, \"month\": 7 }, \"gender\": \"MALE\" }");
        create("{ \"name\": \"Augustus\", \"birth\": { \"year\": -62, \"month\": 9, \"day\": 23 }, \"gender\": \"MALE\" }");

        client().queryParam("sort", "birth").queryParam("size", 3)
                .when().get("/persons")
                .then().statusCode(200)
                .body("content.name", contains("Julius Caesar", "Augustus", "Agrippina the Younger"));
        client().queryParam("sort", "-birth").queryParam("size", 2)
                .when().get("/persons")
                .then().statusCode(200)
                .body("content.name", contains("Augustus", "Julius Caesar"));
    }

    /** Answers 400 with the parameter named when a filter breaks the contract. */
    @Test
    void answersBadRequestForInvalidFilter() {
        clientBreakingContract().queryParam("birthCountry", "Italy")
                .when().get("/persons")
                .then().statusCode(400)
                .contentType("application/problem+json")
                .body("detail", containsString("birthCountry"));
    }

    /** Creates a person as the admin. */
    private void create(String json) {
        admin().body(json).when().post("/persons").then().statusCode(201);
    }
}
