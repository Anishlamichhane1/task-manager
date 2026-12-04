package com.anish.taskmanager.controller;

import com.anish.taskmanager.dto.TaskRequest;
import com.anish.taskmanager.dto.TaskResponse;
import com.anish.taskmanager.dto.TaskSummary;
import com.anish.taskmanager.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for tasks. @AuthenticationPrincipal gives us the user that
 * JwtAuthFilter authenticated, so we never trust a user id sent by the client.
 */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    // GET /api/tasks?filter=OVERDUE&sort=priority
    @GetMapping
    public List<TaskResponse> list(@AuthenticationPrincipal UserDetails user,
                                   @RequestParam(defaultValue = "ALL") TaskService.Filter filter,
                                   @RequestParam(required = false) String sort) {
        return taskService.list(user.getUsername(), filter, sort);
    }

    @GetMapping("/summary")
    public TaskSummary summary(@AuthenticationPrincipal UserDetails user) {
        return taskService.summary(user.getUsername());
    }

    @GetMapping("/{id}")
    public TaskResponse get(@AuthenticationPrincipal UserDetails user, @PathVariable Long id) {
        return taskService.get(user.getUsername(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse create(@AuthenticationPrincipal UserDetails user,
                               @Valid @RequestBody TaskRequest request) {
        return taskService.create(user.getUsername(), request);
    }

    @PutMapping("/{id}")
    public TaskResponse update(@AuthenticationPrincipal UserDetails user,
                               @PathVariable Long id,
                               @Valid @RequestBody TaskRequest request) {
        return taskService.update(user.getUsername(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal UserDetails user, @PathVariable Long id) {
        taskService.delete(user.getUsername(), id);
    }
}
