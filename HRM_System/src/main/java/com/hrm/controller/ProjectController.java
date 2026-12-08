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

/**
 * Controller REST quản lý toàn bộ nghiệp vụ Dự án: thông tin dự án, thành viên tham gia,
 * đầu việc (tasks), báo cáo tiến độ, vấn đề/rủi ro và chi phí/ngân sách dự án.
 * Đường dẫn gốc: /api/projects hoặc /projects.
 * Annotation: @RestController (API trả JSON), @RequestMapping (khai báo URL gốc),
 * @PreAuthorize("hasAnyRole('ADMIN', 'HR')") (chỉ cho phép ADMIN hoặc HR truy cập).
 */
@RestController
@RequestMapping({"/api/projects", "/projects"})
@PreAuthorize("hasAnyRole('ADMIN', 'HR')")
public class ProjectController {

    private final ProjectService projectService;
    private final ProjectOperationsService operationsService;

    /**
     * Khởi tạo controller và tiêm các service xử lý nghiệp vụ dự án.
     *
     * @param projectService service quản lý thông tin dự án và thành viên
     * @param operationsService service quản lý đầu việc, báo cáo tiến độ, vấn đề và chi phí
     */
    public ProjectController(ProjectService projectService, ProjectOperationsService operationsService) {
        this.projectService = projectService;
        this.operationsService = operationsService;
    }

    // ===== PROJECTS =====

