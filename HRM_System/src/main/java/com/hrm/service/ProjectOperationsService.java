package com.hrm.service;

import com.hrm.dto.ProjectDTOs.ProjectExpenseDecisionRequest;
import com.hrm.dto.ProjectDTOs.ProjectExpenseRequest;
import com.hrm.dto.ProjectDTOs.ProjectExpenseResponse;
import com.hrm.dto.ProjectDTOs.ProjectExpenseSummaryResponse;
import com.hrm.dto.ProjectDTOs.ProjectIssueRequest;
import com.hrm.dto.ProjectDTOs.ProjectIssueResolveRequest;
import com.hrm.dto.ProjectDTOs.ProjectIssueResponse;
import com.hrm.dto.ProjectDTOs.ProjectProgressReportRequest;
import com.hrm.dto.ProjectDTOs.ProjectProgressReportResponse;
import com.hrm.dto.ProjectDTOs.ProjectTaskRequest;
import com.hrm.dto.ProjectDTOs.ProjectTaskResponse;
import com.hrm.dto.ProjectDTOs.ProjectTaskStatusUpdateRequest;
import com.hrm.enums.ProjectExpenseStatus;
import com.hrm.enums.ProjectIssueSeverity;
import com.hrm.enums.ProjectIssueStatus;
import com.hrm.enums.ProjectIssueType;
import com.hrm.enums.ProjectPriority;
import com.hrm.enums.ProjectTaskStatus;
import com.hrm.exception.BusinessException;
import com.hrm.model.Employee;
import com.hrm.model.Project;
import com.hrm.model.ProjectExpense;
import com.hrm.model.ProjectIssue;
import com.hrm.model.ProjectMember;
import com.hrm.model.ProjectProgressReport;
import com.hrm.model.ProjectTask;
import com.hrm.repository.EmployeeRepository;
import com.hrm.repository.ProjectExpenseRepository;
import com.hrm.repository.ProjectIssueRepository;
import com.hrm.repository.ProjectMemberRepository;
import com.hrm.repository.ProjectProgressReportRepository;
import com.hrm.repository.ProjectRepository;
import com.hrm.repository.ProjectTaskRepository;
import com.hrm.security.AuthenticatedAccount;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service nghiệp vụ điều phối vận hành chi tiết bên trong dự án HRM: đầu việc (Task),
 * báo cáo tiến độ, rủi ro/vấn đề phát sinh, chi phí dự án và luồng tự phục vụ cho nhân viên.
 * {@code @Service}: đánh dấu bean tầng nghiệp vụ được Spring quản lý.
 */
