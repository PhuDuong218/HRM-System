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

/**
 * Lớp tổng hợp các DTO (Data Transfer Object) phục vụ nghiệp vụ Quản lý Dự án.
 * Chứa các record Request/Response cho Dự án, Thành viên, Công việc, Báo cáo tiến độ, Rủi ro và Chi phí.
 */
public final class ProjectDTOs {

    /**
     * Constructor private để ngăn việc khởi tạo đối tượng từ lớp tiện ích chứa DTO.
     */
    private ProjectDTOs() {}

    /**
     * DTO trả về thông tin tổng quan của một dự án kèm các chỉ số thống kê (nhân sự, công việc, rủi ro, chi phí).
     */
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

    /**
     * DTO nhận dữ liệu tạo mới hoặc cập nhật thông tin dự án.
     * Chứa các ràng buộc kiểm tra hợp lệ (@NotBlank, @NotNull, @Size, @DecimalMin, @Min/@Max).
     */
    public record ProjectRequest(
            // Mã định danh duy nhất của dự án, bắt buộc nhập và tối đa 50 ký tự
            @NotBlank(message = "Mã dự án không được để trống")
            @Size(max = 50, message = "Mã dự án tối đa 50 ký tự")
            String projectCode,
            // Tên dự án, bắt buộc nhập và tối đa 200 ký tự
            @NotBlank(message = "Tên dự án không được để trống")
            @Size(max = 200, message = "Tên dự án tối đa 200 ký tự")
            String projectName,
            @Size(max = 1000, message = "Mô tả tối đa 1000 ký tự")
            String description,
            // Ngày bắt đầu dự án, bắt buộc phải có
            @NotNull(message = "Ngày bắt đầu dự án không được để trống")
            LocalDate startDate,
            LocalDate endDate,
            // Trạng thái hiện tại của dự án (enum ProjectStatus), bắt buộc
            @NotNull(message = "Trạng thái dự án không được để trống")
            ProjectStatus status,
            // Ngân sách dự kiến của dự án, không được âm (>= 0)
            @DecimalMin(value = "0", message = "Ngân sách dự kiến phải lớn hơn hoặc bằng 0")
            BigDecimal budgetAmount,
            // Phần trăm tiến độ hoàn thành dự án, giới hạn từ 0 đến 100
            @Min(value = 0, message = "Tiến độ phải từ 0 đến 100%")
            @Max(value = 100, message = "Tiến độ phải từ 0 đến 100%")
            Integer progressPercent,
            ProjectPriority priority) {}

    /**
     * DTO cập nhật nhanh trạng thái của dự án.
     */
    public record ProjectStatusUpdateRequest(
            // Trạng thái mới của dự án, bắt buộc không null
            @NotNull(message = "Trạng thái dự án không được để trống")
            ProjectStatus status) {}

    /**
     * DTO trả về thông tin chi tiết một thành viên tham gia dự án (gồm thông tin nhân sự, vai trò và phụ cấp).
     */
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

    /**
     * DTO nhận dữ liệu thêm nhân viên vào dự án kèm vai trò, mức phụ cấp hàng tháng và ngày tham gia.
     */
    public record ProjectMemberRequest(
            // ID nhân viên được phân công vào dự án, bắt buộc
            @NotNull(message = "Vui lòng chọn nhân viên")
            Long employeeId,
            // Vai trò của nhân viên trong dự án (enum ProjectMemberRole), bắt buộc
            @NotNull(message = "Vai trò dự án không được để trống")
            ProjectMemberRole projectRole,
            // Mức phụ cấp dự án hàng tháng để phục vụ tính lương, tối thiểu 0
            @NotNull(message = "Phụ cấp dự án hàng tháng không được để trống")
            @DecimalMin(value = "0", message = "Phụ cấp dự án phải lớn hơn hoặc bằng 0")
            BigDecimal monthlyAllowance,
            // Ngày bắt đầu tham gia dự án, bắt buộc
            @NotNull(message = "Ngày bắt đầu tham gia không được để trống")
            LocalDate joinedDate,
            @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
            String note) {}

    /**
     * DTO cập nhật thông tin phân công thành viên (vai trò, phụ cấp hàng tháng, ngày tham gia, ghi chú).
     */
    public record ProjectMemberUpdateRequest(
            ProjectMemberRole projectRole,
            // Phụ cấp hàng tháng mới (nếu cập nhật), phải >= 0
            @DecimalMin(value = "0", message = "Phụ cấp dự án phải lớn hơn hoặc bằng 0")
            BigDecimal monthlyAllowance,
            LocalDate joinedDate,
            @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
            String note) {}

    /**
     * DTO ghi nhận ngày nhân viên kết thúc/rời khỏi dự án.
     */
    public record ProjectMemberEndRequest(
            // Ngày rời dự án, bắt buộc nhập để tính chính xác thời gian hưởng phụ cấp
            @NotNull(message = "Ngày kết thúc tham gia không được để trống")
            LocalDate leftDate,
            @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
            String note) {}

    /**
     * DTO trả về thông tin đồng nghiệp cùng tham gia dự án trên màn hình "Dự án của tôi".
     */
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

