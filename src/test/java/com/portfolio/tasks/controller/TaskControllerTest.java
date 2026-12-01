package com.portfolio.tasks.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.tasks.dto.CreateTaskRequest;
import com.portfolio.tasks.dto.TaskResponse;
import com.portfolio.tasks.exception.DuplicateTaskTitleException;
import com.portfolio.tasks.exception.GlobalExceptionHandler;
import com.portfolio.tasks.exception.TaskNotFoundException;
import com.portfolio.tasks.model.TaskPriority;
import com.portfolio.tasks.model.TaskStatus;
import com.portfolio.tasks.service.TaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TaskController.class)
@Import(GlobalExceptionHandler.class)
class TaskControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private TaskService taskService;

    @Test
    void shouldReturn201AndLocationHeaderOnValidCreate() throws Exception {
        CreateTaskRequest request = new CreateTaskRequest(
                "Configure CI",
                "Add GitHub Actions workflow",
                TaskPriority.HIGH,
                LocalDate.now().plusDays(2)
        );
        TaskResponse response = new TaskResponse(
                42L,
                "Configure CI",
                "Add GitHub Actions workflow",
                TaskStatus.TODO,
                TaskPriority.HIGH,
                request.dueDate(),
                Instant.now(),
                Instant.now()
        );
        when(taskService.create(any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v1/tasks/42"))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.status").value("TODO"));
    }

    @Test
    void shouldReturn400WithFieldErrorsWhenValidationFails() throws Exception {
        CreateTaskRequest invalid = new CreateTaskRequest(
                "ab",
                null,
                TaskPriority.LOW,
                LocalDate.now().minusDays(1)
        );

        mockMvc.perform(post("/api/v1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.dueDate").exists());
    }

    @Test
    void shouldReturn400WhenJsonIsMalformed() throws Exception {
        mockMvc.perform(post("/api/v1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"Test\", \"priority\": \"INVALID_ENUM\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed Request Body"));
    }

    @Test
    void shouldReturn404WhenTaskNotFound() throws Exception {
        when(taskService.getById(999L)).thenThrow(new TaskNotFoundException(999L));

        mockMvc.perform(get("/api/v1/tasks/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Task Not Found"))
                .andExpect(jsonPath("$.detail").value("Task not found with id: 999"));
    }

    @Test
    void shouldReturn409WhenDuplicateActiveTitle() throws Exception {
        when(taskService.create(any())).thenThrow(new DuplicateTaskTitleException("Deploy docs"));
        CreateTaskRequest request = new CreateTaskRequest("Deploy docs", null, TaskPriority.MEDIUM, null);

        mockMvc.perform(post("/api/v1/tasks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Duplicate Task Title"));
    }

    @Test
    void shouldReturn400WhenPathVariableTypeIsInvalid() throws Exception {
        mockMvc.perform(get("/api/v1/tasks/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Parameter"));
    }

    @Test
    void shouldNotMaskGenericIllegalArgumentExceptionAsInvalidSortProperty() throws Exception {
        when(taskService.getById(1L)).thenThrow(new IllegalArgumentException("internal invariant failed"));

        mockMvc.perform(get("/api/v1/tasks/1"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Internal Server Error"));
    }
}
