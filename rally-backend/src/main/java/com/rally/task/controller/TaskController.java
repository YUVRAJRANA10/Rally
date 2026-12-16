package com.rally.task.controller;

import com.rally.shared.security.SecurityUtils;
import com.rally.task.domain.TaskStatus;
import com.rally.task.dto.CreateTaskRequest;
import com.rally.task.dto.TaskResponse;
import com.rally.task.dto.UpdateTaskRequest;
import com.rally.task.dto.UpdateTaskStatusRequest;
import com.rally.task.service.TaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/rallies/{rallyId}/tasks")
@PreAuthorize("@rallyAuthz.isActiveMember(#rallyId, authentication.principal)")
@Tag(name = "Tasks", description = "Member-only rally workspace task management")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping
    @Operation(summary = "List tasks for a rally")
    public ResponseEntity<List<TaskResponse>> listTasks(
            @PathVariable UUID rallyId,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) UUID assigneeId) {
        return ResponseEntity.ok(taskService.listTasks(rallyId, status, assigneeId));
    }

    @PostMapping
    @Operation(summary = "Create a task in a rally workspace")
    public ResponseEntity<TaskResponse> createTask(
            @PathVariable UUID rallyId,
            @Valid @RequestBody CreateTaskRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taskService.createTask(rallyId, currentUserId, request));
    }

    @GetMapping("/{taskId}")
    @Operation(summary = "Get a task by ID")
    public ResponseEntity<TaskResponse> getTask(
            @PathVariable UUID rallyId,
            @PathVariable UUID taskId) {
        return ResponseEntity.ok(taskService.getTask(rallyId, taskId));
    }

    @PutMapping("/{taskId}")
    @Operation(summary = "Update a task")
    public ResponseEntity<TaskResponse> updateTask(
            @PathVariable UUID rallyId,
            @PathVariable UUID taskId,
            @Valid @RequestBody UpdateTaskRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(taskService.updateTask(rallyId, taskId, currentUserId, request));
    }

    @PatchMapping("/{taskId}/status")
    @Operation(summary = "Update task status (TODO, IN_PROGRESS, DONE)")
    public ResponseEntity<TaskResponse> updateTaskStatus(
            @PathVariable UUID rallyId,
            @PathVariable UUID taskId,
            @Valid @RequestBody UpdateTaskStatusRequest request) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(taskService.updateTaskStatus(rallyId, taskId, currentUserId, request.status()));
    }

    @DeleteMapping("/{taskId}")
    @Operation(summary = "Delete a task (creator or rally owner)")
    public ResponseEntity<Void> deleteTask(
            @PathVariable UUID rallyId,
            @PathVariable UUID taskId) {
        UUID currentUserId = SecurityUtils.getCurrentUserId();
        taskService.deleteTask(rallyId, taskId, currentUserId);
        return ResponseEntity.noContent().build();
    }
}
