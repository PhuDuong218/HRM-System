package com.hrm.controller;

import com.hrm.dto.ProjectDTOs.ProjectExpenseDecisionRequest;
import com.hrm.dto.ProjectDTOs.ProjectExpenseRequest;
import com.hrm.dto.ProjectDTOs.ProjectExpenseResponse;
import com.hrm.dto.ProjectDTOs.ProjectExpenseSummaryResponse;
import com.hrm.dto.ProjectDTOs.ProjectIssueRequest;
import com.hrm.dto.ProjectDTOs.ProjectIssueResolveRequest;
import com.hrm.dto.ProjectDTOs.ProjectIssueResponse;
import com.hrm.dto.ProjectDTOs.ProjectMemberEndRequest;
import com.hrm.dto.ProjectDTOs.ProjectMemberRequest;
import com.hrm.dto.ProjectDTOs.ProjectMemberResponse;
import com.hrm.dto.ProjectDTOs.ProjectMemberUpdateRequest;
import com.hrm.dto.ProjectDTOs.ProjectProgressReportRequest;
import com.hrm.dto.ProjectDTOs.ProjectProgressReportResponse;
import com.hrm.dto.ProjectDTOs.ProjectRequest;
import com.hrm.dto.ProjectDTOs.ProjectResponse;
import com.hrm.dto.ProjectDTOs.ProjectStatusUpdateRequest;
import com.hrm.dto.ProjectDTOs.ProjectTaskRequest;
import com.hrm.dto.ProjectDTOs.ProjectTaskResponse;
import com.hrm.dto.ProjectDTOs.ProjectTaskStatusUpdateRequest;
import com.hrm.enums.ProjectExpenseStatus;
import com.hrm.enums.ProjectIssueSeverity;
import com.hrm.enums.ProjectIssueStatus;
import com.hrm.enums.ProjectIssueType;
import com.hrm.enums.ProjectPriority;
import com.hrm.enums.ProjectStatus;
import com.hrm.enums.ProjectTaskStatus;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.ProjectOperationsService;
import com.hrm.service.ProjectService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/projects", "/projects"})
@PreAuthorize("hasAnyRole('ADMIN', 'HR')")
public class ProjectController {

    private final ProjectService projectService;
    private final ProjectOperationsService operationsService;

    public ProjectController(ProjectService projectService, ProjectOperationsService operationsService) {
        this.projectService = projectService;
        this.operationsService = operationsService;
    }

    // ===== PROJECTS =====

