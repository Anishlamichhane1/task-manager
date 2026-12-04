package com.anish.taskmanager.dto;

import com.anish.taskmanager.model.Priority;
import com.anish.taskmanager.model.Task;
import com.anish.taskmanager.model.TaskStatus;

import java.time.Instant;
import java.time.LocalDate;

/**
 * What the API returns for a task. We never return the JPA entity directly,
 * so internal fields (like the owner's password hash) can't leak out.
 */
public record TaskResponse(
        Long id,
        String title,
        String description,
        LocalDate dueDate,
        TaskStatus status,
        Priority priority,
        boolean overdue,
        Instant createdAt,
        Instant updatedAt
) {
    public static TaskResponse from(Task task, LocalDate today) {
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getDueDate(),
                task.getStatus(),
                task.getPriority(),
                task.isOverdue(today),
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }
}
