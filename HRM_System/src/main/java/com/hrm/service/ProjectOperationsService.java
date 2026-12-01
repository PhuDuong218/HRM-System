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

@Service
public class ProjectOperationsService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;
    private final EmployeeRepository employeeRepository;
    private final ProjectTaskRepository taskRepository;
    private final ProjectProgressReportRepository reportRepository;
    private final ProjectIssueRepository issueRepository;
    private final ProjectExpenseRepository expenseRepository;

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

    @Transactional
    public ProjectTaskResponse updateTaskStatus(Long projectId, Long taskId, ProjectTaskStatusUpdateRequest req) {
        Project project = requireProject(projectId);
        ProjectTask task = requireTask(projectId, taskId);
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

    @Transactional(readOnly = true)
    public List<ProjectProgressReportResponse> listReports(Long projectId) {
        requireProject(projectId);
        return reportRepository.findByProjectIdWithReporter(projectId).stream()
                .map(this::toReportResponse)
                .toList();
    }

    @Transactional
    public ProjectProgressReportResponse createReport(
            Long projectId,
            ProjectProgressReportRequest req,
            AuthenticatedAccount actor) {
        Project project = requireProject(projectId);
        Long reporterId = req.reporterId() != null ? req.reporterId() : (actor != null ? actor.employeeId() : null);
        if (reporterId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Không xác định được nhân viên báo cáo tiến độ.");
        }
        return saveReport(project, reporterId, req);
    }

    // =========================================================================
    // 3. ISSUES (RỦI RO / VẤN ĐỀ PHÁT SINH) — ADMIN / HR
    // =========================================================================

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

    @Transactional
    public ProjectIssueResponse createIssue(Long projectId, ProjectIssueRequest req, AuthenticatedAccount actor) {
        Project project = requireProject(projectId);
        Long reporterId = req.reportedById() != null ? req.reportedById() : (actor != null ? actor.employeeId() : null);
        if (reporterId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Không xác định được người báo cáo vấn đề/rủi ro.");
        }
        return saveIssue(project, reporterId, req);
    }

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

    @Transactional
    public ProjectIssueResponse resolveIssue(Long projectId, Long issueId, ProjectIssueResolveRequest req) {
        requireProject(projectId);
        ProjectIssue issue = requireIssue(projectId, issueId);
        if (req.status() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Trạng thái xử lý không được để trống.");
        }
        if (req.assigneeId() != null) {
            issue.setAssignee(resolveOptionalAssignee(req.assigneeId()));
        }
        String note = trimOrNull(req.resolutionNote());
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

    @Transactional
    public void deleteIssue(Long projectId, Long issueId) {
        requireProject(projectId);
        ProjectIssue issue = requireIssue(projectId, issueId);
        issueRepository.delete(issue);
    }

    // =========================================================================
    // 4. EXPENSES & BUDGET SUMMARY (CHI PHÍ PHÁT SINH & NGÂN SÁCH) — ADMIN / HR
    // =========================================================================

    @Transactional(readOnly = true)
    public ProjectExpenseSummaryResponse getExpenseSummary(Long projectId, ProjectExpenseStatus statusFilter) {
        Project project = requireProject(projectId);
        List<ProjectExpenseResponse> items = expenseRepository.findByProjectFiltered(projectId, statusFilter).stream()
                .map(this::toExpenseResponse)
                .toList();

        BigDecimal budget = project.getBudgetAmount() != null ? project.getBudgetAmount() : BigDecimal.ZERO;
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

    @Transactional
    public ProjectExpenseResponse createExpense(Long projectId, ProjectExpenseRequest req, AuthenticatedAccount actor) {
        Project project = requireProject(projectId);
        validateExpenseAmount(req.amount());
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

    @Transactional
    public ProjectExpenseResponse updateExpense(Long projectId, Long expenseId, ProjectExpenseRequest req) {
        requireProject(projectId);
        ProjectExpense expense = requireExpense(projectId, expenseId);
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

    @Transactional
    public ProjectExpenseResponse approveExpense(
            Long projectId,
            Long expenseId,
            ProjectExpenseDecisionRequest req,
            AuthenticatedAccount actor) {
        requireProject(projectId);
        ProjectExpense expense = requireExpense(projectId, expenseId);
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

    @Transactional
    public ProjectExpenseResponse rejectExpense(
            Long projectId,
            Long expenseId,
            ProjectExpenseDecisionRequest req,
            AuthenticatedAccount actor) {
        requireProject(projectId);
        ProjectExpense expense = requireExpense(projectId, expenseId);
        if (expense.getStatus() != ProjectExpenseStatus.CHO_DUYET) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Khoản chi này đã được xử lý trước đó (trạng thái hiện tại: " + expense.getStatus() + ").");
        }
        String reason = req != null ? trimOrNull(req.note()) : null;
        if (reason == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Vui lòng nhập lý do từ chối khoản chi.");
        }
        expense.setStatus(ProjectExpenseStatus.TU_CHOI);
        expense.setApprovedBy(actor != null ? actor.accountId() : null);
        expense.setNote(appendNote(expense.getNote(), "Từ chối: " + reason, 1000));
        return toExpenseResponse(expenseRepository.saveAndFlush(expense));
    }

    @Transactional
    public void deleteExpense(Long projectId, Long expenseId) {
        requireProject(projectId);
        ProjectExpense expense = requireExpense(projectId, expenseId);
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

    @Transactional(readOnly = true)
    public List<ProjectTaskResponse> listMyProjectTasks(Long projectId, AuthenticatedAccount actor) {
        Long employeeId = requireMyMembership(projectId, actor);
        Project project = requireProject(projectId);
        int progress = safeProgress(project);
        return taskRepository.findByProjectAndAssignee(projectId, employeeId).stream()
                .map(t -> toTaskResponse(t, progress))
                .toList();
    }

    @Transactional
    public ProjectTaskResponse updateMyTaskStatus(
            Long projectId,
            Long taskId,
            ProjectTaskStatusUpdateRequest req,
            AuthenticatedAccount actor) {
        Long employeeId = requireMyMembership(projectId, actor);
        Project project = requireProject(projectId);
        ProjectTask task = requireTask(projectId, taskId);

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

    @Transactional(readOnly = true)
    public List<ProjectProgressReportResponse> listMyProjectReports(Long projectId, AuthenticatedAccount actor) {
        requireMyMembership(projectId, actor);
        return reportRepository.findByProjectIdWithReporter(projectId).stream()
                .map(this::toReportResponse)
                .toList();
    }

    @Transactional
    public ProjectProgressReportResponse createMyProjectReport(
            Long projectId,
            ProjectProgressReportRequest req,
            AuthenticatedAccount actor) {
        Long employeeId = requireMyMembership(projectId, actor);
        Project project = requireProject(projectId);
        return saveReport(project, employeeId, req);
    }

    @Transactional(readOnly = true)
    public List<ProjectIssueResponse> listMyProjectIssues(Long projectId, AuthenticatedAccount actor) {
        requireMyMembership(projectId, actor);
        return issueRepository.findByProjectFiltered(projectId, null, null, null).stream()
                .map(this::toIssueResponse)
                .toList();
    }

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

    private ProjectProgressReportResponse saveReport(
            Project project,
            Long reporterId,
            ProjectProgressReportRequest req) {
        Employee reporter = employeeRepository.findById(reporterId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên báo cáo #" + reporterId));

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

    private int recalculateProjectProgress(Project project) {
        long total = taskRepository.countByProject_ProjectId(project.getProjectId());
        int progress;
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

    private Long requireMyMembership(Long projectId, AuthenticatedAccount actor) {
        if (actor == null || actor.employeeId() == null) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Tài khoản hiện tại chưa được liên kết hồ sơ nhân viên.");
        }
        if (!memberRepository.existsByProject_ProjectIdAndEmployee_EmployeeId(projectId, actor.employeeId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Bạn không phải là thành viên của dự án này.");
        }
        return actor.employeeId();
    }

    private Project requireProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy dự án #" + projectId));
    }

    private ProjectTask requireTask(Long projectId, Long taskId) {
        return taskRepository.findByTaskIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy đầu việc #" + taskId + " trong dự án #" + projectId));
    }

    private ProjectIssue requireIssue(Long projectId, Long issueId) {
        return issueRepository.findByIssueIdAndProjectId(issueId, projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy vấn đề/rủi ro #" + issueId + " trong dự án #" + projectId));
    }

    private ProjectExpense requireExpense(Long projectId, Long expenseId) {
        return expenseRepository.findByExpenseIdAndProject_ProjectId(expenseId, projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy khoản chi #" + expenseId + " trong dự án #" + projectId));
    }

    private Employee resolveOptionalAssignee(Long assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        return employeeRepository.findById(assigneeId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên được giao #" + assigneeId));
    }

    private void validateExpenseAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Số tiền chi phí phải lớn hơn 0.");
        }
    }

    private int safeProgress(Project project) {
        return project.getProgressPercent() != null ? project.getProgressPercent() : 0;
    }

    private String requireText(String raw, String message) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, message);
        }
        return raw.trim();
    }

    private String trimOrNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String appendNote(String existing, String addition, int maxLen) {
        String base = trimOrNull(existing);
        String combined = base == null ? addition : base + " | " + addition;
        return combined.length() > maxLen ? combined.substring(0, maxLen) : combined;
    }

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
