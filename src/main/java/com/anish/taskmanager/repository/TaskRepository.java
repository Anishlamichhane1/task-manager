package com.anish.taskmanager.repository;

import com.anish.taskmanager.model.Task;
import com.anish.taskmanager.model.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Every query is filtered by owner id, so one user can never read or change
 * another user's tasks, even by guessing an id.
 */
public interface TaskRepository extends JpaRepository<Task, Long> {

    Optional<Task> findByIdAndOwnerId(Long id, Long ownerId);

    List<Task> findByOwnerId(Long ownerId);

    List<Task> findByOwnerIdAndStatus(Long ownerId, TaskStatus status);

    /** Not done and due before today. */
    @Query("""
            SELECT t FROM Task t
            WHERE t.owner.id = :ownerId
              AND t.status <> com.anish.taskmanager.model.TaskStatus.DONE
              AND t.dueDate < :today
            """)
    List<Task> findOverdue(@Param("ownerId") Long ownerId, @Param("today") LocalDate today);

    /** Not done and due between two dates, inclusive (used for "due this week"). */
    @Query("""
            SELECT t FROM Task t
            WHERE t.owner.id = :ownerId
              AND t.status <> com.anish.taskmanager.model.TaskStatus.DONE
              AND t.dueDate BETWEEN :from AND :to
            """)
    List<Task> findDueBetween(@Param("ownerId") Long ownerId,
                              @Param("from") LocalDate from,
                              @Param("to") LocalDate to);

    long countByOwnerIdAndStatus(Long ownerId, TaskStatus status);
}
