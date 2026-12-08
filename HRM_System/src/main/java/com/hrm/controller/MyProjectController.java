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

/**
 * Controller phục vụ nhân viên xem và thao tác với các dự án mình tham gia tại đường dẫn gốc {@code /api/me/projects}.
 * Dùng {@code @RestController}, {@code @RequestMapping("/api/me/projects")} và {@code @PreAuthorize("isAuthenticated()")} để yêu cầu người dùng phải đăng nhập.
 */
@RestController
@RequestMapping("/api/me/projects")
@PreAuthorize("isAuthenticated()")
public class MyProjectController {

    private final ProjectService projectService;
    private final ProjectOperationsService operationsService;

    /**
     * Khởi tạo controller và tiêm {@code ProjectService}, {@code ProjectOperationsService} xử lý danh sách và tác vụ dự án.
     */
    public MyProjectController(ProjectService projectService, ProjectOperationsService operationsService) {
        this.projectService = projectService;
        this.operationsService = operationsService;
    }

    /**
     * Chức năng: Lấy danh sách các dự án mà nhân viên hiện tại đang tham gia (GET {@code /api/me/projects}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount actor}.
     * Xử lý & Kết quả: Gọi {@code projectService.getMyProjects(actor)}, trả về {@code List<MyProjectResponse>}.
     */
    @GetMapping
    public List<MyProjectResponse> myProjects(@AuthenticationPrincipal AuthenticatedAccount actor) {
        return projectService.getMyProjects(actor);
    }

    /**
     * Chức năng: Lấy danh sách công việc (task) của nhân viên hiện tại trong một dự án cụ thể (GET {@code /api/me/projects/{projectId}/tasks}).
     * Đầu vào: {@code @PathVariable("projectId") Long projectId} và {@code @AuthenticationPrincipal AuthenticatedAccount actor}.
     * Xử lý & Kết quả: Gọi {@code operationsService.listMyProjectTasks(projectId, actor)}, trả về {@code List<ProjectTaskResponse>}.
     */
    @GetMapping("/{projectId}/tasks")
    public List<ProjectTaskResponse> myTasks(
            @PathVariable("projectId") Long projectId,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.listMyProjectTasks(projectId, actor);
    }

    /**
     * Chức năng: Cập nhật trạng thái công việc trong dự án của nhân viên (PATCH hoặc PUT {@code /api/me/projects/{projectId}/tasks/{taskId}/status}).
     * Đầu vào: {@code @PathVariable} {@code projectId}, {@code taskId}, {@code @Valid @RequestBody ProjectTaskStatusUpdateRequest body} và {@code @AuthenticationPrincipal AuthenticatedAccount actor}.
     * Xử lý & Kết quả: Gọi {@code operationsService.updateMyTaskStatus(projectId, taskId, body, actor)}, trả về {@code ProjectTaskResponse}.
     */
    @RequestMapping(value = "/{projectId}/tasks/{taskId}/status", method = {RequestMethod.PATCH, RequestMethod.PUT})
    public ProjectTaskResponse updateMyTaskStatus(
            @PathVariable("projectId") Long projectId,
            @PathVariable("taskId") Long taskId,
            @Valid @RequestBody ProjectTaskStatusUpdateRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.updateMyTaskStatus(projectId, taskId, body, actor);
    }

    /**
     * Chức năng: Lấy danh sách báo cáo tiến độ do nhân viên gửi trong dự án (GET {@code /api/me/projects/{projectId}/reports}).
     * Đầu vào: {@code @PathVariable("projectId") Long projectId} và {@code @AuthenticationPrincipal AuthenticatedAccount actor}.
     * Xử lý & Kết quả: Gọi {@code operationsService.listMyProjectReports(projectId, actor)}, trả về {@code List<ProjectProgressReportResponse>}.
     */
    @GetMapping("/{projectId}/reports")
    public List<ProjectProgressReportResponse> myProjectReports(
            @PathVariable("projectId") Long projectId,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.listMyProjectReports(projectId, actor);
    }

    /**
     * Chức năng: Tạo mới báo cáo tiến độ công việc trong dự án (POST {@code /api/me/projects/{projectId}/reports}), trả về {@code 201 Created}.
     * Đầu vào: {@code @PathVariable("projectId") Long projectId}, {@code @Valid @RequestBody ProjectProgressReportRequest body} và {@code @AuthenticationPrincipal AuthenticatedAccount actor}.
     * Xử lý & Kết quả: Gọi {@code operationsService.createMyProjectReport(projectId, body, actor)}, trả về {@code ProjectProgressReportResponse}.
     */
    @PostMapping("/{projectId}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectProgressReportResponse createMyProjectReport(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectProgressReportRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createMyProjectReport(projectId, body, actor);
    }

    /**
     * Chức năng: Lấy danh sách sự cố/vướng mắc (issues) của nhân viên trong dự án (GET {@code /api/me/projects/{projectId}/issues}).
     * Đầu vào: {@code @PathVariable("projectId") Long projectId} và {@code @AuthenticationPrincipal AuthenticatedAccount actor}.
     * Xử lý & Kết quả: Gọi {@code operationsService.listMyProjectIssues(projectId, actor)}, trả về {@code List<ProjectIssueResponse>}.
     */
    @GetMapping("/{projectId}/issues")
    public List<ProjectIssueResponse> myProjectIssues(
            @PathVariable("projectId") Long projectId,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.listMyProjectIssues(projectId, actor);
    }

    /**
     * Chức năng: Báo cáo mới một sự cố/vướng mắc phát sinh trong dự án (POST {@code /api/me/projects/{projectId}/issues}), trả về {@code 201 Created}.
     * Đầu vào: {@code @PathVariable("projectId") Long projectId}, {@code @Valid @RequestBody ProjectIssueRequest body} và {@code @AuthenticationPrincipal AuthenticatedAccount actor}.
     * Xử lý & Kết quả: Gọi {@code operationsService.createMyProjectIssue(projectId, body, actor)}, trả về {@code ProjectIssueResponse}.
     */
    @PostMapping("/{projectId}/issues")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectIssueResponse createMyProjectIssue(
            @PathVariable("projectId") Long projectId,
            @Valid @RequestBody ProjectIssueRequest body,
            @AuthenticationPrincipal AuthenticatedAccount actor) {
        return operationsService.createMyProjectIssue(projectId, body, actor);
    }
}
