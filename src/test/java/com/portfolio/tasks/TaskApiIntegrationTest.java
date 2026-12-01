package com.portfolio.tasks;

import com.portfolio.tasks.model.Task;
import com.portfolio.tasks.model.TaskPriority;
import com.portfolio.tasks.model.TaskStatus;
import com.portfolio.tasks.repository.TaskRepository;
import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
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

    @Test
    void shouldAllowOnlyOneActiveTaskUnderConcurrentCreatesWithSameTitle() throws Exception {
        int threads = 20;
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                Callable<Integer> task = () -> {
                    startGate.await();
                    return given()
                            .contentType(ContentType.JSON)
                            .body(Map.of("title", "Concurrent Unique Task", "priority", "HIGH"))
                            .when()
                            .post("/api/v1/tasks")
                            .then()
                            .extract()
                            .statusCode();
                };
                futures.add(executor.submit(task));
            }
            startGate.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get());
            }

            long created = statuses.stream().filter(s -> s == 201).count();
            long conflicts = statuses.stream().filter(s -> s == 409).count();

            assertThat(created).isEqualTo(1);
            assertThat(conflicts).isEqualTo(threads - 1);
            assertThat(taskRepository.count()).isEqualTo(1);
        }
    }

    @Test
    void shouldRejectPaddedShortTitleOnCreateAndUpdate() {
        given()
                .contentType(ContentType.JSON)
                .body(Map.of("title", "  a  ", "priority", "LOW"))
                .when()
                .post("/api/v1/tasks")
                .then()
                .statusCode(400)
                .body("title", equalTo("Validation Failed"))
                .body("errors.title", notNullValue());

        Integer id = createTask("Valid Initial Title", "MEDIUM");
        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "title", "  ab  ",
                        "status", "TODO",
                        "priority", "MEDIUM"
                ))
                .when()
                .put("/api/v1/tasks/{id}", id)
                .then()
                .statusCode(400)
                .body("title", equalTo("Validation Failed"))
                .body("errors.title", notNullValue());
    }

    @Test
    void shouldRejectPastDueDateAndDuplicateTitleOnPut() {
        Integer firstId = createTask("First Active Task", "HIGH");
        Integer secondId = createTask("Second Active Task", "LOW");

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "title", "Second Active Task",
                        "status", "TODO",
                        "priority", "LOW",
                        "dueDate", LocalDate.now().minusDays(1).toString()
                ))
                .when()
                .put("/api/v1/tasks/{id}", secondId)
                .then()
                .statusCode(400)
                .body("title", equalTo("Validation Failed"))
                .body("errors.dueDate", notNullValue());

        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "title", "first active task",
                        "status", "IN_PROGRESS",
                        "priority", "LOW"
                ))
                .when()
                .put("/api/v1/tasks/{id}", secondId)
                .then()
                .statusCode(409)
                .body("title", equalTo("Duplicate Task Title"));

        assertThat(firstId).isNotEqualTo(secondId);
    }

    @Test
    void shouldEscapeLikeWildcardsInSearchParameter() {
        createTask("100% test coverage", "HIGH");
        createTask("1000 test cases", "HIGH");

        given()
                .queryParam("search", "%")
                .when()
                .get("/api/v1/tasks")
                .then()
                .statusCode(200)
                .body("content", hasSize(1))
                .body("content[0].title", equalTo("100% test coverage"));
    }

    @Test
    void shouldReturn404OnDeleteNonExistentTaskAndProblemDetailOnUnknownRoute() {
        given()
                .when()
                .delete("/api/v1/tasks/999999")
                .then()
                .statusCode(404)
                .body("title", equalTo("Task Not Found"));

        given()
                .when()
                .get("/api/v1/does-not-exist")
                .then()
                .statusCode(404)
                .body("title", equalTo("Resource Not Found"));
    }

    @Test
    void shouldReturn405And415And406InsteadOf500ForClientProtocolErrors() {
        given()
                .when()
                .delete("/api/v1/tasks")
                .then()
                .statusCode(405);

        given()
                .contentType(ContentType.TEXT)
                .body("plain text")
                .when()
                .post("/api/v1/tasks")
                .then()
                .statusCode(415);

        given()
                .accept("application/xml")
                .when()
                .get("/api/v1/tasks")
                .then()
                .statusCode(406);
    }

    @Test
    void shouldAcceptExpandingUnicodeTitleAndRejectAbsurdYearAndAllowEditingOverdueTask() {
        // 61 Turkish dotted I ('\u0130') expands to 122 chars in lowercase -> must still succeed (201), not 409
        String turkishTitle = "\u0130".repeat(61);
        given()
                .contentType(ContentType.JSON)
                .body(Map.of("title", turkishTitle, "priority", "LOW"))
                .when()
                .post("/api/v1/tasks")
                .then()
                .statusCode(201);

        // Absurd due date year -> 400 with field error on 'dueDate' (both create and update)
        given()
                .contentType(ContentType.JSON)
                .body("{\"title\":\"Far future task\",\"dueDate\":\"+999999999-01-01\"}")
                .when()
                .post("/api/v1/tasks")
                .then()
                .statusCode(400)
                .body("errors.dueDate", notNullValue());

        Integer validId = createTask("Task for year update check", "LOW");
        given()
                .contentType(ContentType.JSON)
                .body("{\"title\":\"Task for year update check\",\"status\":\"TODO\",\"priority\":\"LOW\",\"dueDate\":\"2101-01-01\"}")
                .when()
                .put("/api/v1/tasks/{id}", validId)
                .then()
                .statusCode(400)
                .body("errors.dueDate", notNullValue());

        // Existing overdue task can be completed via PUT while keeping its existing past dueDate
        LocalDate pastDate = LocalDate.now().minusDays(3);
        Task overdue = taskRepository.save(new Task("Overdue task", null, TaskStatus.TODO, TaskPriority.HIGH, pastDate));
        given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "title", "Overdue task",
                        "status", "DONE",
                        "priority", "HIGH",
                        "dueDate", pastDate.toString()
                ))
                .when()
                .put("/api/v1/tasks/{id}", overdue.getId())
                .then()
                .statusCode(200)
                .body("status", equalTo("DONE"));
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