    /**
     * DTO trả về thông tin dự án từ góc nhìn của nhân viên đang đăng nhập (vai trò, phụ cấp, công việc cá nhân và danh sách đồng đội).
     */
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

    /**
     * DTO trả về thông tin một đầu việc (task) thuộc dự án, bao gồm người được giao, hạn hoàn thành và tiến độ dự án hiện tại.
     */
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

    /**
     * DTO nhận dữ liệu tạo mới hoặc chỉnh sửa đầu việc trong dự án.
     */
    public record ProjectTaskRequest(
            Long assigneeId,
            // Tiêu đề công việc, bắt buộc và tối đa 250 ký tự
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

    /**
     * DTO cập nhật trạng thái thực hiện đầu việc và đường dẫn sản phẩm bàn giao (nếu có).
     */
    public record ProjectTaskStatusUpdateRequest(
            // Trạng thái mới của công việc, bắt buộc
            @NotNull(message = "Trạng thái đầu việc không được để trống")
            ProjectTaskStatus status,
            @Size(max = 500, message = "Đường dẫn kết quả bàn giao tối đa 500 ký tự")
            String deliverableUrl) {}

    // ===== PROGRESS REPORTS =====

    /**
     * DTO trả về thông tin một báo cáo tiến độ định kỳ của dự án.
     */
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

    /**
     * DTO nhận dữ liệu gửi báo cáo tiến độ dự án (tiến độ %, việc đã làm, kế hoạch tiếp theo và vướng mắc).
     */
    public record ProjectProgressReportRequest(
            Long reporterId,
            LocalDate reportDate,
            // Phần trăm tiến độ báo cáo (0 - 100%), bắt buộc
            @NotNull(message = "Phần trăm tiến độ báo cáo không được để trống")
            @Min(value = 0, message = "Tiến độ phải từ 0 đến 100%")
            @Max(value = 100, message = "Tiến độ phải từ 0 đến 100%")
            Integer progressPercent,
            // Nội dung công việc đã hoàn thành, bắt buộc
            @NotBlank(message = "Nội dung công việc đã thực hiện không được để trống")
            @Size(max = 2000, message = "Nội dung công việc đã thực hiện tối đa 2000 ký tự")
            String workDone,
            @Size(max = 2000, message = "Kế hoạch tiếp theo tối đa 2000 ký tự")
            String nextPlan,
            @Size(max = 1000, message = "Khó khăn/vướng mắc tối đa 1000 ký tự")
            String blockers) {}

    // ===== ISSUES (RỦI RO / PHÁT SINH) =====

    /**
     * DTO trả về thông tin chi tiết rủi ro hoặc vấn đề phát sinh trong dự án.
     */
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

    /**
     * DTO nhận dữ liệu khai báo mới hoặc chỉnh sửa rủi ro/vấn đề phát sinh trong dự án.
     */
    public record ProjectIssueRequest(
            Long reportedById,
            Long assigneeId,
            // Tiêu đề rủi ro/vấn đề, bắt buộc nhập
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

    /**
     * DTO cập nhật trạng thái xử lý và phân công người giải quyết rủi ro/vấn đề.
     */
    public record ProjectIssueResolveRequest(
            // Trạng thái xử lý mới của vấn đề, bắt buộc
            @NotNull(message = "Trạng thái xử lý không được để trống")
            ProjectIssueStatus status,
            Long assigneeId,
            @Size(max = 1500, message = "Ghi chú hướng xử lý tối đa 1500 ký tự")
            String resolutionNote) {}

    // ===== EXPENSES & BUDGET SUMMARY =====

    /**
     * DTO trả về thông tin một khoản chi phí phát sinh thuộc dự án và trạng thái phê duyệt.
     */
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

    /**
     * DTO nhận dữ liệu đề xuất khoản chi phí mới cho dự án.
     */
    public record ProjectExpenseRequest(
            // Tên khoản chi, bắt buộc nhập
            @NotBlank(message = "Tên khoản chi không được để trống")
            @Size(max = 250, message = "Tên khoản chi tối đa 250 ký tự")
            String title,
            @Size(max = 100, message = "Danh mục chi phí tối đa 100 ký tự")
            String category,
            // Số tiền chi phí, bắt buộc và phải lớn hơn 0 (> 0)
            @NotNull(message = "Số tiền chi phí không được để trống")
            @DecimalMin(value = "0.01", message = "Số tiền chi phí phải lớn hơn 0")
            BigDecimal amount,
            // Ngày phát sinh chi phí, bắt buộc
            @NotNull(message = "Ngày phát sinh chi phí không được để trống")
            LocalDate expenseDate,
            @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
            String note) {}

    /**
     * DTO chứa ghi chú khi quản lý phê duyệt hoặc từ chối khoản chi phí dự án.
     */
    public record ProjectExpenseDecisionRequest(
            @Size(max = 1000, message = "Ghi chú duyệt/từ chối tối đa 1000 ký tự")
            String note) {}

    /**
     * DTO tổng hợp tình hình ngân sách dự án: ngân sách gốc, tổng phụ cấp tháng, chi phí đã duyệt/chờ duyệt và cảnh báo vượt ngân sách.
     */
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
