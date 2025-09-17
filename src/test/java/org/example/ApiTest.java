package org.example;
import io.restassured.RestAssured;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.*;
import static org.hamcrest.Matchers.*;

public class ApiTest {


    @BeforeAll
    public static void setup() {
        RestAssured.baseURI = "https://openlibrary.org/search.json";
    }

    @Test
    public void firstTest() {

        given()
                .when()
                .get("?q=Lord+of+the+Rings")
                .then()
                .statusCode(200)

                .body("docs[0].title",equalTo("The Lord of the Rings"));
    }
}

