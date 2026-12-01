package com.portfolio.tasks.service;

import com.portfolio.tasks.dto.CreateTaskRequest;
import com.portfolio.tasks.dto.TaskResponse;
import com.portfolio.tasks.dto.UpdateTaskRequest;
import com.portfolio.tasks.exception.DuplicateTaskTitleException;
import com.portfolio.tasks.exception.TaskNotFoundException;
import com.portfolio.tasks.model.Task;
import com.portfolio.tasks.model.TaskPriority;
import com.portfolio.tasks.model.TaskStatus;
import com.portfolio.tasks.repository.TaskRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository taskRepository;

    @InjectMocks
    private TaskService taskService;

    @Test
    void shouldCreateTaskWithDefaultPriorityWhenNotProvided() {
        CreateTaskRequest request = new CreateTaskRequest(
                "  Write unit tests  ",
                "  Cover service edge cases  ",
                null,
                LocalDate.now().plusDays(3)
        );
        when(taskRepository.existsByTitleIgnoreCaseAndStatusNot("Write unit tests", TaskStatus.DONE))
                .thenReturn(false);
        when(taskRepository.saveAndFlush(any(Task.class))).thenAnswer(invocation -> {
            Task saved = invocation.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        TaskResponse response = taskService.create(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.title()).isEqualTo("Write unit tests");
        assertThat(response.description()).isEqualTo("Cover service edge cases");
        assertThat(response.status()).isEqualTo(TaskStatus.TODO);
        assertThat(response.priority()).isEqualTo(TaskPriority.MEDIUM);
    }

    @Test
    void shouldRejectDuplicateActiveTaskTitle() {
        CreateTaskRequest request = new CreateTaskRequest("Prepare demo", null, TaskPriority.HIGH, null);
        when(taskRepository.existsByTitleIgnoreCaseAndStatusNot("Prepare demo", TaskStatus.DONE))
                .thenReturn(true);

        assertThatThrownBy(() -> taskService.create(request))
                .isInstanceOf(DuplicateTaskTitleException.class)
                .hasMessageContaining("Prepare demo");

        verify(taskRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldThrowWhenTaskDoesNotExist() {
        when(taskRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> taskService.getById(99L))
                .isInstanceOf(TaskNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void shouldUpdateTaskFields() {
        Task existing = new Task("Old title", "Old desc", TaskStatus.TODO, TaskPriority.LOW, null);
        existing.setId(5L);
        when(taskRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(taskRepository.existsByTitleIgnoreCaseAndStatusNotAndIdNot("New title", TaskStatus.DONE, 5L))
                .thenReturn(false);
        when(taskRepository.saveAndFlush(any(Task.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateTaskRequest request = new UpdateTaskRequest(
                "New title",
                "Updated description",
                TaskStatus.IN_PROGRESS,
                TaskPriority.HIGH,
                LocalDate.now().plusDays(5)
        );

        TaskResponse response = taskService.update(5L, request);

        assertThat(response.title()).isEqualTo("New title");
        assertThat(response.status()).isEqualTo(TaskStatus.IN_PROGRESS);
        assertThat(response.priority()).isEqualTo(TaskPriority.HIGH);
    }

    @Test
    void shouldRejectReopeningTaskWhenAnotherActiveTaskHasSameTitle() {
        Task completed = new Task("Monthly report", "Desc", TaskStatus.DONE, TaskPriority.MEDIUM, null);
        completed.setId(7L);
        when(taskRepository.findById(7L)).thenReturn(Optional.of(completed));
        when(taskRepository.existsByTitleIgnoreCaseAndStatusNotAndIdNot("Monthly report", TaskStatus.DONE, 7L))
                .thenReturn(true);

        assertThatThrownBy(() -> taskService.updateStatus(7L, TaskStatus.IN_PROGRESS))
                .isInstanceOf(DuplicateTaskTitleException.class);
    }

    @Test
    void shouldListFilteredTasks() {
        Task task = new Task("Refactor billing", "Clean up", TaskStatus.TODO, TaskPriority.HIGH, null);
        task.setId(2L);
        PageRequest pageable = PageRequest.of(0, 10);
        when(taskRepository.search(TaskStatus.TODO, TaskPriority.HIGH, "billing", pageable))
                .thenReturn(new PageImpl<>(List.of(task), pageable, 1));

        Page<TaskResponse> result = taskService.list(TaskStatus.TODO, TaskPriority.HIGH, "  billing  ", pageable);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().getFirst().title()).isEqualTo("Refactor billing");
    }

    @Test
    void shouldDeleteExistingTask() {
        Task task = new Task("Temporary task", null, TaskStatus.TODO, TaskPriority.LOW, null);
        task.setId(10L);
        when(taskRepository.findById(10L)).thenReturn(Optional.of(task));

        taskService.delete(10L);

        verify(taskRepository).delete(task);
    }
}
