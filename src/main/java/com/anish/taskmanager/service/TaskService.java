package com.anish.taskmanager.service;

import com.anish.taskmanager.dto.TaskRequest;
import com.anish.taskmanager.dto.TaskResponse;
import com.anish.taskmanager.dto.TaskSummary;
import com.anish.taskmanager.exception.ResourceNotFoundException;
import com.anish.taskmanager.model.Priority;
import com.anish.taskmanager.model.Task;
import com.anish.taskmanager.model.TaskStatus;
import com.anish.taskmanager.model.User;
import com.anish.taskmanager.repository.TaskRepository;
import com.anish.taskmanager.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * Business logic for tasks. Controllers stay thin and only deal with HTTP;
 * this class decides what "overdue" means, applies defaults, and makes sure
 * every read and write is limited to the current user's tasks.
 */
@Service
public class TaskService {

    /** Which tasks to list. */
    public enum Filter { ALL, TODO, IN_PROGRESS, DONE, OVERDUE, DUE_THIS_WEEK }

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public TaskService(TaskRepository taskRepository, UserRepository userRepository, Clock clock) {
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> list(String email, Filter filter, String sortBy) {
        Long ownerId = currentUser(email).getId();
        LocalDate today = LocalDate.now(clock);

        List<Task> tasks = switch (filter) {
            case ALL -> taskRepository.findByOwnerId(ownerId);
            case TODO -> taskRepository.findByOwnerIdAndStatus(ownerId, TaskStatus.TODO);
            case IN_PROGRESS -> taskRepository.findByOwnerIdAndStatus(ownerId, TaskStatus.IN_PROGRESS);
            case DONE -> taskRepository.findByOwnerIdAndStatus(ownerId, TaskStatus.DONE);
            case OVERDUE -> taskRepository.findOverdue(ownerId, today);
            case DUE_THIS_WEEK -> taskRepository.findDueBetween(ownerId, today, today.plusDays(6));
        };

        return tasks.stream()
                .sorted(comparatorFor(sortBy))
                .map(t -> TaskResponse.from(t, today))
                .toList();
    }

    @Transactional(readOnly = true)
    public TaskResponse get(String email, Long id) {
        return TaskResponse.from(findOwned(email, id), LocalDate.now(clock));
    }

    @Transactional
    public TaskResponse create(String email, TaskRequest request) {
        Task task = new Task(currentUser(email));
        apply(task, request);
        return TaskResponse.from(taskRepository.save(task), LocalDate.now(clock));
    }

    @Transactional
    public TaskResponse update(String email, Long id, TaskRequest request) {
        Task task = findOwned(email, id);
        apply(task, request);
        // flush so @PreUpdate runs and updatedAt is current in the response
        return TaskResponse.from(taskRepository.saveAndFlush(task), LocalDate.now(clock));
    }

    @Transactional
    public void delete(String email, Long id) {
        taskRepository.delete(findOwned(email, id));
    }

    @Transactional(readOnly = true)
    public TaskSummary summary(String email) {
        Long ownerId = currentUser(email).getId();
        long overdue = taskRepository.findOverdue(ownerId, LocalDate.now(clock)).size();
        return new TaskSummary(
                taskRepository.countByOwnerIdAndStatus(ownerId, TaskStatus.TODO),
                taskRepository.countByOwnerIdAndStatus(ownerId, TaskStatus.IN_PROGRESS),
                taskRepository.countByOwnerIdAndStatus(ownerId, TaskStatus.DONE),
                overdue
        );
    }

    // ---- helpers ----

    private void apply(Task task, TaskRequest request) {
        task.setTitle(request.title().trim());
        task.setDescription(request.description());
        task.setDueDate(request.dueDate());
        task.setStatus(request.status() != null ? request.status() : TaskStatus.TODO);
        task.setPriority(request.priority() != null ? request.priority() : Priority.MEDIUM);
    }

    /**
     * Looks up a task by id AND owner. If it belongs to someone else we return
     * 404 rather than 403, so we don't reveal that the id exists.
     */
    private Task findOwned(String email, Long id) {
        Long ownerId = currentUser(email).getId();
        return taskRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Task " + id + " not found"));
    }

    private User currentUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    /**
     * Sorting happens in Java rather than SQL. One user's task list is small, and this
     * gives exact control: priority uses the enum's declared order (HIGH > MEDIUM > LOW)
     * instead of alphabetical text order, and tasks with no deadline always go last.
     */
    private Comparator<Task> comparatorFor(String sortBy) {
        Comparator<Task> byDeadline = Comparator.comparing(Task::getDueDate,
                Comparator.nullsLast(Comparator.naturalOrder()));
        Comparator<Task> newestFirst = Comparator.comparing(Task::getCreatedAt).reversed();

        return switch (sortBy == null ? "" : sortBy) {
            case "priority" -> Comparator.comparing(Task::getPriority).reversed().thenComparing(byDeadline);
            case "created" -> newestFirst;
            case "title" -> Comparator.comparing(Task::getTitle, String.CASE_INSENSITIVE_ORDER);
            default -> byDeadline.thenComparing(newestFirst);
        };
    }
}
