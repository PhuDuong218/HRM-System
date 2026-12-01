package com.hrm.controller;

import com.hrm.dto.ProjectDTOs.MyProjectResponse;
import com.hrm.dto.ProjectDTOs.ProjectIssueRequest;
import com.hrm.dto.ProjectDTOs.ProjectIssueResponse;
import com.hrm.dto.ProjectDTOs.ProjectProgressReportRequest;
import com.hrm.dto.ProjectDTOs.ProjectProgressReportResponse;
import com.hrm.dto.ProjectDTOs.ProjectTaskResponse;
import com.hrm.dto.ProjectDTOs.ProjectTaskStatusUpdateRequest;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.ProjectOperationsService;
import com.hrm.service.ProjectService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/me/projects")
@PreAuthorize("isAuthenticated()")
public class MyProjectController {

    private final ProjectService projectService;
    private final ProjectOperationsService operationsService;

    public MyProjectController(ProjectService projectService, ProjectOperationsService operationsService) {
        this.projectService = projectService;
        this.operationsService = operationsService;
    }

    @GetMapping
    public List<MyProjectResponse> myProjects(@AuthenticationPrincipal AuthenticatedAccount actor) {
        return projectService.getMyProjects(actor);
    }

    @GetMapping("/{projectId}/tasks")
    public List<ProjectTaskResponse> myTasks(
            @PathVariable("projectId") Long projectId,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.listMyProjectTasks(projectId, actor);
    }

    @RequestMapping(value = "/{projectId}/tasks/{taskId}/status", method = {RequestMethod.PATCH, RequestMethod.PUT})
    public ProjectTaskResponse updateMyTaskStatus(
            @PathVariable("projectId") Long projectId,
            @PathVariable("taskId") Long taskId,
            @Valid @RequestBody ProjectTaskStatusUpdateRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.updateMyTaskStatus(projectId, taskId, body, actor);
    }

    @GetMapping("/{projectId}/reports")
    public List<ProjectProgressReportResponse> myProjectReports(
            @PathVariable("projectId") Long projectId,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.listMyProjectReports(projectId, actor);
    }

    @PostMapping("/{projectId}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectProgressReportResponse createMyProjectReport(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectProgressReportRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createMyProjectReport(projectId, body, actor);
    }

    @GetMapping("/{projectId}/issues")
    public List<ProjectIssueResponse> myProjectIssues(
            @PathVariable("projectId") Long projectId,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.listMyProjectIssues(projectId, actor);
    }

    @PostMapping("/{projectId}/issues")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectIssueResponse createMyProjectIssue(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectIssueRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createMyProjectIssue(projectId, body, actor);
    }
}