@Service
public class ProjectOperationsService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;
    private final EmployeeRepository employeeRepository;
    private final ProjectTaskRepository taskRepository;
    private final ProjectProgressReportRepository reportRepository;
    private final ProjectIssueRepository issueRepository;
    private final ProjectExpenseRepository expenseRepository;

    /**
     * Chức năng: Khởi tạo service với các repository phục vụ quản lý dự án, thành viên, nhân sự và vận hành dự án.
     * Đầu vào: Các repository được Spring tiêm qua constructor.
     * Xử lý & Kết quả: Gán tham chiếu repository vào các trường final của service.
     */
    public ProjectOperationsService(
            ProjectRepository projectRepository,
            ProjectMemberRepository memberRepository,
            EmployeeRepository employeeRepository,
            ProjectTaskRepository taskRepository,
            ProjectProgressReportRepository reportRepository,
            ProjectIssueRepository issueRepository,
            ProjectExpenseRepository expenseRepository) {
        this.projectRepository = projectRepository;
        this.memberRepository = memberRepository;
        this.employeeRepository = employeeRepository;
        this.taskRepository = taskRepository;
        this.reportRepository = reportRepository;
        this.issueRepository = issueRepository;
        this.expenseRepository = expenseRepository;
    }

    // =========================================================================
    // 1. TASKS (ĐẦU VIỆC DỰ ÁN) — ADMIN / HR
    // =========================================================================

    /**
     * Chức năng: Lấy danh sách đầu việc của một dự án theo bộ lọc tùy chọn (dành cho Admin/HR).
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} tối ưu truy vấn chỉ đọc; nhận mã dự án và tiêu chí lọc trạng thái, mức ưu tiên, người thực hiện.
     * Xử lý & Kết quả: Kiểm tra dự án tồn tại qua {@code projectRepository}, truy vấn {@code taskRepository.findByProjectFiltered} và trả về danh sách {@code ProjectTaskResponse}.
     */
    @Transactional(readOnly = true)
    public List<ProjectTaskResponse> listTasks(
            Long projectId,
            ProjectTaskStatus status,
            ProjectPriority priority,
            Long assigneeId) {
        Project project = requireProject(projectId);
        int progress = safeProgress(project);
        return taskRepository.findByProjectFiltered(projectId, status, priority, assigneeId).stream()
                .map(t -> toTaskResponse(t, progress))
                .toList();
    }

    /**
     * Chức năng: Tạo mới đầu việc trong dự án và tự động tính lại tiến độ tổng của dự án.
     * Đầu vào / Annotation: {@code @Transactional} đảm bảo lưu đầu việc và cập nhật tiến độ dự án cùng một giao dịch; nhận {@code projectId}, {@code req} và tài khoản thao tác {@code actor}.
     * Xử lý & Kết quả: Kiểm tra dự án và người được giao (nếu có), lưu qua {@code taskRepository.saveAndFlush}, gọi {@code recalculateProjectProgress} và trả về {@code ProjectTaskResponse}.
     */
    @Transactional
    public ProjectTaskResponse createTask(Long projectId, ProjectTaskRequest req, AuthenticatedAccount actor) {
        Project project = requireProject(projectId);
        Employee assignee = resolveOptionalAssignee(req.assigneeId());

        ProjectTask task = new ProjectTask();
        task.setProject(project);
        task.setAssignee(assignee);
        task.setTitle(requireText(req.title(), "Tiêu đề đầu việc không được để trống."));
        task.setDescription(trimOrNull(req.description()));
        task.setPriority(req.priority() != null ? req.priority() : ProjectPriority.TRUNG_BINH);
        ProjectTaskStatus status = req.status() != null ? req.status() : ProjectTaskStatus.CAN_LAM;
        task.setStatus(status);
        task.setDueDate(req.dueDate());
        task.setDeliverableUrl(trimOrNull(req.deliverableUrl()));
        task.setCompletedAt(status == ProjectTaskStatus.HOAN_THANH ? LocalDateTime.now() : null);
        task.setCreatedBy(actor != null ? actor.accountId() : null);
        task.setCreatedAt(LocalDateTime.now());

        ProjectTask saved = taskRepository.saveAndFlush(task);
        int progress = recalculateProjectProgress(project);
        return toTaskResponse(saved, progress);
    }

    /**
     * Chức năng: Cập nhật thông tin chi tiết của một đầu việc và tính lại tiến độ dự án.
     * Đầu vào / Annotation: {@code @Transactional} đảm bảo đồng bộ dữ liệu đầu việc và phần trăm tiến độ dự án; nhận {@code projectId}, {@code taskId} và {@code req}.
     * Xử lý & Kết quả: Xác thực dự án và đầu việc thuộc dự án, cập nhật thông tin qua {@code taskRepository.saveAndFlush}, tính lại tiến độ và trả về {@code ProjectTaskResponse}.
     */
    @Transactional
    public ProjectTaskResponse updateTask(Long projectId, Long taskId, ProjectTaskRequest req) {
        Project project = requireProject(projectId);
        ProjectTask task = requireTask(projectId, taskId);

        task.setAssignee(resolveOptionalAssignee(req.assigneeId()));
        task.setTitle(requireText(req.title(), "Tiêu đề đầu việc không được để trống."));
        task.setDescription(trimOrNull(req.description()));
        if (req.priority() != null) {
            task.setPriority(req.priority());
        }
        if (req.status() != null) {
            applyTaskStatus(task, req.status());
        }
        task.setDueDate(req.dueDate());
        task.setDeliverableUrl(trimOrNull(req.deliverableUrl()));

        ProjectTask saved = taskRepository.saveAndFlush(task);
        int progress = recalculateProjectProgress(project);
        return toTaskResponse(saved, progress);
    }

    /**
     * Chức năng: Cập nhật nhanh trạng thái và link kết quả bàn giao của đầu việc (Admin/HR).
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, {@code taskId} và {@code ProjectTaskStatusUpdateRequest}.
     * Xử lý & Kết quả: Kiểm tra trạng thái hợp lệ, cập nhật thời điểm hoàn thành, lưu qua {@code taskRepository.saveAndFlush}, tính lại tiến độ và trả về {@code ProjectTaskResponse}.
     */
    @Transactional
    public ProjectTaskResponse updateTaskStatus(Long projectId, Long taskId, ProjectTaskStatusUpdateRequest req) {
        Project project = requireProject(projectId);
        ProjectTask task = requireTask(projectId, taskId);
        // Bắt buộc phải truyền trạng thái mới khi cập nhật trạng thái đầu việc
        if (req.status() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Trạng thái đầu việc không được để trống.");
        }

        applyTaskStatus(task, req.status());
        if (req.deliverableUrl() != null) {
            task.setDeliverableUrl(trimOrNull(req.deliverableUrl()));
        }

        ProjectTask saved = taskRepository.saveAndFlush(task);
        int progress = recalculateProjectProgress(project);
        return toTaskResponse(saved, progress);
    }

    /**
     * Chức năng: Xóa một đầu việc khỏi dự án và tính lại phần trăm tiến độ dự án.
     * Đầu vào / Annotation: {@code @Transactional} đảm bảo xóa và cập nhật tiến độ đồng bộ; nhận {@code projectId} và {@code taskId}.
     * Xử lý & Kết quả: Xóa qua {@code taskRepository.delete} và {@code flush}, sau đó gọi {@code recalculateProjectProgress} (không trả về dữ liệu).
     */
    @Transactional
    public void deleteTask(Long projectId, Long taskId) {
        Project project = requireProject(projectId);
        ProjectTask task = requireTask(projectId, taskId);
        taskRepository.delete(task);
        taskRepository.flush();
        recalculateProjectProgress(project);
    }

    // =========================================================================
    // 2. PROGRESS REPORTS (BÁO CÁO TIẾN ĐỘ) — ADMIN / HR
    // =========================================================================

    /**
     * Chức năng: Lấy danh sách báo cáo tiến độ của dự án kèm thông tin người báo cáo.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} cho phép đọc dữ liệu tối ưu; nhận {@code projectId}.
     * Xử lý & Kết quả: Kiểm tra dự án tồn tại, gọi {@code reportRepository.findByProjectIdWithReporter} và trả về danh sách {@code ProjectProgressReportResponse}.
     */
    @Transactional(readOnly = true)
    public List<ProjectProgressReportResponse> listReports(Long projectId) {
        requireProject(projectId);
        return reportRepository.findByProjectIdWithReporter(projectId).stream()
                .map(this::toReportResponse)
                .toList();
    }

    /**
     * Chức năng: Tạo mới báo cáo tiến độ dự án dưới quyền Admin/HR.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, dữ liệu báo cáo {@code req} và tài khoản thực hiện {@code actor}.
     * Xử lý & Kết quả: Xác định nhân viên báo cáo từ request hoặc tài khoản đăng nhập, gọi {@code saveReport} và trả về {@code ProjectProgressReportResponse}.
     */
    @Transactional
    public ProjectProgressReportResponse createReport(
            Long projectId,
            ProjectProgressReportRequest req,
            AuthenticatedAccount actor) {
        Project project = requireProject(projectId);
        Long reporterId = req.reporterId() != null ? req.reporterId() : (actor != null ? actor.employeeId() : null);
        // Nếu không chỉ định người báo cáo và tài khoản chưa gắn hồ sơ nhân viên thì từ chối
        if (reporterId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Không xác định được nhân viên báo cáo tiến độ.");
        }
        return saveReport(project, reporterId, req);
    }

    // =========================================================================
    // 3. ISSUES (RỦI RO / VẤN ĐỀ PHÁT SINH) — ADMIN / HR
    // =========================================================================

    /**
     * Chức năng: Lấy danh sách rủi ro / vấn đề phát sinh của dự án theo bộ lọc.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} cho truy vấn chỉ đọc; nhận {@code projectId}, trạng thái, mức độ nghiêm trọng và loại vấn đề.
     * Xử lý & Kết quả: Kiểm tra dự án tồn tại, gọi {@code issueRepository.findByProjectFiltered} và trả về danh sách {@code ProjectIssueResponse}.
     */
    @Transactional(readOnly = true)
    public List<ProjectIssueResponse> listIssues(
            Long projectId,
            ProjectIssueStatus status,
            ProjectIssueSeverity severity,
            ProjectIssueType issueType) {
        requireProject(projectId);
        return issueRepository.findByProjectFiltered(projectId, status, severity, issueType).stream()
                .map(this::toIssueResponse)
                .toList();
    }

    /**
     * Chức năng: Ghi nhận mới một rủi ro / vấn đề phát sinh trong dự án (Admin/HR).
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, {@code req} và {@code actor}.
     * Xử lý & Kết quả: Xác định người báo cáo từ request hoặc tài khoản đăng nhập, gọi {@code saveIssue} và trả về {@code ProjectIssueResponse}.
     */
    @Transactional
    public ProjectIssueResponse createIssue(Long projectId, ProjectIssueRequest req, AuthenticatedAccount actor) {
        Project project = requireProject(projectId);
        Long reporterId = req.reportedById() != null ? req.reportedById() : (actor != null ? actor.employeeId() : null);
        // Phải xác định được nhân viên tạo báo cáo vấn đề/rủi ro
        if (reporterId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Không xác định được người báo cáo vấn đề/rủi ro.");
        }
        return saveIssue(project, reporterId, req);
    }

    /**
     * Chức năng: Chỉnh sửa thông tin rủi ro / vấn đề phát sinh của dự án.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, {@code issueId} và {@code ProjectIssueRequest}.
     * Xử lý & Kết quả: Cập nhật người xử lý, nội dung, mức độ, trạng thái qua {@code issueRepository.saveAndFlush} và trả về {@code ProjectIssueResponse}.
     */
    @Transactional
    public ProjectIssueResponse updateIssue(Long projectId, Long issueId, ProjectIssueRequest req) {
        requireProject(projectId);
        ProjectIssue issue = requireIssue(projectId, issueId);

        issue.setAssignee(resolveOptionalAssignee(req.assigneeId()));
        issue.setTitle(requireText(req.title(), "Tiêu đề rủi ro/vấn đề không được để trống."));
        issue.setDescription(trimOrNull(req.description()));
        if (req.issueType() != null) {
            issue.setIssueType(req.issueType());
        }
        if (req.severity() != null) {
            issue.setSeverity(req.severity());
        }
        if (req.resolutionNote() != null) {
            issue.setResolutionNote(trimOrNull(req.resolutionNote()));
        }
        if (req.status() != null) {
            applyIssueStatus(issue, req.status(), issue.getResolutionNote());
        }

        ProjectIssue saved = issueRepository.saveAndFlush(issue);
        return toIssueResponse(saved);
    }

    /**
     * Chức năng: Cập nhật tiến trình xử lý hoặc đóng một rủi ro / vấn đề phát sinh.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, {@code issueId} và {@code ProjectIssueResolveRequest}.
     * Xử lý & Kết quả: Kiểm tra hướng xử lý khi chuyển sang Đã giải quyết, lưu qua {@code issueRepository.saveAndFlush} và trả về {@code ProjectIssueResponse}.
     */
    @Transactional
    public ProjectIssueResponse resolveIssue(Long projectId, Long issueId, ProjectIssueResolveRequest req) {
        requireProject(projectId);
        ProjectIssue issue = requireIssue(projectId, issueId);
        // Trạng thái xử lý là bắt buộc khi giải quyết vấn đề
        if (req.status() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Trạng thái xử lý không được để trống.");
        }
        if (req.assigneeId() != null) {
            issue.setAssignee(resolveOptionalAssignee(req.assigneeId()));
        }
        String note = trimOrNull(req.resolutionNote());
        // Khi đóng vấn đề ở trạng thái Đã giải quyết, bắt buộc phải có ghi chú hướng khắc phục
        if (req.status() == ProjectIssueStatus.DA_GIAI_QUYET && note == null && trimOrNull(issue.getResolutionNote()) == null) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "Vui lòng nhập hướng xử lý / kết quả khắc phục trước khi đóng vấn đề (Đã giải quyết).");
        }
        if (note != null) {
            issue.setResolutionNote(note);
        }
        applyIssueStatus(issue, req.status(), issue.getResolutionNote());
        ProjectIssue saved = issueRepository.saveAndFlush(issue);
        return toIssueResponse(saved);
    }

    /**
     * Chức năng: Xóa một bản ghi rủi ro / vấn đề phát sinh khỏi dự án.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId} và {@code issueId}.
     * Xử lý & Kết quả: Kiểm tra tồn tại dự án và vấn đề, sau đó gọi {@code issueRepository.delete}.
     */
    @Transactional
    public void deleteIssue(Long projectId, Long issueId) {
        requireProject(projectId);
        ProjectIssue issue = requireIssue(projectId, issueId);
        issueRepository.delete(issue);
    }

    // =========================================================================
    // 4. EXPENSES & BUDGET SUMMARY (CHI PHÍ PHÁT SINH & NGÂN SÁCH) — ADMIN / HR
    // =========================================================================

    /**
     * Chức năng: Tổng hợp bức tranh tài chính dự án (ngân sách, phụ cấp thành viên, chi phí đã duyệt/chờ duyệt, ngân sách còn lại) cùng danh sách khoản chi.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} cho truy vấn chỉ đọc; nhận {@code projectId} và bộ lọc trạng thái khoản chi {@code statusFilter}.
     * Xử lý & Kết quả: Truy vấn {@code expenseRepository} và {@code memberRepository}, tính toán các chỉ số ngân sách và trả về {@code ProjectExpenseSummaryResponse}.
     */
    @Transactional(readOnly = true)
    public ProjectExpenseSummaryResponse getExpenseSummary(Long projectId, ProjectExpenseStatus statusFilter) {
        Project project = requireProject(projectId);
        List<ProjectExpenseResponse> items = expenseRepository.findByProjectFiltered(projectId, statusFilter).stream()
                .map(this::toExpenseResponse)
                .toList();

        BigDecimal budget = project.getBudgetAmount() != null ? project.getBudgetAmount() : BigDecimal.ZERO;
        // Cộng dồn phụ cấp dự án hàng tháng của các thành viên đang hoạt động trong dự án
        BigDecimal totalMonthlyAllowance = memberRepository.findActiveByProjectIds(List.of(projectId)).stream()
                .map(pm -> pm.getProjectAllowance() != null ? pm.getProjectAllowance() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal approvedTotal = expenseRepository.sumAmountByProjectIdAndStatus(projectId, ProjectExpenseStatus.DA_DUYET);
        if (approvedTotal == null) {
            approvedTotal = BigDecimal.ZERO;
        }
        BigDecimal pendingTotal = expenseRepository.sumAmountByProjectIdAndStatus(projectId, ProjectExpenseStatus.CHO_DUYET);
        if (pendingTotal == null) {
            pendingTotal = BigDecimal.ZERO;
        }

        // Tổng chi phí cam kết = phụ cấp nhân sự + chi phí phát sinh đã duyệt; nếu phần dư âm là vượt ngân sách
        BigDecimal committedCost = totalMonthlyAllowance.add(approvedTotal);
        BigDecimal remainingBudget = budget.subtract(committedCost);

        return new ProjectExpenseSummaryResponse(
                projectId,
                budget,
                totalMonthlyAllowance,
                approvedTotal,
                pendingTotal,
                committedCost,
                remainingBudget,
                remainingBudget.compareTo(BigDecimal.ZERO) < 0,
                items);
    }

    /**
     * Chức năng: Tạo đề xuất khoản chi phí phát sinh mới cho dự án ở trạng thái Chờ duyệt.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, {@code ProjectExpenseRequest} và tài khoản tạo {@code actor}.
     * Xử lý & Kết quả: Kiểm tra số tiền và ngày chi hợp lệ, lưu qua {@code expenseRepository.saveAndFlush} và trả về {@code ProjectExpenseResponse}.
     */
    @Transactional
    public ProjectExpenseResponse createExpense(Long projectId, ProjectExpenseRequest req, AuthenticatedAccount actor) {
        Project project = requireProject(projectId);
        validateExpenseAmount(req.amount());
        // Ngày phát sinh chi phí là thông tin bắt buộc để hạch toán
        if (req.expenseDate() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Ngày phát sinh chi phí không được để trống.");
        }

        ProjectExpense expense = new ProjectExpense();
        expense.setProject(project);
        expense.setTitle(requireText(req.title(), "Tên khoản chi không được để trống."));
        expense.setCategory(trimOrNull(req.category()));
        expense.setAmount(req.amount());
        expense.setExpenseDate(req.expenseDate());
        expense.setStatus(ProjectExpenseStatus.CHO_DUYET);
        expense.setNote(trimOrNull(req.note()));
        expense.setCreatedBy(actor != null ? actor.accountId() : null);
        expense.setCreatedAt(LocalDateTime.now());

        return toExpenseResponse(expenseRepository.saveAndFlush(expense));
    }

    /**
     * Chức năng: Chỉnh sửa thông tin khoản chi phí khi còn đang chờ duyệt.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, {@code expenseId} và {@code ProjectExpenseRequest}.
     * Xử lý & Kết quả: Kiểm tra trạng thái Chờ duyệt và dữ liệu hợp lệ, lưu qua {@code expenseRepository.saveAndFlush} và trả về {@code ProjectExpenseResponse}.
     */
    @Transactional
    public ProjectExpenseResponse updateExpense(Long projectId, Long expenseId, ProjectExpenseRequest req) {
        requireProject(projectId);
        ProjectExpense expense = requireExpense(projectId, expenseId);
        // Chỉ cho phép sửa khoản chi chưa qua phê duyệt/từ chối
        if (expense.getStatus() != ProjectExpenseStatus.CHO_DUYET) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Chỉ có thể chỉnh sửa khoản chi đang ở trạng thái 'Chờ duyệt'.");
        }
        validateExpenseAmount(req.amount());
        if (req.expenseDate() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Ngày phát sinh chi phí không được để trống.");
        }

        expense.setTitle(requireText(req.title(), "Tên khoản chi không được để trống."));
        expense.setCategory(trimOrNull(req.category()));
        expense.setAmount(req.amount());
        expense.setExpenseDate(req.expenseDate());
        expense.setNote(trimOrNull(req.note()));

        return toExpenseResponse(expenseRepository.saveAndFlush(expense));
    }

    /**
     * Chức năng: Phê duyệt khoản chi phí phát sinh của dự án.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, {@code expenseId}, ghi chú quyết định {@code req} và người duyệt {@code actor}.
     * Xử lý & Kết quả: Xác nhận khoản chi đang Chờ duyệt, chuyển sang Đã duyệt, lưu người duyệt qua {@code expenseRepository.saveAndFlush} và trả về {@code ProjectExpenseResponse}.
     */
    @Transactional
    public ProjectExpenseResponse approveExpense(
            Long projectId,
            Long expenseId,
            ProjectExpenseDecisionRequest req,
            AuthenticatedAccount actor) {
        requireProject(projectId);
        ProjectExpense expense = requireExpense(projectId, expenseId);
        // Ngăn duyệt lại khoản chi đã xử lý trước đó
        if (expense.getStatus() != ProjectExpenseStatus.CHO_DUYET) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Khoản chi này đã được xử lý trước đó (trạng thái hiện tại: " + expense.getStatus() + ").");
        }
        expense.setStatus(ProjectExpenseStatus.DA_DUYET);
        expense.setApprovedBy(actor != null ? actor.accountId() : null);
        if (req != null && trimOrNull(req.note()) != null) {
            expense.setNote(appendNote(expense.getNote(), "Duyệt: " + trimOrNull(req.note()), 1000));
        }
        return toExpenseResponse(expenseRepository.saveAndFlush(expense));
    }

    /**
     * Chức năng: Từ chối khoản chi phí phát sinh của dự án kèm lý do bắt buộc.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, {@code expenseId}, {@code req} và người từ chối {@code actor}.
     * Xử lý & Kết quả: Kiểm tra trạng thái Chờ duyệt và lý do từ chối, chuyển trạng thái Từ chối, lưu qua {@code expenseRepository.saveAndFlush} và trả về {@code ProjectExpenseResponse}.
     */
    @Transactional
    public ProjectExpenseResponse rejectExpense(
            Long projectId,
            Long expenseId,
            ProjectExpenseDecisionRequest req,
            AuthenticatedAccount actor) {
        requireProject(projectId);
        ProjectExpense expense = requireExpense(projectId, expenseId);
        // Chỉ xử lý từ chối đối với khoản chi đang Chờ duyệt
        if (expense.getStatus() != ProjectExpenseStatus.CHO_DUYET) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Khoản chi này đã được xử lý trước đó (trạng thái hiện tại: " + expense.getStatus() + ").");
        }
        String reason = req != null ? trimOrNull(req.note()) : null;
        // Bắt buộc có lý do cụ thể khi từ chối chi phí
        if (reason == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Vui lòng nhập lý do từ chối khoản chi.");
        }
        expense.setStatus(ProjectExpenseStatus.TU_CHOI);
        expense.setApprovedBy(actor != null ? actor.accountId() : null);
        expense.setNote(appendNote(expense.getNote(), "Từ chối: " + reason, 1000));
        return toExpenseResponse(expenseRepository.saveAndFlush(expense));
    }

    /**
     * Chức năng: Xóa khoản chi phí phát sinh chưa được duyệt khỏi dự án.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId} và {@code expenseId}.
     * Xử lý & Kết quả: Chặn xóa nếu khoản chi đã được duyệt để giữ minh bạch ngân sách, ngược lại xóa qua {@code expenseRepository.delete}.
     */
    @Transactional
    public void deleteExpense(Long projectId, Long expenseId) {
        requireProject(projectId);
        ProjectExpense expense = requireExpense(projectId, expenseId);
        // Khoản chi đã duyệt ảnh hưởng trực tiếp tới quyết toán ngân sách nên không được xóa
        if (expense.getStatus() == ProjectExpenseStatus.DA_DUYET) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Không thể xóa khoản chi đã được duyệt để đảm bảo minh bạch ngân sách dự án.");
        }
        expenseRepository.delete(expense);
    }

    // =========================================================================
    // 5. EMPLOYEE / MOBILE SELF-SERVICE (/api/me/projects/{projectId}/...)
    // =========================================================================

    /**
     * Chức năng: Lấy danh sách đầu việc được giao cho chính nhân viên đang đăng nhập trong dự án (Employee self-service).
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} cho truy vấn chỉ đọc; nhận {@code projectId} và tài khoản đăng nhập {@code actor}.
     * Xử lý & Kết quả: Xác thực tư cách thành viên dự án, truy vấn {@code taskRepository.findByProjectAndAssignee} và trả về danh sách {@code ProjectTaskResponse}.
     */
    @Transactional(readOnly = true)
    public List<ProjectTaskResponse> listMyProjectTasks(Long projectId, AuthenticatedAccount actor) {
        Long employeeId = requireMyMembership(projectId, actor);
        Project project = requireProject(projectId);
        int progress = safeProgress(project);
        return taskRepository.findByProjectAndAssignee(projectId, employeeId).stream()
                .map(t -> toTaskResponse(t, progress))
                .toList();
    }

    /**
     * Chức năng: Nhân viên tự cập nhật trạng thái và link bàn giao cho đầu việc được giao cho mình.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm cập nhật đầu việc và tiến độ dự án; nhận {@code projectId}, {@code taskId}, {@code req} và {@code actor}.
     * Xử lý & Kết quả: Xác thực thành viên và quyền sở hữu đầu việc, lưu qua {@code taskRepository.saveAndFlush}, tính lại tiến độ dự án và trả về {@code ProjectTaskResponse}.
     */
    @Transactional
    public ProjectTaskResponse updateMyTaskStatus(
            Long projectId,
            Long taskId,
            ProjectTaskStatusUpdateRequest req,
            AuthenticatedAccount actor) {
        Long employeeId = requireMyMembership(projectId, actor);
        Project project = requireProject(projectId);
        ProjectTask task = requireTask(projectId, taskId);

        // Kiểm tra phân quyền dữ liệu: nhân viên chỉ được thao tác trên đầu việc giao trực tiếp cho mình
        if (task.getAssignee() == null || !employeeId.equals(task.getAssignee().getEmployeeId())) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "Bạn chỉ được cập nhật trạng thái các đầu việc được giao trực tiếp cho mình.");
        }
        if (req.status() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Trạng thái đầu việc không được để trống.");
        }

        applyTaskStatus(task, req.status());
        if (req.deliverableUrl() != null) {
            task.setDeliverableUrl(trimOrNull(req.deliverableUrl()));
        }

        ProjectTask saved = taskRepository.saveAndFlush(task);
        int progress = recalculateProjectProgress(project);
        return toTaskResponse(saved, progress);
    }

    /**
     * Chức năng: Nhân viên xem danh sách báo cáo tiến độ trong dự án mình tham gia.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} cho truy vấn chỉ đọc; nhận {@code projectId} và {@code actor}.
     * Xử lý & Kết quả: Kiểm tra tư cách thành viên qua {@code requireMyMembership}, gọi {@code reportRepository.findByProjectIdWithReporter} và trả về danh sách {@code ProjectProgressReportResponse}.
     */
    @Transactional(readOnly = true)
    public List<ProjectProgressReportResponse> listMyProjectReports(Long projectId, AuthenticatedAccount actor) {
        requireMyMembership(projectId, actor);
        return reportRepository.findByProjectIdWithReporter(projectId).stream()
                .map(this::toReportResponse)
                .toList();
    }

    /**
     * Chức năng: Nhân viên gửi báo cáo tiến độ công việc cho dự án mình đang tham gia.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, {@code ProjectProgressReportRequest} và {@code actor}.
     * Xử lý & Kết quả: Kiểm tra tư cách thành viên dự án, gọi {@code saveReport} với mã nhân viên đăng nhập và trả về {@code ProjectProgressReportResponse}.
     */
    @Transactional
    public ProjectProgressReportResponse createMyProjectReport(
            Long projectId,
            ProjectProgressReportRequest req,
            AuthenticatedAccount actor) {
        Long employeeId = requireMyMembership(projectId, actor);
        Project project = requireProject(projectId);
        return saveReport(project, employeeId, req);
    }

    /**
     * Chức năng: Nhân viên xem danh sách rủi ro / vấn đề phát sinh của dự án mình tham gia.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} cho truy vấn chỉ đọc; nhận {@code projectId} và {@code actor}.
     * Xử lý & Kết quả: Kiểm tra tư cách thành viên dự án, gọi {@code issueRepository.findByProjectFiltered} và trả về danh sách {@code ProjectIssueResponse}.
     */
    @Transactional(readOnly = true)
    public List<ProjectIssueResponse> listMyProjectIssues(Long projectId, AuthenticatedAccount actor) {
        requireMyMembership(projectId, actor);
        return issueRepository.findByProjectFiltered(projectId, null, null, null).stream()
                .map(this::toIssueResponse)
                .toList();
    }

    /**
     * Chức năng: Nhân viên báo cáo rủi ro / vấn đề phát sinh mới trong dự án mình tham gia.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm giao dịch; nhận {@code projectId}, {@code ProjectIssueRequest} và {@code actor}.
     * Xử lý & Kết quả: Xác thực thành viên dự án, gọi {@code saveIssue} với mã nhân viên đăng nhập và trả về {@code ProjectIssueResponse}.
     */
    @Transactional
    public ProjectIssueResponse createMyProjectIssue(
            Long projectId,
            ProjectIssueRequest req,
            AuthenticatedAccount actor) {
        Long employeeId = requireMyMembership(projectId, actor);
        Project project = requireProject(projectId);
        return saveIssue(project, employeeId, req);
    }

    // =========================================================================
    // INTERNAL HELPERS
    // =========================================================================

    /**
     * Chức năng: Hàm nội bộ kiểm tra hợp lệ và lưu báo cáo tiến độ dự án vào cơ sở dữ liệu.
     * Đầu vào: Thực thể {@code project}, mã nhân viên báo cáo {@code reporterId} và {@code req}.
     * Xử lý & Kết quả: Lưu qua {@code reportRepository.saveAndFlush}, tự động cập nhật tiến độ dự án nếu chưa có đầu việc nào và trả về {@code ProjectProgressReportResponse}.
     */
    private ProjectProgressReportResponse saveReport(
            Project project,
            Long reporterId,
            ProjectProgressReportRequest req) {
        Employee reporter = employeeRepository.findById(reporterId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên báo cáo #" + reporterId));

        // Đảm bảo phần trăm tiến độ báo cáo nằm trong biên hợp lệ 0-100%
        if (req.progressPercent() == null || req.progressPercent() < 0 || req.progressPercent() > 100) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Tiến độ báo cáo phải nằm trong khoảng 0 đến 100%.");
        }

        ProjectProgressReport report = new ProjectProgressReport();
        report.setProject(project);
        report.setReporter(reporter);
        report.setReportDate(req.reportDate() != null ? req.reportDate() : LocalDate.now());
        report.setProgressPercent(req.progressPercent());
        report.setWorkDone(requireText(req.workDone(), "Nội dung công việc đã thực hiện không được để trống."));
        report.setNextPlan(trimOrNull(req.nextPlan()));
        report.setBlockers(trimOrNull(req.blockers()));
        report.setCreatedAt(LocalDateTime.now());

        ProjectProgressReport saved = reportRepository.saveAndFlush(report);

        // Nếu dự án chưa có task nào, cập nhật tiến độ tổng theo báo cáo tiến độ mới nhất
        if (taskRepository.countByProject_ProjectId(project.getProjectId()) == 0) {
            project.setProgressPercent(req.progressPercent());
            project.setUpdatedAt(LocalDateTime.now());
            projectRepository.save(project);
        }

        return toReportResponse(saved);
    }

    /**
     * Chức năng: Hàm nội bộ khởi tạo và lưu bản ghi rủi ro / vấn đề phát sinh cho dự án.
     * Đầu vào: Thực thể {@code project}, mã người báo cáo {@code reporterId} và {@code req}.
     * Xử lý & Kết quả: Tìm người báo cáo và người xử lý, áp dụng trạng thái mặc định, lưu qua {@code issueRepository.saveAndFlush} và trả về {@code ProjectIssueResponse}.
     */
    private ProjectIssueResponse saveIssue(Project project, Long reporterId, ProjectIssueRequest req) {
        Employee reporter = employeeRepository.findById(reporterId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên báo cáo #" + reporterId));
        Employee assignee = resolveOptionalAssignee(req.assigneeId());

        ProjectIssue issue = new ProjectIssue();
        issue.setProject(project);
        issue.setReporter(reporter);
        issue.setAssignee(assignee);
        issue.setTitle(requireText(req.title(), "Tiêu đề rủi ro/vấn đề không được để trống."));
        issue.setDescription(trimOrNull(req.description()));
        issue.setIssueType(req.issueType() != null ? req.issueType() : ProjectIssueType.PHAT_SINH);
        issue.setSeverity(req.severity() != null ? req.severity() : ProjectIssueSeverity.TRUNG_BINH);
        ProjectIssueStatus status = req.status() != null ? req.status() : ProjectIssueStatus.MO;
        issue.setResolutionNote(trimOrNull(req.resolutionNote()));
        applyIssueStatus(issue, status, issue.getResolutionNote());
        issue.setCreatedAt(LocalDateTime.now());

        return toIssueResponse(issueRepository.saveAndFlush(issue));
    }

    /**
     * Chức năng: Tính lại phần trăm tiến độ tổng của dự án dựa trên tỷ lệ đầu việc đã hoàn thành.
     * Đầu vào: Thực thể {@code Project}.
     * Xử lý & Kết quả: Đếm tổng task và task {@code HOAN_THANH} qua {@code taskRepository}, cập nhật {@code projectRepository.save} và trả về phần trăm tiến độ (0-100).
     */
    private int recalculateProjectProgress(Project project) {
        long total = taskRepository.countByProject_ProjectId(project.getProjectId());
        int progress;
        // Nếu dự án chưa có đầu việc thì tiến độ = 0; ngược lại tính tỷ lệ task hoàn thành làm tròn trong [0, 100]
        if (total == 0) {
            progress = 0;
        } else {
            long completed = taskRepository.countByProject_ProjectIdAndStatus(project.getProjectId(), ProjectTaskStatus.HOAN_THANH);
            progress = (int) Math.round((completed * 100.0) / total);
            progress = Math.max(0, Math.min(100, progress));
        }
        project.setProgressPercent(progress);
        project.setUpdatedAt(LocalDateTime.now());
        projectRepository.save(project);
        return progress;
    }

    /**
     * Chức năng: Áp dụng trạng thái mới cho đầu việc và tự động ghi nhận hoặc xóa mốc thời gian hoàn thành.
     * Đầu vào: Thực thể {@code task} và trạng thái mới {@code newStatus}.
     * Xử lý & Kết quả: Gán trạng thái; nếu chuyển sang {@code HOAN_THANH} thì gán {@code completedAt}, trạng thái khác sẽ đặt lại null.
     */
    private void applyTaskStatus(ProjectTask task, ProjectTaskStatus newStatus) {
        task.setStatus(newStatus);
        if (newStatus == ProjectTaskStatus.HOAN_THANH) {
            if (task.getCompletedAt() == null) {
                task.setCompletedAt(LocalDateTime.now());
            }
        } else {
            task.setCompletedAt(null);
        }
    }

    /**
     * Chức năng: Áp dụng trạng thái mới và ghi chú xử lý cho rủi ro / vấn đề phát sinh.
     * Đầu vào: Thực thể {@code issue}, trạng thái mới {@code newStatus} và ghi chú {@code resolutionNote}.
     * Xử lý & Kết quả: Ghi nhận thời điểm giải quyết khi chuyển sang {@code DA_GIAI_QUYET}, xóa mốc thời gian nếu mở lại và cập nhật ghi chú.
     */
    private void applyIssueStatus(ProjectIssue issue, ProjectIssueStatus newStatus, String resolutionNote) {
        issue.setStatus(newStatus);
        if (newStatus == ProjectIssueStatus.DA_GIAI_QUYET) {
            if (issue.getResolvedAt() == null) {
                issue.setResolvedAt(LocalDateTime.now());
            }
        } else {
            issue.setResolvedAt(null);
        }
        issue.setResolutionNote(resolutionNote);
    }

    /**
     * Chức năng: Xác thực tài khoản đang đăng nhập có hồ sơ nhân viên và là thành viên của dự án hay không.
     * Đầu vào: Mã dự án {@code projectId} và tài khoản {@code actor}.
     * Xử lý & Kết quả: Kiểm tra qua {@code memberRepository.existsByProject_ProjectIdAndEmployee_EmployeeId}; ném lỗi 403 nếu vi phạm, trả về {@code employeeId} nếu hợp lệ.
     */
    private Long requireMyMembership(Long projectId, AuthenticatedAccount actor) {
        // Kiểm tra bảo mật: tài khoản phải liên kết hồ sơ nhân viên và thuộc danh sách thành viên dự án
        if (actor == null || actor.employeeId() == null) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Tài khoản hiện tại chưa được liên kết hồ sơ nhân viên.");
        }
        if (!memberRepository.existsByProject_ProjectIdAndEmployee_EmployeeId(projectId, actor.employeeId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Bạn không phải là thành viên của dự án này.");
        }
        return actor.employeeId();
    }

    /**
     * Chức năng: Tìm dự án theo ID hoặc ném ngoại lệ 404 nếu không tồn tại.
     * Đầu vào: Mã dự án {@code projectId}.
     * Xử lý & Kết quả: Truy vấn {@code projectRepository.findById} và trả về thực thể {@code Project}.
     */
    private Project requireProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy dự án #" + projectId));
    }

    /**
     * Chức năng: Tìm đầu việc thuộc đúng dự án chỉ định hoặc ném lỗi 404 nếu không tồn tại.
     * Đầu vào: Mã dự án {@code projectId} và mã đầu việc {@code taskId}.
     * Xử lý & Kết quả: Truy vấn {@code taskRepository.findByTaskIdAndProjectId} và trả về thực thể {@code ProjectTask}.
     */
    private ProjectTask requireTask(Long projectId, Long taskId) {
        return taskRepository.findByTaskIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy đầu việc #" + taskId + " trong dự án #" + projectId));
    }

    /**
     * Chức năng: Tìm bản ghi rủi ro / vấn đề thuộc đúng dự án chỉ định hoặc ném lỗi 404.
     * Đầu vào: Mã dự án {@code projectId} và mã vấn đề {@code issueId}.
     * Xử lý & Kết quả: Truy vấn {@code issueRepository.findByIssueIdAndProjectId} và trả về thực thể {@code ProjectIssue}.
     */
    private ProjectIssue requireIssue(Long projectId, Long issueId) {
        return issueRepository.findByIssueIdAndProjectId(issueId, projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy vấn đề/rủi ro #" + issueId + " trong dự án #" + projectId));
    }

    /**
     * Chức năng: Tìm khoản chi phí thuộc đúng dự án chỉ định hoặc ném lỗi 404.
     * Đầu vào: Mã dự án {@code projectId} và mã khoản chi {@code expenseId}.
     * Xử lý & Kết quả: Truy vấn {@code expenseRepository.findByExpenseIdAndProject_ProjectId} và trả về thực thể {@code ProjectExpense}.
     */
    private ProjectExpense requireExpense(Long projectId, Long expenseId) {
        return expenseRepository.findByExpenseIdAndProject_ProjectId(expenseId, projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy khoản chi #" + expenseId + " trong dự án #" + projectId));
    }

    /**
     * Chức năng: Tìm nhân viên được giao việc khi có truyền {@code assigneeId}.
     * Đầu vào: Mã nhân viên {@code assigneeId} (có thể null).
     * Xử lý & Kết quả: Trả về null nếu không giao cho ai; ngược lại truy vấn {@code employeeRepository.findById} và ném lỗi 404 nếu không thấy.
     */
    private Employee resolveOptionalAssignee(Long assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        return employeeRepository.findById(assigneeId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên được giao #" + assigneeId));
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của số tiền khoản chi phí (phải lớn hơn 0).
     * Đầu vào: Giá trị tiền {@code amount}.
     * Xử lý & Kết quả: Ném {@code BusinessException} 400 nếu số tiền null hoặc nhỏ hơn hoặc bằng 0.
     */
    private void validateExpenseAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Số tiền chi phí phải lớn hơn 0.");
        }
    }

    /**
     * Chức năng: Lấy giá trị phần trăm tiến độ an toàn của dự án, tránh null.
     * Đầu vào: Thực thể {@code Project}.
     * Xử lý & Kết quả: Trả về {@code progressPercent} của dự án hoặc 0 nếu đang null.
     */
    private int safeProgress(Project project) {
        return project.getProgressPercent() != null ? project.getProgressPercent() : 0;
    }

    /**
     * Chức năng: Kiểm tra chuỗi bắt buộc không được null hoặc chỉ chứa khoảng trắng.
     * Đầu vào: Chuỗi đầu vào {@code raw} và thông báo lỗi {@code message}.
     * Xử lý & Kết quả: Trả về chuỗi đã cắt khoảng trắng hai đầu hoặc ném lỗi 400 nếu rỗng.
     */
    private String requireText(String raw, String message) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, message);
        }
        return raw.trim();
    }

    /**
     * Chức năng: Chuẩn hóa chuỗi tùy chọn bằng cách cắt khoảng trắng hai đầu.
     * Đầu vào: Chuỗi đầu vào {@code raw}.
     * Xử lý & Kết quả: Trả về chuỗi đã trim hoặc null nếu đầu vào null/rỗng.
     */
    private String trimOrNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Chức năng: Nối thêm ghi chú mới (như ghi chú duyệt/từ chối) vào ghi chú hiện có và giới hạn độ dài tối đa.
     * Đầu vào: Ghi chú cũ {@code existing}, phần nối thêm {@code addition} và độ dài tối đa {@code maxLen}.
     * Xử lý & Kết quả: Ghép hai chuỗi bằng dấu phân cách và cắt theo {@code maxLen} để vừa cột dữ liệu.
     */
    private String appendNote(String existing, String addition, int maxLen) {
        String base = trimOrNull(existing);
        String combined = base == null ? addition : base + " | " + addition;
        return combined.length() > maxLen ? combined.substring(0, maxLen) : combined;
    }

    /**
     * Chức năng: Chuyển đổi thực thể {@code ProjectTask} sang DTO phản hồi kèm tiến độ tổng của dự án.
     * Đầu vào: Thực thể {@code t} và phần trăm tiến độ {@code projectProgress}.
     * Xử lý & Kết quả: Ánh xạ thông tin đầu việc và người được giao (nếu có) sang {@code ProjectTaskResponse}.
     */
    private ProjectTaskResponse toTaskResponse(ProjectTask t, int projectProgress) {
        Employee assignee = t.getAssignee();
        return new ProjectTaskResponse(
                t.getTaskId(),
                t.getProject().getProjectId(),
                assignee != null ? assignee.getEmployeeId() : null,
                assignee != null ? assignee.getEmployeeCode() : null,
                assignee != null ? assignee.getFullName() : null,
                t.getTitle(),
                t.getDescription(),
                t.getPriority(),
                t.getStatus(),
                t.getDueDate(),
                t.getCompletedAt(),
                t.getDeliverableUrl(),
                t.getCreatedBy(),
                t.getCreatedAt(),
                projectProgress);
    }

    /**
     * Chức năng: Chuyển đổi thực thể {@code ProjectProgressReport} sang DTO phản hồi cho giao diện.
     * Đầu vào: Thực thể {@code ProjectProgressReport}.
     * Xử lý & Kết quả: Ánh xạ thông tin báo cáo và nhân viên báo cáo sang {@code ProjectProgressReportResponse}.
     */
    private ProjectProgressReportResponse toReportResponse(ProjectProgressReport r) {
        Employee rep = r.getReporter();
        return new ProjectProgressReportResponse(
                r.getReportId(),
                r.getProject().getProjectId(),
                rep.getEmployeeId(),
                rep.getEmployeeCode(),
                rep.getFullName(),
                r.getReportDate(),
                r.getProgressPercent() != null ? r.getProgressPercent() : 0,
                r.getWorkDone(),
                r.getNextPlan(),
                r.getBlockers(),
                r.getCreatedAt());
    }

    /**
     * Chức năng: Chuyển đổi thực thể {@code ProjectIssue} sang DTO phản hồi kèm thông tin người báo cáo và người xử lý.
     * Đầu vào: Thực thể {@code ProjectIssue}.
     * Xử lý & Kết quả: Ánh xạ dữ liệu vấn đề/rủi ro sang {@code ProjectIssueResponse}.
     */
    private ProjectIssueResponse toIssueResponse(ProjectIssue i) {
        Employee rep = i.getReporter();
        Employee assignee = i.getAssignee();
        return new ProjectIssueResponse(
                i.getIssueId(),
                i.getProject().getProjectId(),
                rep.getEmployeeId(),
                rep.getEmployeeCode(),
                rep.getFullName(),
                assignee != null ? assignee.getEmployeeId() : null,
                assignee != null ? assignee.getEmployeeCode() : null,
                assignee != null ? assignee.getFullName() : null,
                i.getTitle(),
                i.getDescription(),
                i.getIssueType(),
                i.getSeverity(),
                i.getStatus(),
                i.getResolutionNote(),
                i.getCreatedAt(),
                i.getResolvedAt());
    }

    /**
     * Chức năng: Chuyển đổi thực thể {@code ProjectExpense} sang DTO phản hồi cho giao diện.
     * Đầu vào: Thực thể {@code ProjectExpense}.
     * Xử lý & Kết quả: Ánh xạ chi tiết khoản chi phí dự án sang {@code ProjectExpenseResponse}.
     */
    private ProjectExpenseResponse toExpenseResponse(ProjectExpense e) {
        return new ProjectExpenseResponse(
                e.getExpenseId(),
                e.getProject().getProjectId(),
                e.getTitle(),
                e.getCategory(),
                e.getAmount(),
                e.getExpenseDate(),
                e.getStatus(),
                e.getNote(),
                e.getCreatedBy(),
                e.getApprovedBy(),
                e.getCreatedAt());
    }
}
