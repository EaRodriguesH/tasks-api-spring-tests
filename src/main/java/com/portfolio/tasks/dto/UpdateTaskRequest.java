package com.portfolio.tasks.dto;

import com.portfolio.tasks.model.TaskPriority;
import com.portfolio.tasks.model.TaskStatus;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateTaskRequest(
        @NotBlank(message = "Title is required")
        @Size(min = 3, max = 120, message = "Title must be between 3 and 120 characters")
        String title,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        @NotNull(message = "Status is required")
        TaskStatus status,

        @NotNull(message = "Priority is required")
        TaskPriority priority,

        LocalDate dueDate
) {
    public UpdateTaskRequest {
        title = title != null ? title.trim() : null;
        description = description != null ? description.trim() : null;
    }

    @AssertTrue(message = "Due date year must not exceed 2100")
    public boolean isDueDateYearReasonable() {
        return dueDate == null || dueDate.getYear() <= 2100;
    }
}
