package com.hrm.dto;

import com.hrm.enums.ProjectExpenseStatus;
import com.hrm.enums.ProjectIssueSeverity;
import com.hrm.enums.ProjectIssueStatus;
import com.hrm.enums.ProjectIssueType;
import com.hrm.enums.ProjectMemberRole;
import com.hrm.enums.ProjectPriority;
import com.hrm.enums.ProjectStatus;
import com.hrm.enums.ProjectTaskStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class ProjectDTOs {

    private ProjectDTOs() {}

    public record ProjectResponse(
            Long projectId,
            String projectCode,
            String projectName,
            String description,
            LocalDate startDate,
            LocalDate endDate,
            ProjectStatus status,
            BigDecimal budgetAmount,
            int progressPercent,
            ProjectPriority priority,
            int activeMemberCount,
            BigDecimal totalMonthlyAllowance,
            long totalTaskCount,
            long completedTaskCount,
            long openIssueCount,
            BigDecimal approvedExpenseTotal,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {}

    public record ProjectRequest(
            @NotBlank(message = "Mã dự án không được để trống")
            @Size(max = 50, message = "Mã dự án tối đa 50 ký tự")
            String projectCode,
            @NotBlank(message = "Tên dự án không được để trống")
            @Size(max = 200, message = "Tên dự án tối đa 200 ký tự")
            String projectName,
            @Size(max = 1000, message = "Mô tả tối đa 1000 ký tự")
            String description,
            @NotNull(message = "Ngày bắt đầu dự án không được để trống")
            LocalDate startDate,
            LocalDate endDate,
            @NotNull(message = "Trạng thái dự án không được để trống")
            ProjectStatus status,
            @DecimalMin(value = "0", message = "Ngân sách dự kiến phải lớn hơn hoặc bằng 0")
            BigDecimal budgetAmount,
            @Min(value = 0, message = "Tiến độ phải từ 0 đến 100%")
            @Max(value = 100, message = "Tiến độ phải từ 0 đến 100%")
            Integer progressPercent,
            ProjectPriority priority) {}

    public record ProjectStatusUpdateRequest(
            @NotNull(message = "Trạng thái dự án không được để trống")
            ProjectStatus status) {}

    public record ProjectMemberResponse(
            Long projectMemberId,
            Long projectId,
            Long employeeId,
            String employeeCode,
            String fullName,
            String departmentName,
            String positionName,
            ProjectMemberRole projectRole,
            BigDecimal monthlyAllowance,
            LocalDate joinedDate,
            LocalDate leftDate,
            String note) {}

    public record ProjectMemberRequest(
            @NotNull(message = "Vui lòng chọn nhân viên")
            Long employeeId,
            @NotNull(message = "Vai trò dự án không được để trống")
            ProjectMemberRole projectRole,
            @NotNull(message = "Phụ cấp dự án hàng tháng không được để trống")
            @DecimalMin(value = "0", message = "Phụ cấp dự án phải lớn hơn hoặc bằng 0")
            BigDecimal monthlyAllowance,
            @NotNull(message = "Ngày bắt đầu tham gia không được để trống")
            LocalDate joinedDate,
            @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
            String note) {}

    public record ProjectMemberUpdateRequest(
            ProjectMemberRole projectRole,
            @DecimalMin(value = "0", message = "Phụ cấp dự án phải lớn hơn hoặc bằng 0")
            BigDecimal monthlyAllowance,
            LocalDate joinedDate,
            @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
            String note) {}

    public record ProjectMemberEndRequest(
            @NotNull(message = "Ngày kết thúc tham gia không được để trống")
            LocalDate leftDate,
            @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
            String note) {}

    public record MyProjectTeammateResponse(
            Long projectMemberId,
            Long employeeId,
            String employeeCode,
            String fullName,
            String departmentName,
            String positionName,
            ProjectMemberRole projectRole,
            LocalDate joinedDate,
            LocalDate leftDate,
            boolean active) {}

    public record MyProjectResponse(
            Long projectMemberId,
            Long projectId,
            String projectCode,
            String projectName,
            String description,
            LocalDate startDate,
            LocalDate endDate,
            ProjectStatus status,
            int progressPercent,
            ProjectPriority priority,
            ProjectMemberRole projectRole,
            LocalDate joinedDate,
            LocalDate leftDate,
            boolean active,
            BigDecimal monthlyAllowance,
            String note,
            int activeTeammateCount,
            long myTaskCount,
            long myPendingTaskCount,
            List<MyProjectTeammateResponse> teammates) {}

    // ===== TASKS =====

    public record ProjectTaskResponse(
            Long taskId,
            Long projectId,
            Long assigneeId,
            String assigneeCode,
            String assigneeName,
            String title,
            String description,
            ProjectPriority priority,
            ProjectTaskStatus status,
            LocalDate dueDate,
            LocalDateTime completedAt,
            String deliverableUrl,
            Long createdBy,
            LocalDateTime createdAt,
            int projectProgressPercent) {}

    public record ProjectTaskRequest(
            Long assigneeId,
            @NotBlank(message = "Tiêu đề đầu việc không được để trống")
            @Size(max = 250, message = "Tiêu đề đầu việc tối đa 250 ký tự")
            String title,
            @Size(max = 2000, message = "Mô tả đầu việc tối đa 2000 ký tự")
            String description,
            ProjectPriority priority,
            ProjectTaskStatus status,
            LocalDate dueDate,
            @Size(max = 500, message = "Đường dẫn kết quả bàn giao tối đa 500 ký tự")
            String deliverableUrl) {}

    public record ProjectTaskStatusUpdateRequest(
            @NotNull(message = "Trạng thái đầu việc không được để trống")
            ProjectTaskStatus status,
            @Size(max = 500, message = "Đường dẫn kết quả bàn giao tối đa 500 ký tự")
            String deliverableUrl) {}

    // ===== PROGRESS REPORTS =====

    public record ProjectProgressReportResponse(
            Long reportId,
            Long projectId,
            Long reporterId,
            String reporterCode,
            String reporterName,
            LocalDate reportDate,
            int progressPercent,
            String workDone,
            String nextPlan,
            String blockers,
            LocalDateTime createdAt) {}

    public record ProjectProgressReportRequest(
            Long reporterId,
            LocalDate reportDate,
            @NotNull(message = "Phần trăm tiến độ báo cáo không được để trống")
            @Min(value = 0, message = "Tiến độ phải từ 0 đến 100%")
            @Max(value = 100, message = "Tiến độ phải từ 0 đến 100%")
            Integer progressPercent,
            @NotBlank(message = "Nội dung công việc đã thực hiện không được để trống")
            @Size(max = 2000, message = "Nội dung công việc đã thực hiện tối đa 2000 ký tự")
            String workDone,
            @Size(max = 2000, message = "Kế hoạch tiếp theo tối đa 2000 ký tự")
            String nextPlan,
            @Size(max = 1000, message = "Khó khăn/vướng mắc tối đa 1000 ký tự")
            String blockers) {}

    // ===== ISSUES (RỦI RO / PHÁT SINH) =====

    public record ProjectIssueResponse(
            Long issueId,
            Long projectId,
            Long reportedById,
            String reportedByCode,
            String reportedByName,
            Long assigneeId,
            String assigneeCode,
            String assigneeName,
            String title,
            String description,
            ProjectIssueType issueType,
            ProjectIssueSeverity severity,
            ProjectIssueStatus status,
            String resolutionNote,
            LocalDateTime createdAt,
            LocalDateTime resolvedAt) {}

    public record ProjectIssueRequest(
            Long reportedById,
            Long assigneeId,
            @NotBlank(message = "Tiêu đề rủi ro/vấn đề không được để trống")
            @Size(max = 250, message = "Tiêu đề tối đa 250 ký tự")
            String title,
            @Size(max = 2000, message = "Mô tả tối đa 2000 ký tự")
            String description,
            ProjectIssueType issueType,
            ProjectIssueSeverity severity,
            ProjectIssueStatus status,
            @Size(max = 1500, message = "Ghi chú hướng xử lý tối đa 1500 ký tự")
            String resolutionNote) {}

    public record ProjectIssueResolveRequest(
            @NotNull(message = "Trạng thái xử lý không được để trống")
            ProjectIssueStatus status,
            Long assigneeId,
            @Size(max = 1500, message = "Ghi chú hướng xử lý tối đa 1500 ký tự")
            String resolutionNote) {}

    // ===== EXPENSES & BUDGET SUMMARY =====

    public record ProjectExpenseResponse(
            Long expenseId,
            Long projectId,
            String title,
            String category,
            BigDecimal amount,
            LocalDate expenseDate,
            ProjectExpenseStatus status,
            String note,
            Long createdBy,
            Long approvedBy,
            LocalDateTime createdAt) {}

    public record ProjectExpenseRequest(
            @NotBlank(message = "Tên khoản chi không được để trống")
            @Size(max = 250, message = "Tên khoản chi tối đa 250 ký tự")
            String title,
            @Size(max = 100, message = "Danh mục chi phí tối đa 100 ký tự")
            String category,
            @NotNull(message = "Số tiền chi phí không được để trống")
            @DecimalMin(value = "0.01", message = "Số tiền chi phí phải lớn hơn 0")
            BigDecimal amount,
            @NotNull(message = "Ngày phát sinh chi phí không được để trống")
            LocalDate expenseDate,
            @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
            String note) {}

    public record ProjectExpenseDecisionRequest(
            @Size(max = 1000, message = "Ghi chú duyệt/từ chối tối đa 1000 ký tự")
            String note) {}

    public record ProjectExpenseSummaryResponse(
            Long projectId,
            BigDecimal budgetAmount,
            BigDecimal totalMonthlyAllowance,
            BigDecimal approvedExpenseTotal,
            BigDecimal pendingExpenseTotal,
            BigDecimal totalCommittedCost,
            BigDecimal remainingBudget,
            boolean overBudget,
            List<ProjectExpenseResponse> expenses) {}
}
