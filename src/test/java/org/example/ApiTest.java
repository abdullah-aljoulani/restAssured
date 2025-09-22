package org.example;

import io.restassured.RestAssured;
import io.restassured.path.json.JsonPath;
import io.restassured.response.Response;
import org.junit.jupiter.api.*;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.restassured.RestAssured.given;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class ApiTest {

    private static String createdListId;
    private static String userName;
    private static String session;
    private static String seedID = "OL35M";
    private static String listData = "{ \"name\": \"My New List\", \"description\": \"Test list\" }";

    @BeforeAll
    public static void setup() {
        RestAssured.baseURI = "https://openlibrary.org";
    }

    @Test
    @Order(1)
    @DisplayName("Auth Test")
    public void AuthTest() throws InterruptedException {
        String jsonBody = "{ \"access\":\"bj6kRHg8bOOAX9R9\", \"secret\":\"xGP91hXCXW2pM6Da\" }";
        Response response = null;
        int attempts = 0;

        while (attempts < 3) {
            response = given()
                    .header("Content-Type", "application/json")
                    .body(jsonBody)
                    .post("/account/login.json")
                    .then()
                    .extract().response();

            if (response.getStatusCode() == 200) break;
            Thread.sleep(2000);
            attempts++;
        }

        if (response.getStatusCode() != 200) {
            throw new RuntimeException("Login failed after retries. Status: " + response.getStatusCode());
        }

        String setCookie = response.getHeader("Set-Cookie");
        if (setCookie == null) {
            throw new RuntimeException("No Set-Cookie header received from login response!");
        }

        Matcher sessionMatcher = Pattern.compile("session=([^;]+)").matcher(setCookie);
        if (sessionMatcher.find()) {
            session = sessionMatcher.group(1);
            System.out.println("Session: " + session);
        }

        Matcher userMatcher = Pattern.compile("/people/([^%]+)").matcher(setCookie);
        if (userMatcher.find()) {
            userName = userMatcher.group(1);
            System.out.println("UserName: " + userName);
        }

        assertThat("Session must not be null", session, is(notNullValue()));
        assertThat("UserName must not be null", userName, is(notNullValue()));
    }

    @Test
    @Order(2)
    @DisplayName("Get All Lists")
    public void getAllLists() {
        Response response = given()
                .pathParam("userName", userName)
                .contentType("application/json")
                .accept("application/json")
                .when()
                .get("/people/{userName}/lists.json")
                .then()
                .statusCode(200)
                .extract().response();
        JsonPath jsonPath = response.jsonPath();
        List<Object> entries = jsonPath.get("entries");
        System.out.println("Total entries: " + entries.size());
        assertNotNull(entries, "entries list should not be null");
        int size = jsonPath.get("size");
        assertEquals(entries.size(),size,"entries size should be equal to size");
    }


    @Test
    @Order(3)
    @DisplayName("Create New List")
    public void createList() {
        String listData = "{ \"name\": \"My New List\", \"description\": \"Test list\" }";

        Response response = given()
                .cookie("session", session)
                .pathParam("userName", userName)
                .contentType("application/json")
                .accept("application/json")
                .body(listData)
                .post("/people/{userName}/lists")
                .then()
                .log().body()
                .statusCode(200)
                .extract().response();

        JsonPath json = response.jsonPath();

        assertThat("Response must contain 'key'", json.get("key"), is(notNullValue()));

        String key = json.getString("key");

        Matcher matcher = Pattern.compile("OL\\d+L").matcher(key);
        if (matcher.find()) {
            createdListId = matcher.group();
            System.out.println("Created List ID: " + createdListId);
        } else {
            throw new RuntimeException("List ID pattern not found in key: " + key);
        }
    }

    @Test
    @Order(4)
    @DisplayName("Get One List")
    public void getOneList() {

        String nameValue = JsonPath.from(listData).getString("name");
        String descValue = JsonPath.from(listData).getString("description");

        Response response = given()
                .cookie("session", session)
                .pathParam("userName", userName)
                .pathParam("ID", createdListId)
                .header("Content-Type", "application/json")
                .get("/people/{userName}/lists/{ID}.json")
                .then()
                .log().body()
                .statusCode(200)
                .extract().response();

        JsonPath json = response.jsonPath();
        assertThat("Response must contain 'name'", json.get("name"), is(notNullValue()));
        assertThat("Response must contain 'description'", json.get("description"), is(notNullValue()));
        assertEquals(nameValue, json.get("name"),"the list name doesn't match");
        assertEquals(descValue, json.get("description"),"the list name doesn't match");

        String typeKey = json.getString("type.key");
        assertNotNull(typeKey, "type.key should not be null");

        boolean found = typeKey.contains(createdListId);
        assertThat("Created list ID should be exist", found, is(true));

    }

    @Test
    @Order(5)
    @DisplayName("Add Seed To List")
    public void addSeed(){

        String seedData = "{ \"add\": [ { \"key\": \"/books/OL35M\" } ] }";


        given()
                .cookie("session", session)
                .pathParam("userName", userName)
                .pathParam("ID", createdListId)
                .header("Content-Type", "application/json")
                .body(seedData)
                .post("/people/{userName}/lists/{ID}/seeds")
                .then()
                .statusCode(200);



    }

    @Test
    @Order(6)
    @DisplayName("Lists Containing a Seed")
    public void listContainigSeed() {

        Response response = given()
                .pathParam("seedID", seedID)
                .contentType("application/json")
                .accept("application/json")
                .when()
                .get("/books/{seedID}/lists.json")
                .then()
                .statusCode(200)
                .extract().response();

        JsonPath json = response.jsonPath();

        List<String> urls = json.getList("entries.url");
        assertNotNull(urls, "Entries list should not be null");

        boolean found = urls.stream().anyMatch(url -> url.contains(createdListId));

        assertThat("Created list ID should exist in the seed's list URLs", found, is(true));

    }

    @Test
    @Order(7)
    @DisplayName("seeds of a list")
    public void seedsOfList() {

        Response response = given()
                .cookie("session", session)
                .pathParam("userName", userName)
                .pathParam("ID", createdListId)
                .contentType("application/json")
                .accept("application/json")
                .when()
                .get("/people/{userName}/lists/{ID}/seeds.json")
                .then()
                .statusCode(200)
                .extract().response();

        JsonPath json = response.jsonPath();

        List<String> urls = json.getList("entries.url");
        assertNotNull(urls, "Entries list should not be null");

        boolean found = urls.stream().anyMatch(url -> url.contains(seedID));

        assertThat("Created list ID should exist in the seed's list URLs", found, is(true));

    }


    @Test
    @Order(8)
    @DisplayName("Search List")
    public  void searchList(){

        int limit = 20;
        int offset = 0;

        Response response = given()
                .cookie("session", session)
                .basePath("/search/lists.json")
                .queryParam("q", "book")
                .queryParam("limit", limit)
                .queryParam("offset", offset)
                .header("Content-Type", "application/json")
                .get()
                .then()
                .statusCode(200)
                .extract().response();
        JsonPath json = response.jsonPath();

        List<Object> docs = json.getList("docs");
        int start= json.get("start");
        assertNotNull(docs, "Docs list should not be null");
        assertEquals(limit, docs.size(), "Docs length should match the limit parameter");
        assertEquals(offset, start, "The Start Page Doesn't Match The Offset");

    }


    @Test
    @Order(9)
    @DisplayName("Delete A Seed")
    public void deleteSeed(){

        String seedData = "{ \"remove\": [ { \"key\": \"/books/OL35M\" } ] }";

        given()
                .cookie("session", session)
                .pathParam("userName", userName)
                .pathParam("ID", createdListId)
                .header("Content-Type", "application/json")
                .body(seedData)
                .post("/people/{userName}/lists/{ID}/seeds")
                .then()
                .statusCode(200);

    }

    @Test
    @Order(10)
    @DisplayName("List After Delete The Seed")
    public void seedsOfListAfterDelete() {

        Response response = given()
                .cookie("session", session)
                .pathParam("userName", userName)
                .pathParam("ID", createdListId)
                .contentType("application/json")
                .accept("application/json")
                .when()
                .get("/people/{userName}/lists/{ID}/seeds.json")
                .then()
                .statusCode(200)
                .extract().response();

        JsonPath json = response.jsonPath();

        List<String> urls = json.getList("entries.url");
        assertNotNull(urls, "Entries list should not be null");

        boolean found = urls.stream().anyMatch(url -> url.contains(seedID));

        assertThat("Created list ID should Not Include the seed's After Delete Seed", found, is(false));

    }

    @Test
    @Order(11)
    @DisplayName("Delete List")
    public void deleteList(){
        Response response = given()
                .cookie("session", session)
                .pathParam("userName", userName)
                .pathParam("ID", createdListId)
                .header("Content-Type", "application/json")
                .post("/people/{userName}/lists/{ID}/delete.json")
                .then()
                .statusCode(200)
                .extract().response();
        JsonPath json = response.jsonPath();
        assertThat("Response must contain 'status'", json.get("status"), is(notNullValue()));
        assertThat("The status should be 'ok'", json.getString("status"), is("ok"));



    }

    @Test
    @Order(12)
    @DisplayName("Get The List After Delete It")
    public void getTheListAfterDelete() {

        Response response = given()
                .cookie("session", session)
                .pathParam("userName", userName)
                .pathParam("ID", createdListId)
                .header("Content-Type", "application/json")
                .get("/people/{userName}/lists/{ID}.json")
                .then()
                .log().body()
                .statusCode(200)
                .extract().response();

        JsonPath json = response.jsonPath();
        assertNull( json.get("name"),"the list name should be null after delete the list");
        assertNull( json.get("description"),"the list name should be null after delete the list");

        String typeKey = json.getString("type.key");
        boolean found = typeKey.contains(createdListId);
        assertThat("Created list ID should be exist", found, is(true));

    }

}
