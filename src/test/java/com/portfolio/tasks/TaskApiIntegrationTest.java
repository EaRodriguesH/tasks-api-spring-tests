package com.portfolio.tasks;

import com.portfolio.tasks.repository.TaskRepository;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.time.LocalDate;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TaskApiIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TaskRepository taskRepository;

    @BeforeEach
    void setUp() {
        RestAssured.baseURI = "http://localhost";
        RestAssured.port = port;
        taskRepository.deleteAll();
    }

    @Test
    void shouldRunFullTaskLifecycleEndToEnd() {
        String dueDate = LocalDate.now().plusDays(5).toString();

        // 1. Create
        Integer taskId = given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "title", "Implement REST Assured suite",
                        "description", "Cover CRUD and error paths",
                        "priority", "HIGH",
                        "dueDate", dueDate
                ))
                .when()
                .post("/api/v1/tasks")
                .then()
                .statusCode(201)
                .header("Location", notNullValue())
                .body("id", notNullValue())
                .body("status", equalTo("TODO"))
                .body("priority", equalTo("HIGH"))
                .extract()
                .path("id");

        // 2. Get by id
        given()
                .when()
                .get("/api/v1/tasks/{id}", taskId)
                .then()
                .statusCode(200)
                .body("title", equalTo("Implement REST Assured suite"));

        // 3. Patch status
        given()
                .contentType(ContentType.JSON)
                .body(Map.of("status", "IN_PROGRESS"))
                .when()
                .patch("/api/v1/tasks/{id}/status", taskId)
                .then()
                .statusCode(200)
                .body("status", equalTo("IN_PROGRESS"));

        // 4. Full update
        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "title", "Implement REST Assured suite v2",
                        "description", "Updated scope",
                        "status", "DONE",
                        "priority", "MEDIUM",
                        "dueDate", dueDate
                ))
                .when()
                .put("/api/v1/tasks/{id}", taskId)
                .then()
                .statusCode(200)
                .body("title", equalTo("Implement REST Assured suite v2"))
                .body("status", equalTo("DONE"));

        // 5. Delete
        given()
                .when()
                .delete("/api/v1/tasks/{id}", taskId)
                .then()
                .statusCode(204);

        // 6. Verify 404 after deletion
        given()
                .when()
                .get("/api/v1/tasks/{id}", taskId)
                .then()
                .statusCode(404)
                .body("title", equalTo("Task Not Found"));
    }

    @Test
    void shouldFilterTasksByStatusPriorityAndSearchTerm() {
        createTask("Fix login timeout", "HIGH");
        createTask("Write API docs", "LOW");
        Integer doneId = createTask("Review database indexes", "HIGH");

        given()
                .contentType(ContentType.JSON)
                .body(Map.of("status", "DONE"))
                .when()
                .patch("/api/v1/tasks/{id}/status", doneId)
                .then()
                .statusCode(200);

        given()
                .queryParam("status", "TODO")
                .queryParam("priority", "HIGH")
                .queryParam("search", "login")
                .when()
                .get("/api/v1/tasks")
                .then()
                .statusCode(200)
                .body("content", hasSize(1))
                .body("content[0].title", equalTo("Fix login timeout"));
    }

    @Test
    void shouldReturn409OnDuplicateActiveTitleAndAllowReuseAfterDone() {
        Integer firstId = createTask("Prepare release notes", "MEDIUM");

        given()
                .contentType(ContentType.JSON)
                .body(Map.of("title", "prepare release notes", "priority", "LOW"))
                .when()
                .post("/api/v1/tasks")
                .then()
                .statusCode(409)
                .body("title", equalTo("Duplicate Task Title"));

        // Mark original as DONE, then creating another with the same title succeeds
        given()
                .contentType(ContentType.JSON)
                .body(Map.of("status", "DONE"))
                .when()
                .patch("/api/v1/tasks/{id}/status", firstId)
                .then()
                .statusCode(200);

        given()
                .contentType(ContentType.JSON)
                .body(Map.of("title", "Prepare release notes", "priority", "LOW"))
                .when()
                .post("/api/v1/tasks")
                .then()
                .statusCode(201)
                .body("id", greaterThanOrEqualTo(1));
    }

    @Test
    void shouldReturn400WithStructuredErrorsForInvalidPayload() {
        given()
                .contentType(ContentType.JSON)
                .body(Map.of("title", "", "dueDate", LocalDate.now().minusDays(2).toString()))
                .when()
                .post("/api/v1/tasks")
                .then()
                .statusCode(400)
                .body("title", equalTo("Validation Failed"))
                .body("errors.title", notNullValue())
                .body("errors.dueDate", notNullValue());
    }

    @Test
    void shouldReturn400WhenSortPropertyIsInvalid() {
        given()
                .queryParam("sort", "nonExistentField,asc")
                .when()
                .get("/api/v1/tasks")
                .then()
                .statusCode(400)
                .body("title", equalTo("Invalid Sort Property"));
    }

    private Integer createTask(String title, String priority) {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of("title", title, "priority", priority))
                .when()
                .post("/api/v1/tasks")
                .then()
                .statusCode(201)
                .extract()
                .path("id");
    }
}