    @GetMapping
    public List<ProjectResponse> list(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "status", required = false) ProjectStatus status) {
        return projectService.listProjects(keyword, status);
    }

    @GetMapping("/{projectId}")
    public ProjectResponse getById(@PathVariable("projectId") Long projectId) {
        return projectService.getProjectById(projectId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse create(
            @Valid @RequestBody ProjectRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return projectService.createProject(body, actor);
    }

    @PutMapping("/{projectId}")
    public ProjectResponse update(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectRequest body) {
        return projectService.updateProject(projectId, body);
    }

    @PatchMapping("/{projectId}/status")
    public ProjectResponse updateStatus(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectStatusUpdateRequest body) {
        return projectService.updateProjectStatus(projectId, body.status());
    }

    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("projectId") Long projectId) {
        projectService.deleteProject(projectId);
    }

    // ===== MEMBERS =====

    @GetMapping("/{projectId}/members")
    public List<ProjectMemberResponse> listMembers(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "activeOnly", required = false) Boolean activeOnly) {
        return projectService.listMembers(projectId, activeOnly);
    }

    @PostMapping("/{projectId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectMemberResponse addMember(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectMemberRequest body) {
        return projectService.addMember(projectId, body);
    }

    @PutMapping("/{projectId}/members/{memberId}")
    public ProjectMemberResponse updateMember(
            @PathVariable("projectId") Long projectId,
            @PathVariable("memberId") Long memberId,
            @Valid @RequestBody ProjectMemberUpdateRequest body) {
        return projectService.updateMember(projectId, memberId, body);
    }

    @PatchMapping("/{projectId}/members/{memberId}/leave")
    public ProjectMemberResponse endMemberParticipation(
            @PathVariable("projectId") Long projectId,
            @PathVariable("memberId") Long memberId,
            @Valid @RequestBody ProjectMemberEndRequest body) {
        return projectService.endMemberParticipation(projectId, memberId, body);
    }

    // ===== TASKS (ĐẦU VIỆC) =====

    @GetMapping("/{projectId}/tasks")
    public List<ProjectTaskResponse> listTasks(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "status", required = false) ProjectTaskStatus status,
            @RequestParam(name = "priority", required = false) ProjectPriority priority,
            @RequestParam(name = "assigneeId", required = false) Long assigneeId) {
        return operationsService.listTasks(projectId, status, priority, assigneeId);
    }

    @PostMapping("/{projectId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectTaskResponse createTask(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectTaskRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createTask(projectId, body, actor);
    }

    @PutMapping("/{projectId}/tasks/{taskId}")
    public ProjectTaskResponse updateTask(
            @PathVariable("projectId") Long projectId,
            @PathVariable("taskId") Long taskId,
            @Valid @RequestBody ProjectTaskRequest body) {
        return operationsService.updateTask(projectId, taskId, body);
    }

    @PatchMapping("/{projectId}/tasks/{taskId}/status")
    public ProjectTaskResponse updateTaskStatus(
            @PathVariable("projectId") Long projectId,
            @PathVariable("taskId") Long taskId,
            @Valid @RequestBody ProjectTaskStatusUpdateRequest body) {
        return operationsService.updateTaskStatus(projectId, taskId, body);
    }

    @DeleteMapping("/{projectId}/tasks/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTask(
            @PathVariable("projectId") Long projectId,
            @PathVariable("taskId") Long taskId) {
        operationsService.deleteTask(projectId, taskId);
    }

    // ===== PROGRESS REPORTS (BÁO CÁO TIẾN ĐỘ) =====

    @GetMapping("/{projectId}/reports")
    public List<ProjectProgressReportResponse> listReports(@PathVariable("projectId") Long projectId) {
        return operationsService.listReports(projectId);
    }

    @PostMapping("/{projectId}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectProgressReportResponse createReport(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectProgressReportRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createReport(projectId, body, actor);
    }

    // ===== ISSUES (RỦI RO / VẤN ĐỀ PHÁT SINH) =====

    @GetMapping("/{projectId}/issues")
    public List<ProjectIssueResponse> listIssues(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "status", required = false) ProjectIssueStatus status,
            @RequestParam(name = "severity", required = false) ProjectIssueSeverity severity,
            @RequestParam(name = "issueType", required = false) ProjectIssueType issueType) {
        return operationsService.listIssues(projectId, status, severity, issueType);
    }

    @PostMapping("/{projectId}/issues")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectIssueResponse createIssue(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectIssueRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createIssue(projectId, body, actor);
    }

    @PutMapping("/{projectId}/issues/{issueId}")
    public ProjectIssueResponse updateIssue(
            @PathVariable("projectId") Long projectId,
            @PathVariable("issueId") Long issueId,
            @Valid @RequestBody ProjectIssueRequest body) {
        return operationsService.updateIssue(projectId, issueId, body);
    }

    @PatchMapping("/{projectId}/issues/{issueId}/resolve")
    public ProjectIssueResponse resolveIssue(
            @PathVariable("projectId") Long projectId,
            @PathVariable("issueId") Long issueId,
            @Valid @RequestBody ProjectIssueResolveRequest body) {
        return operationsService.resolveIssue(projectId, issueId, body);
    }

    @DeleteMapping("/{projectId}/issues/{issueId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteIssue(
            @PathVariable("projectId") Long projectId,
            @PathVariable("issueId") Long issueId) {
        operationsService.deleteIssue(projectId, issueId);
    }

    // ===== EXPENSES & BUDGET SUMMARY (CHI PHÍ PHÁT SINH & NGÂN SÁCH) =====

    @GetMapping("/{projectId}/expenses")
    public ProjectExpenseSummaryResponse listExpenses(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "status", required = false) ProjectExpenseStatus status) {
        return operationsService.getExpenseSummary(projectId, status);
    }

    @PostMapping("/{projectId}/expenses")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectExpenseResponse createExpense(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectExpenseRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createExpense(projectId, body, actor);
    }

    @PutMapping("/{projectId}/expenses/{expenseId}")
    public ProjectExpenseResponse updateExpense(
            @PathVariable("projectId") Long projectId,
            @PathVariable("expenseId") Long expenseId,
            @Valid @RequestBody ProjectExpenseRequest body) {
        return operationsService.updateExpense(projectId, expenseId, body);
    }

    @PatchMapping("/{projectId}/expenses/{expenseId}/approve")
    public ProjectExpenseResponse approveExpense(
            @PathVariable("projectId") Long projectId,
            @PathVariable("expenseId") Long expenseId,
            @Valid @RequestBody(required = false) ProjectExpenseDecisionRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.approveExpense(projectId, expenseId, body, actor);
    }

    @PatchMapping("/{projectId}/expenses/{expenseId}/reject")
    public ProjectExpenseResponse rejectExpense(
            @PathVariable("projectId") Long projectId,
            @PathVariable("expenseId") Long expenseId,
            @Valid @RequestBody ProjectExpenseDecisionRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.rejectExpense(projectId, expenseId, body, actor);
    }

    @DeleteMapping("/{projectId}/expenses/{expenseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteExpense(
            @PathVariable("projectId") Long projectId,
            @PathVariable("expenseId") Long expenseId) {
        operationsService.deleteExpense(projectId, expenseId);
    }
}
