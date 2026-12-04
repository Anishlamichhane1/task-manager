package com.anish.taskmanager.dto;

import com.anish.taskmanager.model.Priority;
import com.anish.taskmanager.model.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * What the client sends to create or update a task. status and priority
 * are optional; the service fills in defaults when they are missing.
 */
public record TaskRequest(
        @NotBlank @Size(max = 120) String title,
        @Size(max = 1000) String description,
        LocalDate dueDate,
        TaskStatus status,
        Priority priority
) {
}
