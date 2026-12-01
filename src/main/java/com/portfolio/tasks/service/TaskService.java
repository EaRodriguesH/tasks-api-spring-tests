package com.portfolio.tasks.service;

import com.portfolio.tasks.dto.CreateTaskRequest;
import com.portfolio.tasks.dto.TaskResponse;
import com.portfolio.tasks.dto.UpdateTaskRequest;
import com.portfolio.tasks.exception.DuplicateTaskTitleException;
import com.portfolio.tasks.exception.InvalidDueDateException;
import com.portfolio.tasks.exception.InvalidSortPropertyException;
import com.portfolio.tasks.exception.TaskNotFoundException;
import com.portfolio.tasks.model.Task;
import com.portfolio.tasks.model.TaskPriority;
import com.portfolio.tasks.model.TaskStatus;
import com.portfolio.tasks.repository.TaskRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Set;

@Service
public class TaskService {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "title", "status", "priority", "dueDate", "createdAt", "updatedAt"
    );

    private final TaskRepository taskRepository;

    public TaskService(TaskRepository taskRepository) {
        this.taskRepository = taskRepository;
    }

    @Transactional
    public TaskResponse create(CreateTaskRequest request) {
        String normalizedTitle = request.title().trim();
        if (taskRepository.existsByTitleIgnoreCaseAndStatusNot(normalizedTitle, TaskStatus.DONE)) {
            throw new DuplicateTaskTitleException(normalizedTitle);
        }

        Task task = new Task(
                normalizedTitle,
                request.description() != null ? request.description().trim() : null,
                TaskStatus.TODO,
                request.priority() != null ? request.priority() : TaskPriority.MEDIUM,
                request.dueDate()
        );
        Task saved = saveOrThrowDuplicate(task, normalizedTitle);
        return TaskResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<TaskResponse> list(TaskStatus status, TaskPriority priority, String search, Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new InvalidSortPropertyException(order.getProperty());
            }
        }
        String normalizedSearch = (search != null && !search.isBlank()) ? escapeLike(search.trim()) : null;
        return taskRepository.search(status, priority, normalizedSearch, pageable)
                .map(TaskResponse::from);
    }

    @Transactional(readOnly = true)
    public TaskResponse getById(Long id) {
        Task task = findOrThrow(id);
        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse update(Long id, UpdateTaskRequest request) {
        Task task = findOrThrow(id);
        String normalizedTitle = request.title().trim();

        if (request.dueDate() != null
                && request.dueDate().isBefore(LocalDate.now())
                && !request.dueDate().equals(task.getDueDate())) {
            throw new InvalidDueDateException("Due date cannot be in the past");
        }

        if (request.status() != TaskStatus.DONE
                && taskRepository.existsByTitleIgnoreCaseAndStatusNotAndIdNot(normalizedTitle, TaskStatus.DONE, id)) {
            throw new DuplicateTaskTitleException(normalizedTitle);
        }

        task.setTitle(normalizedTitle);
        task.setDescription(request.description() != null ? request.description().trim() : null);
        task.setStatus(request.status());
        task.setPriority(request.priority());
        task.setDueDate(request.dueDate());

        return TaskResponse.from(saveOrThrowDuplicate(task, normalizedTitle));
    }

    @Transactional
    public TaskResponse updateStatus(Long id, TaskStatus newStatus) {
        Task task = findOrThrow(id);
        if (newStatus != TaskStatus.DONE
                && task.getStatus() == TaskStatus.DONE
                && taskRepository.existsByTitleIgnoreCaseAndStatusNotAndIdNot(task.getTitle(), TaskStatus.DONE, id)) {
            throw new DuplicateTaskTitleException(task.getTitle());
        }
        task.setStatus(newStatus);
        return TaskResponse.from(saveOrThrowDuplicate(task, task.getTitle()));
    }

    @Transactional
    public void delete(Long id) {
        Task task = findOrThrow(id);
        taskRepository.delete(task);
    }

    private Task saveOrThrowDuplicate(Task task, String title) {
        try {
            return taskRepository.saveAndFlush(task);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateTaskTitleException(title);
        }
    }

    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private Task findOrThrow(Long id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new TaskNotFoundException(id));
    }
}