    /**
     * Chức năng: Lấy danh sách dự án theo từ khóa và trạng thái (GET /api/projects).
     * Đầu vào: @RequestParam keyword, status (tùy chọn để lọc danh sách).
     * Xử lý & Kết quả: Gọi projectService.listProjects và trả về List<ProjectResponse>.
     */
    @GetMapping
    public List<ProjectResponse> list(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "status", required = false) ProjectStatus status) {
        return projectService.listProjects(keyword, status);
    }

    /**
     * Chức năng: Xem thông tin chi tiết một dự án (GET /api/projects/{projectId}).
     * Đầu vào: @PathVariable projectId là mã định danh dự án.
     * Xử lý & Kết quả: Gọi projectService.getProjectById và trả về ProjectResponse.
     */
    @GetMapping("/{projectId}")
    public ProjectResponse getById(@PathVariable("projectId") Long projectId) {
        return projectService.getProjectById(projectId);
    }

    /**
     * Chức năng: Tạo mới một dự án (POST /api/projects, trả mã 201 CREATED).
     * Đầu vào: @Valid @RequestBody ProjectRequest (kiểm tra hợp lệ dữ liệu đầu vào),
     * @AuthenticationPrincipal actor (lấy thông tin tài khoản đang đăng nhập).
     * Xử lý & Kết quả: Gọi projectService.createProject và trả về ProjectResponse vừa tạo.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse create(
            @Valid @RequestBody ProjectRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return projectService.createProject(body, actor);
    }

    /**
     * Chức năng: Cập nhật thông tin dự án (PUT /api/projects/{projectId}).
     * Đầu vào: @PathVariable projectId, @Valid @RequestBody ProjectRequest body.
     * Xử lý & Kết quả: Gọi projectService.updateProject và trả về ProjectResponse sau cập nhật.
     */
    @PutMapping("/{projectId}")
    public ProjectResponse update(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectRequest body) {
        return projectService.updateProject(projectId, body);
    }

    /**
     * Chức năng: Cập nhật nhanh trạng thái dự án (PATCH /api/projects/{projectId}/status).
     * Đầu vào: @PathVariable projectId, @Valid @RequestBody ProjectStatusUpdateRequest body.
     * Xử lý & Kết quả: Gọi projectService.updateProjectStatus và trả về ProjectResponse.
     */
    @PatchMapping("/{projectId}/status")
    public ProjectResponse updateStatus(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectStatusUpdateRequest body) {
        return projectService.updateProjectStatus(projectId, body.status());
    }

    /**
     * Chức năng: Xóa dự án theo mã (DELETE /api/projects/{projectId}, trả mã 204 NO_CONTENT).
     * Đầu vào: @PathVariable projectId.
     * Xử lý & Kết quả: Gọi projectService.deleteProject để xóa dự án.
     */
    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("projectId") Long projectId) {
        projectService.deleteProject(projectId);
    }

    // ===== MEMBERS =====

    /**
     * Chức năng: Lấy danh sách thành viên tham gia dự án (GET /api/projects/{projectId}/members).
     * Đầu vào: @PathVariable projectId, @RequestParam activeOnly (tùy chọn lọc thành viên đang tham gia).
     * Xử lý & Kết quả: Gọi projectService.listMembers và trả về List<ProjectMemberResponse>.
     */
    @GetMapping("/{projectId}/members")
    public List<ProjectMemberResponse> listMembers(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "activeOnly", required = false) Boolean activeOnly) {
        return projectService.listMembers(projectId, activeOnly);
    }

    /**
     * Chức năng: Thêm nhân sự vào dự án (POST /api/projects/{projectId}/members, trả mã 201 CREATED).
     * Đầu vào: @PathVariable projectId, @Valid @RequestBody ProjectMemberRequest body.
     * Xử lý & Kết quả: Gọi projectService.addMember và trả về ProjectMemberResponse.
     */
    @PostMapping("/{projectId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectMemberResponse addMember(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectMemberRequest body) {
        return projectService.addMember(projectId, body);
    }

    /**
     * Chức năng: Cập nhật vai trò hoặc thông tin tham gia của thành viên (PUT /api/projects/{projectId}/members/{memberId}).
     * Đầu vào: @PathVariable projectId, memberId; @Valid @RequestBody ProjectMemberUpdateRequest body.
     * Xử lý & Kết quả: Gọi projectService.updateMember và trả về ProjectMemberResponse.
     */
    @PutMapping("/{projectId}/members/{memberId}")
    public ProjectMemberResponse updateMember(
            @PathVariable("projectId") Long projectId,
            @PathVariable("memberId") Long memberId,
            @Valid @RequestBody ProjectMemberUpdateRequest body) {
        return projectService.updateMember(projectId, memberId, body);
    }

    /**
     * Chức năng: Ghi nhận thành viên rời/kết thúc tham gia dự án (PATCH /api/projects/{projectId}/members/{memberId}/leave).
     * Đầu vào: @PathVariable projectId, memberId; @Valid @RequestBody ProjectMemberEndRequest body.
     * Xử lý & Kết quả: Gọi projectService.endMemberParticipation và trả về ProjectMemberResponse.
     */
    @PatchMapping("/{projectId}/members/{memberId}/leave")
    public ProjectMemberResponse endMemberParticipation(
            @PathVariable("projectId") Long projectId,
            @PathVariable("memberId") Long memberId,
            @Valid @RequestBody ProjectMemberEndRequest body) {
        return projectService.endMemberParticipation(projectId, memberId, body);
    }

    // ===== TASKS (ĐẦU VIỆC) =====

    /**
     * Chức năng: Lấy danh sách đầu việc trong dự án (GET /api/projects/{projectId}/tasks).
     * Đầu vào: @PathVariable projectId; @RequestParam status, priority, assigneeId (tùy chọn lọc).
     * Xử lý & Kết quả: Gọi operationsService.listTasks và trả về List<ProjectTaskResponse>.
     */
    @GetMapping("/{projectId}/tasks")
    public List<ProjectTaskResponse> listTasks(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "status", required = false) ProjectTaskStatus status,
            @RequestParam(name = "priority", required = false) ProjectPriority priority,
            @RequestParam(name = "assigneeId", required = false) Long assigneeId) {
        return operationsService.listTasks(projectId, status, priority, assigneeId);
    }

    /**
     * Chức năng: Tạo đầu việc mới trong dự án (POST /api/projects/{projectId}/tasks, trả mã 201 CREATED).
     * Đầu vào: @PathVariable projectId, @Valid @RequestBody ProjectTaskRequest, @AuthenticationPrincipal actor.
     * Xử lý & Kết quả: Gọi operationsService.createTask và trả về ProjectTaskResponse.
     */
    @PostMapping("/{projectId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectTaskResponse createTask(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectTaskRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createTask(projectId, body, actor);
    }

    /**
     * Chức năng: Cập nhật thông tin đầu việc (PUT /api/projects/{projectId}/tasks/{taskId}).
     * Đầu vào: @PathVariable projectId, taskId; @Valid @RequestBody ProjectTaskRequest body.
     * Xử lý & Kết quả: Gọi operationsService.updateTask và trả về ProjectTaskResponse.
     */
    @PutMapping("/{projectId}/tasks/{taskId}")
    public ProjectTaskResponse updateTask(
            @PathVariable("projectId") Long projectId,
            @PathVariable("taskId") Long taskId,
            @Valid @RequestBody ProjectTaskRequest body) {
        return operationsService.updateTask(projectId, taskId, body);
    }

    /**
     * Chức năng: Cập nhật trạng thái hoàn thành đầu việc (PATCH /api/projects/{projectId}/tasks/{taskId}/status).
     * Đầu vào: @PathVariable projectId, taskId; @Valid @RequestBody ProjectTaskStatusUpdateRequest body.
     * Xử lý & Kết quả: Gọi operationsService.updateTaskStatus và trả về ProjectTaskResponse.
     */
    @PatchMapping("/{projectId}/tasks/{taskId}/status")
    public ProjectTaskResponse updateTaskStatus(
            @PathVariable("projectId") Long projectId,
            @PathVariable("taskId") Long taskId,
            @Valid @RequestBody ProjectTaskStatusUpdateRequest body) {
        return operationsService.updateTaskStatus(projectId, taskId, body);
    }

    /**
     * Chức năng: Xóa đầu việc khỏi dự án (DELETE /api/projects/{projectId}/tasks/{taskId}, trả mã 204 NO_CONTENT).
     * Đầu vào: @PathVariable projectId, taskId.
     * Xử lý & Kết quả: Gọi operationsService.deleteTask để xóa đầu việc.
     */
    @DeleteMapping("/{projectId}/tasks/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTask(
            @PathVariable("projectId") Long projectId,
            @PathVariable("taskId") Long taskId) {
        operationsService.deleteTask(projectId, taskId);
    }

    // ===== PROGRESS REPORTS (BÁO CÁO TIẾN ĐỘ) =====

    /**
     * Chức năng: Lấy danh sách báo cáo tiến độ của dự án (GET /api/projects/{projectId}/reports).
     * Đầu vào: @PathVariable projectId.
     * Xử lý & Kết quả: Gọi operationsService.listReports và trả về List<ProjectProgressReportResponse>.
     */
    @GetMapping("/{projectId}/reports")
    public List<ProjectProgressReportResponse> listReports(@PathVariable("projectId") Long projectId) {
        return operationsService.listReports(projectId);
    }

    /**
     * Chức năng: Tạo báo cáo tiến độ mới cho dự án (POST /api/projects/{projectId}/reports, trả mã 201 CREATED).
     * Đầu vào: @PathVariable projectId, @Valid @RequestBody ProjectProgressReportRequest, @AuthenticationPrincipal actor.
     * Xử lý & Kết quả: Gọi operationsService.createReport và trả về ProjectProgressReportResponse.
     */
    @PostMapping("/{projectId}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectProgressReportResponse createReport(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectProgressReportRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createReport(projectId, body, actor);
    }

    // ===== ISSUES (RỦI RO / VẤN ĐỀ PHÁT SINH) =====

    /**
     * Chức năng: Lấy danh sách vấn đề/rủi ro phát sinh trong dự án (GET /api/projects/{projectId}/issues).
     * Đầu vào: @PathVariable projectId; @RequestParam status, severity, issueType (tùy chọn lọc).
     * Xử lý & Kết quả: Gọi operationsService.listIssues và trả về List<ProjectIssueResponse>.
     */
    @GetMapping("/{projectId}/issues")
    public List<ProjectIssueResponse> listIssues(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "status", required = false) ProjectIssueStatus status,
            @RequestParam(name = "severity", required = false) ProjectIssueSeverity severity,
            @RequestParam(name = "issueType", required = false) ProjectIssueType issueType) {
        return operationsService.listIssues(projectId, status, severity, issueType);
    }

    /**
     * Chức năng: Ghi nhận vấn đề hoặc rủi ro mới của dự án (POST /api/projects/{projectId}/issues, trả mã 201 CREATED).
     * Đầu vào: @PathVariable projectId, @Valid @RequestBody ProjectIssueRequest, @AuthenticationPrincipal actor.
     * Xử lý & Kết quả: Gọi operationsService.createIssue và trả về ProjectIssueResponse.
     */
    @PostMapping("/{projectId}/issues")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectIssueResponse createIssue(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectIssueRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createIssue(projectId, body, actor);
    }

    /**
     * Chức năng: Cập nhật thông tin vấn đề/rủi ro (PUT /api/projects/{projectId}/issues/{issueId}).
     * Đầu vào: @PathVariable projectId, issueId; @Valid @RequestBody ProjectIssueRequest body.
     * Xử lý & Kết quả: Gọi operationsService.updateIssue và trả về ProjectIssueResponse.
     */
    @PutMapping("/{projectId}/issues/{issueId}")
    public ProjectIssueResponse updateIssue(
            @PathVariable("projectId") Long projectId,
            @PathVariable("issueId") Long issueId,
            @Valid @RequestBody ProjectIssueRequest body) {
        return operationsService.updateIssue(projectId, issueId, body);
    }

    /**
     * Chức năng: Đánh dấu xử lý xong vấn đề/rủi ro (PATCH /api/projects/{projectId}/issues/{issueId}/resolve).
     * Đầu vào: @PathVariable projectId, issueId; @Valid @RequestBody ProjectIssueResolveRequest body.
     * Xử lý & Kết quả: Gọi operationsService.resolveIssue và trả về ProjectIssueResponse.
     */
    @PatchMapping("/{projectId}/issues/{issueId}/resolve")
    public ProjectIssueResponse resolveIssue(
            @PathVariable("projectId") Long projectId,
            @PathVariable("issueId") Long issueId,
            @Valid @RequestBody ProjectIssueResolveRequest body) {
        return operationsService.resolveIssue(projectId, issueId, body);
    }

    /**
     * Chức năng: Xóa vấn đề/rủi ro khỏi dự án (DELETE /api/projects/{projectId}/issues/{issueId}, trả mã 204 NO_CONTENT).
     * Đầu vào: @PathVariable projectId, issueId.
     * Xử lý & Kết quả: Gọi operationsService.deleteIssue để xóa bản ghi.
     */
    @DeleteMapping("/{projectId}/issues/{issueId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteIssue(
            @PathVariable("projectId") Long projectId,
            @PathVariable("issueId") Long issueId) {
        operationsService.deleteIssue(projectId, issueId);
    }

    // ===== EXPENSES & BUDGET SUMMARY (CHI PHÍ PHÁT SINH & NGÂN SÁCH) =====

    /**
     * Chức năng: Xem tổng hợp chi phí và ngân sách dự án (GET /api/projects/{projectId}/expenses).
     * Đầu vào: @PathVariable projectId, @RequestParam status (tùy chọn lọc theo trạng thái duyệt chi phí).
     * Xử lý & Kết quả: Gọi operationsService.getExpenseSummary và trả về ProjectExpenseSummaryResponse.
     */
    @GetMapping("/{projectId}/expenses")
    public ProjectExpenseSummaryResponse listExpenses(
            @PathVariable("projectId") Long projectId,
            @RequestParam(name = "status", required = false) ProjectExpenseStatus status) {
        return operationsService.getExpenseSummary(projectId, status);
    }

    /**
     * Chức năng: Đề xuất/tạo khoản chi phí phát sinh cho dự án (POST /api/projects/{projectId}/expenses, trả mã 201 CREATED).
     * Đầu vào: @PathVariable projectId, @Valid @RequestBody ProjectExpenseRequest, @AuthenticationPrincipal actor.
     * Xử lý & Kết quả: Gọi operationsService.createExpense và trả về ProjectExpenseResponse.
     */
    @PostMapping("/{projectId}/expenses")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectExpenseResponse createExpense(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectExpenseRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createExpense(projectId, body, actor);
    }

    /**
     * Chức năng: Cập nhật thông tin khoản chi phí dự án (PUT /api/projects/{projectId}/expenses/{expenseId}).
     * Đầu vào: @PathVariable projectId, expenseId; @Valid @RequestBody ProjectExpenseRequest body.
     * Xử lý & Kết quả: Gọi operationsService.updateExpense và trả về ProjectExpenseResponse.
     */
    @PutMapping("/{projectId}/expenses/{expenseId}")
    public ProjectExpenseResponse updateExpense(
            @PathVariable("projectId") Long projectId,
            @PathVariable("expenseId") Long expenseId,
            @Valid @RequestBody ProjectExpenseRequest body) {
        return operationsService.updateExpense(projectId, expenseId, body);
    }

    /**
     * Chức năng: Phê duyệt khoản chi phí dự án (PATCH /api/projects/{projectId}/expenses/{expenseId}/approve).
     * Đầu vào: @PathVariable projectId, expenseId; @Valid @RequestBody(required = false) ghi chú duyệt; @AuthenticationPrincipal actor.
     * Xử lý & Kết quả: Gọi operationsService.approveExpense và trả về ProjectExpenseResponse.
     */
    @PatchMapping("/{projectId}/expenses/{expenseId}/approve")
    public ProjectExpenseResponse approveExpense(
            @PathVariable("projectId") Long projectId,
            @PathVariable("expenseId") Long expenseId,
            @Valid @RequestBody(required = false) ProjectExpenseDecisionRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.approveExpense(projectId, expenseId, body, actor);
    }

    /**
     * Chức năng: Từ chối khoản chi phí dự án (PATCH /api/projects/{projectId}/expenses/{expenseId}/reject).
     * Đầu vào: @PathVariable projectId, expenseId; @Valid @RequestBody lý do từ chối; @AuthenticationPrincipal actor.
     * Xử lý & Kết quả: Gọi operationsService.rejectExpense và trả về ProjectExpenseResponse.
     */
    @PatchMapping("/{projectId}/expenses/{expenseId}/reject")
    public ProjectExpenseResponse rejectExpense(
            @PathVariable("projectId") Long projectId,
            @PathVariable("expenseId") Long expenseId,
            @Valid @RequestBody ProjectExpenseDecisionRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.rejectExpense(projectId, expenseId, body, actor);
    }

    /**
     * Chức năng: Xóa khoản chi phí dự án (DELETE /api/projects/{projectId}/expenses/{expenseId}, trả mã 204 NO_CONTENT).
     * Đầu vào: @PathVariable projectId, expenseId.
     * Xử lý & Kết quả: Gọi operationsService.deleteExpense để xóa khoản chi phí.
     */
    @DeleteMapping("/{projectId}/expenses/{expenseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteExpense(
            @PathVariable("projectId") Long projectId,
            @PathVariable("expenseId") Long expenseId) {
        operationsService.deleteExpense(projectId, expenseId);
    }
}
