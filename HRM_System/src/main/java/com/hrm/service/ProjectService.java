package com.hrm.service;

import com.hrm.dto.ProjectDTOs.MyProjectResponse;
import com.hrm.dto.ProjectDTOs.MyProjectTeammateResponse;
import com.hrm.dto.ProjectDTOs.ProjectMemberEndRequest;
import com.hrm.dto.ProjectDTOs.ProjectMemberRequest;
import com.hrm.dto.ProjectDTOs.ProjectMemberResponse;
import com.hrm.dto.ProjectDTOs.ProjectMemberUpdateRequest;
import com.hrm.dto.ProjectDTOs.ProjectRequest;
import com.hrm.dto.ProjectDTOs.ProjectResponse;
import com.hrm.enums.EmploymentStatus;
import com.hrm.enums.ProjectIssueSeverity;
import com.hrm.enums.ProjectIssueStatus;
import com.hrm.enums.ProjectPriority;
import com.hrm.enums.ProjectStatus;
import com.hrm.enums.ProjectTaskStatus;
import com.hrm.exception.BusinessException;
import com.hrm.model.Employee;
import com.hrm.model.Project;
import com.hrm.model.ProjectMember;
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
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProjectService {

    private record AssignmentLabel(String departmentName, String positionName) {}

    private record ProjectAggregate(
            int activeCount,
            BigDecimal monthlyAllowanceSum,
            long totalTaskCount,
            long completedTaskCount,
            long openIssueCount,
            BigDecimal approvedExpenseTotal) {
        static final ProjectAggregate EMPTY = new ProjectAggregate(0, BigDecimal.ZERO, 0L, 0L, 0L, BigDecimal.ZERO);
    }

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository memberRepository;
    private final EmployeeRepository employeeRepository;
    private final ProjectTaskRepository taskRepository;
    private final ProjectProgressReportRepository reportRepository;
    private final ProjectIssueRepository issueRepository;
    private final ProjectExpenseRepository expenseRepository;
    private final JdbcTemplate jdbcTemplate;

    @Autowired
    public ProjectService(
            ProjectRepository projectRepository,
            ProjectMemberRepository memberRepository,
            EmployeeRepository employeeRepository,
            ProjectTaskRepository taskRepository,
            ProjectProgressReportRepository reportRepository,
            ProjectIssueRepository issueRepository,
            ProjectExpenseRepository expenseRepository,
            JdbcTemplate jdbcTemplate) {
        this.projectRepository = projectRepository;
        this.memberRepository = memberRepository;
        this.employeeRepository = employeeRepository;
        this.taskRepository = taskRepository;
        this.reportRepository = reportRepository;
        this.issueRepository = issueRepository;
        this.expenseRepository = expenseRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Constructor 4 tham số giữ tương thích với unit test hiện có. */
    public ProjectService(
            ProjectRepository projectRepository,
            ProjectMemberRepository memberRepository,
            EmployeeRepository employeeRepository,
            JdbcTemplate jdbcTemplate) {
        this(projectRepository, memberRepository, employeeRepository, null, null, null, null, jdbcTemplate);
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> listProjects(String keyword, ProjectStatus status) {
        String normalizedPattern = toLikePattern(keyword);
        List<Project> projects = projectRepository.searchProjects(normalizedPattern, status);
        if (projects.isEmpty()) {
            return List.of();
        }

        List<Long> projectIds = projects.stream().map(Project::getProjectId).toList();
        Map<Long, ProjectAggregate> aggregates = aggregateProjectMetrics(projectIds);

        return projects.stream()
                .map(p -> toProjectResponse(p, aggregates.getOrDefault(p.getProjectId(), ProjectAggregate.EMPTY)))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProjectById(Long projectId) {
        Project project = requireProject(projectId);
        Map<Long, ProjectAggregate> aggregates = aggregateProjectMetrics(List.of(projectId));
        return toProjectResponse(project, aggregates.getOrDefault(projectId, ProjectAggregate.EMPTY));
    }

    @Transactional
    public ProjectResponse createProject(ProjectRequest req, AuthenticatedAccount actor) {
        String code = normalizeCode(req.projectCode());
        String name = normalizeRequiredText(req.projectName(), "Tên dự án không được để trống");
        validateProjectDates(req.startDate(), req.endDate());

        if (projectRepository.existsByProjectCodeIgnoreCase(code)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Mã dự án '" + code + "' đã tồn tại trong hệ thống.");
        }

        BigDecimal budget = sanitizeNonNegativeMoney(req.budgetAmount(), "Ngân sách dự kiến phải lớn hơn hoặc bằng 0.");
        int progress = sanitizeProgress(req.progressPercent(), 0);
        ProjectPriority priority = req.priority() != null ? req.priority() : ProjectPriority.TRUNG_BINH;

        Project entity = new Project();
        entity.setProjectCode(code);
        entity.setProjectName(name);
        entity.setDescription(normalizeOptionalText(req.description()));
        entity.setStartDate(req.startDate());
        entity.setEndDate(req.endDate());
        entity.setStatus(req.status() != null ? req.status() : ProjectStatus.CHUAN_BI);
        entity.setBudgetAmount(budget);
        entity.setProgressPercent(progress);
        entity.setPriority(priority);
        entity.setCreatedBy(actor != null ? actor.accountId() : null);
        entity.setCreatedAt(LocalDateTime.now());

        try {
            Project saved = projectRepository.saveAndFlush(entity);
            return toProjectResponse(saved, ProjectAggregate.EMPTY);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(HttpStatus.CONFLICT, "Mã dự án '" + code + "' đã tồn tại hoặc dữ liệu không hợp lệ.");
        }
    }

    @Transactional
    public ProjectResponse updateProject(Long projectId, ProjectRequest req) {
        Project entity = requireProject(projectId);
        String code = normalizeCode(req.projectCode());
        String name = normalizeRequiredText(req.projectName(), "Tên dự án không được để trống");
        validateProjectDates(req.startDate(), req.endDate());

        if (projectRepository.existsByProjectCodeIgnoreCaseAndProjectIdNot(code, projectId)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Mã dự án '" + code + "' đã được sử dụng bởi dự án khác.");
        }

        if (req.status() == ProjectStatus.HOAN_THANH && entity.getStatus() != ProjectStatus.HOAN_THANH) {
            validateReadyToClose(projectId);
        }

        entity.setProjectCode(code);
        entity.setProjectName(name);
        entity.setDescription(normalizeOptionalText(req.description()));
        entity.setStartDate(req.startDate());
        entity.setEndDate(req.endDate());
        if (req.status() != null) {
            entity.setStatus(req.status());
        }
        if (req.budgetAmount() != null) {
            entity.setBudgetAmount(sanitizeNonNegativeMoney(req.budgetAmount(), "Ngân sách dự kiến phải lớn hơn hoặc bằng 0."));
        }
        if (req.progressPercent() != null) {
            entity.setProgressPercent(sanitizeProgress(req.progressPercent(), entity.getProgressPercent() != null ? entity.getProgressPercent() : 0));
        }
        if (req.priority() != null) {
            entity.setPriority(req.priority());
        }
        entity.setUpdatedAt(LocalDateTime.now());

        try {
            Project saved = projectRepository.saveAndFlush(entity);
            Map<Long, ProjectAggregate> aggregates = aggregateProjectMetrics(List.of(projectId));
            return toProjectResponse(saved, aggregates.getOrDefault(projectId, ProjectAggregate.EMPTY));
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(HttpStatus.CONFLICT, "Không thể cập nhật dự án do trùng mã hoặc vi phạm ràng buộc dữ liệu.");
        }
    }

    @Transactional
    public ProjectResponse updateProjectStatus(Long projectId, ProjectStatus status) {
        if (status == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Trạng thái dự án không được để trống.");
        }
        Project entity = requireProject(projectId);
        if (status == ProjectStatus.HOAN_THANH && entity.getStatus() != ProjectStatus.HOAN_THANH) {
            validateReadyToClose(projectId);
        }
        entity.setStatus(status);
        entity.setUpdatedAt(LocalDateTime.now());
        Project saved = projectRepository.saveAndFlush(entity);
        Map<Long, ProjectAggregate> aggregates = aggregateProjectMetrics(List.of(projectId));
        return toProjectResponse(saved, aggregates.getOrDefault(projectId, ProjectAggregate.EMPTY));
    }

    @Transactional
    public void deleteProject(Long projectId) {
        Project entity = requireProject(projectId);
        List<String> blockers = new ArrayList<>();
        if (memberRepository.existsByProject_ProjectId(projectId)) {
            blockers.add("nhân sự tham gia");
        }
        if (taskRepository != null && taskRepository.existsByProject_ProjectId(projectId)) {
            blockers.add("đầu việc (tasks)");
        }
        if (reportRepository != null && reportRepository.existsByProject_ProjectId(projectId)) {
            blockers.add("báo cáo tiến độ");
        }
        if (issueRepository != null && issueRepository.existsByProject_ProjectId(projectId)) {
            blockers.add("rủi ro / vấn đề phát sinh");
        }
        if (expenseRepository != null && expenseRepository.existsByProject_ProjectId(projectId)) {
            blockers.add("chi phí phát sinh");
        }
        if (!blockers.isEmpty()) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Không thể xóa dự án vì đã phát sinh dữ liệu: " + String.join(", ", blockers)
                            + ". Hãy chuyển trạng thái sang 'Hoàn thành' thay vì xóa.");
        }
        projectRepository.delete(entity);
    }

    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> listMembers(Long projectId, Boolean activeOnly) {
        requireProject(projectId);
        List<ProjectMember> members = memberRepository.findMembersByProjectId(projectId, Boolean.TRUE.equals(activeOnly));
        if (members.isEmpty()) {
            return List.of();
        }
        Set<Long> employeeIds = members.stream()
                .map(pm -> pm.getEmployee().getEmployeeId())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, AssignmentLabel> labels = loadActiveAssignments(employeeIds);
        return members.stream()
                .map(pm -> toMemberResponse(pm, labels.get(pm.getEmployee().getEmployeeId())))
                .toList();
    }

    @Transactional
    public ProjectMemberResponse addMember(Long projectId, ProjectMemberRequest req) {
        Project project = requireProject(projectId);
        Employee employee = employeeRepository.findById(req.employeeId())
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên #" + req.employeeId()));

        if (employee.getEmploymentStatus() != EmploymentStatus.DANG_LAM) {
            throw new BusinessException(HttpStatus.CONFLICT, "Chỉ được phân công nhân viên đang làm việc vào dự án.");
        }

        if (memberRepository.existsByProject_ProjectIdAndEmployee_EmployeeIdAndLeftDateIsNull(projectId, employee.getEmployeeId())) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Nhân viên " + employee.getFullName() + " hiện đang tham gia dự án này, không thể phân công trùng.");
        }

        BigDecimal allowance = sanitizeNonNegativeMoney(req.monthlyAllowance(), "Phụ cấp dự án hàng tháng phải lớn hơn hoặc bằng 0.");

        ProjectMember member = new ProjectMember();
        member.setProject(project);
        member.setEmployee(employee);
        member.setProjectRole(req.projectRole());
        member.setJoinedDate(req.joinedDate());
        member.setLeftDate(null);
        member.setProjectAllowance(allowance);
        member.setNote(normalizeOptionalText(req.note()));

        try {
            ProjectMember saved = memberRepository.saveAndFlush(member);
            Map<Long, AssignmentLabel> labels = loadActiveAssignments(List.of(employee.getEmployeeId()));
            return toMemberResponse(saved, labels.get(employee.getEmployeeId()));
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Nhân viên này đã được phân công đang hoạt động trong dự án hoặc dữ liệu phân công không hợp lệ.");
        }
    }

    @Transactional
    public ProjectMemberResponse updateMember(Long projectId, Long memberId, ProjectMemberUpdateRequest req) {
        ProjectMember member = memberRepository.findByProjectMemberIdAndProject_ProjectId(memberId, projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy thành viên #" + memberId + " trong dự án #" + projectId));

        if (req.projectRole() != null) {
            member.setProjectRole(req.projectRole());
        }
        if (req.monthlyAllowance() != null) {
            member.setProjectAllowance(sanitizeNonNegativeMoney(req.monthlyAllowance(), "Phụ cấp dự án hàng tháng phải lớn hơn hoặc bằng 0."));
        }
        if (req.joinedDate() != null) {
            if (member.getLeftDate() != null && member.getLeftDate().isBefore(req.joinedDate())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "Ngày bắt đầu tham gia không được sau ngày rời dự án.");
            }
            member.setJoinedDate(req.joinedDate());
        }
        if (req.note() != null) {
            member.setNote(normalizeOptionalText(req.note()));
        }

        ProjectMember saved = memberRepository.saveAndFlush(member);
        Long empId = saved.getEmployee().getEmployeeId();
        Map<Long, AssignmentLabel> labels = loadActiveAssignments(List.of(empId));
        return toMemberResponse(saved, labels.get(empId));
    }

    @Transactional
    public ProjectMemberResponse endMemberParticipation(Long projectId, Long memberId, ProjectMemberEndRequest req) {
        ProjectMember member = memberRepository.findByProjectMemberIdAndProject_ProjectId(memberId, projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy thành viên #" + memberId + " trong dự án #" + projectId));

        if (member.getLeftDate() != null) {
            throw new BusinessException(HttpStatus.CONFLICT, "Nhân viên này đã kết thúc tham gia dự án vào ngày " + member.getLeftDate() + ".");
        }
        if (req.leftDate() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Ngày kết thúc tham gia không được để trống.");
        }
        if (req.leftDate().isBefore(member.getJoinedDate())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Ngày rời dự án không được nhỏ hơn ngày bắt đầu tham gia (" + member.getJoinedDate() + ").");
        }

        member.setLeftDate(req.leftDate());
        String incomingNote = normalizeOptionalText(req.note());
        if (incomingNote != null) {
            String existingNote = normalizeOptionalText(member.getNote());
            String combined = (existingNote == null) ? incomingNote : existingNote + " | Kết thúc: " + incomingNote;
            if (combined.length() > 500) {
                combined = combined.substring(0, 500);
            }
            member.setNote(combined);
        }

        ProjectMember saved = memberRepository.saveAndFlush(member);
        Long empId = saved.getEmployee().getEmployeeId();
        Map<Long, AssignmentLabel> labels = loadActiveAssignments(List.of(empId));
        return toMemberResponse(saved, labels.get(empId));
    }

    /**
     * Trả về danh sách dự án của chính tài khoản đang đăng nhập.
     * Luôn lấy employeeId từ JWT token (AuthenticatedAccount), không bao giờ tin ID từ client.
     */
    @Transactional(readOnly = true)
    public List<MyProjectResponse> getMyProjects(AuthenticatedAccount actor) {
        if (actor == null || actor.employeeId() == null) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Tài khoản hiện tại chưa được liên kết hồ sơ nhân viên.");
        }

        List<ProjectMember> myMemberships = memberRepository.findAllByEmployeeIdWithProject(actor.employeeId());
        if (myMemberships.isEmpty()) {
            return List.of();
        }

        Set<Long> projectIds = myMemberships.stream()
                .map(pm -> pm.getProject().getProjectId())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<ProjectMember> allProjectMembers = memberRepository.findAllByProjectIdsWithEmployee(projectIds);
        Map<Long, List<ProjectMember>> membersByProject = new HashMap<>();
        Set<Long> allEmployeeIds = new LinkedHashSet<>();
        for (ProjectMember pm : allProjectMembers) {
            membersByProject.computeIfAbsent(pm.getProject().getProjectId(), k -> new ArrayList<>()).add(pm);
            allEmployeeIds.add(pm.getEmployee().getEmployeeId());
        }

        Map<Long, AssignmentLabel> assignmentLabels = loadActiveAssignments(allEmployeeIds);

        Map<Long, long[]> myTaskStats = new HashMap<>();
        if (taskRepository != null) {
            for (Object[] row : taskRepository.summarizeMyTaskCounts(projectIds, actor.employeeId())) {
                Long pid = ((Number) row[0]).longValue();
                long total = ((Number) row[1]).longValue();
                long pending = row[2] != null ? ((Number) row[2]).longValue() : 0L;
                myTaskStats.put(pid, new long[] {total, pending});
            }
        }

        List<MyProjectResponse> responses = new ArrayList<>(myMemberships.size());
        for (ProjectMember mine : myMemberships) {
            Project project = mine.getProject();
            List<ProjectMember> roster = membersByProject.getOrDefault(project.getProjectId(), List.of());

            List<MyProjectTeammateResponse> teammates = roster.stream()
                    .map(pm -> {
                        Employee emp = pm.getEmployee();
                        AssignmentLabel label = assignmentLabels.get(emp.getEmployeeId());
                        return new MyProjectTeammateResponse(
                                pm.getProjectMemberId(),
                                emp.getEmployeeId(),
                                emp.getEmployeeCode(),
                                emp.getFullName(),
                                label != null ? label.departmentName() : null,
                                label != null ? label.positionName() : null,
                                pm.getProjectRole(),
                                pm.getJoinedDate(),
                                pm.getLeftDate(),
                                pm.getLeftDate() == null);
                    })
                    .toList();

            int activeTeammateCount = (int) roster.stream().filter(pm -> pm.getLeftDate() == null).count();
            long[] taskStat = myTaskStats.getOrDefault(project.getProjectId(), new long[] {0L, 0L});

            responses.add(new MyProjectResponse(
                    mine.getProjectMemberId(),
                    project.getProjectId(),
                    project.getProjectCode(),
                    project.getProjectName(),
                    project.getDescription(),
                    project.getStartDate(),
                    project.getEndDate(),
                    project.getStatus(),
                    project.getProgressPercent() != null ? project.getProgressPercent() : 0,
                    project.getPriority() != null ? project.getPriority() : ProjectPriority.TRUNG_BINH,
                    mine.getProjectRole(),
                    mine.getJoinedDate(),
                    mine.getLeftDate(),
                    mine.getLeftDate() == null,
                    mine.getProjectAllowance() != null ? mine.getProjectAllowance() : BigDecimal.ZERO,
                    mine.getNote(),
                    activeTeammateCount,
                    taskStat[0],
                    taskStat[1],
                    teammates));
        }

        return responses;
    }

    /**
     * Kiểm tra điều kiện đóng dự án (chuyển sang HOAN_THANH):
     * - Không còn đầu việc nào chưa hoàn thành.
     * - Không còn vấn đề/rủi ro mức NGHIEM_TRONG nào chưa được giải quyết.
     */
    private void validateReadyToClose(Long projectId) {
        long unfinishedTasks = (taskRepository != null)
                ? taskRepository.countByProject_ProjectIdAndStatusNot(projectId, ProjectTaskStatus.HOAN_THANH)
                : 0L;
        long unresolvedCriticalIssues = (issueRepository != null)
                ? issueRepository.countByProject_ProjectIdAndSeverityAndStatusNot(
                        projectId, ProjectIssueSeverity.NGHIEM_TRONG, ProjectIssueStatus.DA_GIAI_QUYET)
                : 0L;

        if (unfinishedTasks > 0 || unresolvedCriticalIssues > 0) {
            List<String> reasons = new ArrayList<>();
            if (unfinishedTasks > 0) {
                reasons.add("còn " + unfinishedTasks + " đầu việc chưa hoàn thành");
            }
            if (unresolvedCriticalIssues > 0) {
                reasons.add("còn " + unresolvedCriticalIssues + " vấn đề/rủi ro mức Nghiêm trọng chưa giải quyết");
            }
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Không thể đóng dự án (chuyển sang Hoàn thành) vì " + String.join(" và ", reasons) + ".");
        }
    }

    private Project requireProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy dự án #" + projectId));
    }

    private Map<Long, ProjectAggregate> aggregateProjectMetrics(Collection<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<ProjectMember> activeMembers = memberRepository.findActiveByProjectIds(projectIds);
        Map<Long, int[]> countHolder = new HashMap<>();
        Map<Long, BigDecimal> allowanceHolder = new HashMap<>();

        for (ProjectMember pm : activeMembers) {
            Long pId = pm.getProject().getProjectId();
            countHolder.computeIfAbsent(pId, k -> new int[1])[0]++;
            BigDecimal amt = pm.getProjectAllowance() != null ? pm.getProjectAllowance() : BigDecimal.ZERO;
            allowanceHolder.merge(pId, amt, BigDecimal::add);
        }

        Map<Long, long[]> taskHolder = new HashMap<>();
        if (taskRepository != null) {
            for (Object[] row : taskRepository.summarizeCountsByProjectIds(projectIds)) {
                Long pId = ((Number) row[0]).longValue();
                long total = ((Number) row[1]).longValue();
                long done = row[2] != null ? ((Number) row[2]).longValue() : 0L;
                taskHolder.put(pId, new long[] {total, done});
            }
        }

        Map<Long, Long> openIssueHolder = new HashMap<>();
        if (issueRepository != null) {
            for (Object[] row : issueRepository.countOpenIssuesByProjectIds(projectIds)) {
                openIssueHolder.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }

        Map<Long, BigDecimal> approvedExpenseHolder = new HashMap<>();
        if (expenseRepository != null) {
            for (Object[] row : expenseRepository.sumApprovedByProjectIds(projectIds)) {
                approvedExpenseHolder.put(((Number) row[0]).longValue(), (BigDecimal) row[1]);
            }
        }

        Map<Long, ProjectAggregate> result = new HashMap<>();
        for (Long pId : projectIds) {
            int count = countHolder.containsKey(pId) ? countHolder.get(pId)[0] : 0;
            BigDecimal sum = allowanceHolder.getOrDefault(pId, BigDecimal.ZERO);
            long[] tasks = taskHolder.getOrDefault(pId, new long[] {0L, 0L});
            long openIssues = openIssueHolder.getOrDefault(pId, 0L);
            BigDecimal approvedExp = approvedExpenseHolder.getOrDefault(pId, BigDecimal.ZERO);
            result.put(pId, new ProjectAggregate(count, sum, tasks[0], tasks[1], openIssues, approvedExp));
        }
        return result;
    }

    private Map<Long, AssignmentLabel> loadActiveAssignments(Collection<Long> employeeIds) {
        if (jdbcTemplate == null || employeeIds == null || employeeIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> idList = new ArrayList<>(new LinkedHashSet<>(employeeIds));
        String placeholders = idList.stream().map(id -> "?").collect(Collectors.joining(", "));
        String sql = """
                SELECT e.employee_id,
                       d.department_name,
                       pos.position_name
                FROM dbo.employees e
                OUTER APPLY (
                    SELECT TOP 1 a.department_id, a.position_id
                    FROM dbo.employee_assignments a
                    WHERE a.employee_id = e.employee_id
                      AND a.effective_from <= CAST(GETDATE() AS DATE)
                      AND (a.effective_to IS NULL OR a.effective_to > CAST(GETDATE() AS DATE))
                    ORDER BY a.effective_from DESC, a.assignment_id DESC
                ) cur
                LEFT JOIN dbo.departments d ON d.department_id = cur.department_id
                LEFT JOIN dbo.positions pos ON pos.position_id = cur.position_id
                WHERE e.employee_id IN (""" + placeholders + ")";

        Map<Long, AssignmentLabel> map = new HashMap<>();
        try {
            jdbcTemplate.query(sql, rs -> {
                map.put(
                        rs.getLong("employee_id"),
                        new AssignmentLabel(rs.getString("department_name"), rs.getString("position_name")));
            }, idList.toArray());
        } catch (Exception ignored) {
            // Giữ an toàn khi chạy trên H2 hoặc DB chưa có bảng assignment đầy đủ
        }
        return map;
    }

    private ProjectResponse toProjectResponse(Project p, ProjectAggregate agg) {
        return new ProjectResponse(
                p.getProjectId(),
                p.getProjectCode(),
                p.getProjectName(),
                p.getDescription(),
                p.getStartDate(),
                p.getEndDate(),
                p.getStatus(),
                p.getBudgetAmount() != null ? p.getBudgetAmount() : BigDecimal.ZERO,
                p.getProgressPercent() != null ? p.getProgressPercent() : 0,
                p.getPriority() != null ? p.getPriority() : ProjectPriority.TRUNG_BINH,
                agg.activeCount(),
                agg.monthlyAllowanceSum(),
                agg.totalTaskCount(),
                agg.completedTaskCount(),
                agg.openIssueCount(),
                agg.approvedExpenseTotal(),
                p.getCreatedAt(),
                p.getUpdatedAt());
    }

    private ProjectMemberResponse toMemberResponse(ProjectMember pm, AssignmentLabel label) {
        Employee emp = pm.getEmployee();
        return new ProjectMemberResponse(
                pm.getProjectMemberId(),
                pm.getProject().getProjectId(),
                emp.getEmployeeId(),
                emp.getEmployeeCode(),
                emp.getFullName(),
                label != null ? label.departmentName() : null,
                label != null ? label.positionName() : null,
                pm.getProjectRole(),
                pm.getProjectAllowance() != null ? pm.getProjectAllowance() : BigDecimal.ZERO,
                pm.getJoinedDate(),
                pm.getLeftDate(),
                pm.getNote());
    }

    private String normalizeCode(String raw) {
        String trimmed = normalizeRequiredText(raw, "Mã dự án không được để trống");
        return trimmed.toUpperCase(Locale.ROOT);
    }

    private String normalizeRequiredText(String raw, String message) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, message);
        }
        return raw.trim();
    }

    private String normalizeOptionalText(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private BigDecimal sanitizeNonNegativeMoney(BigDecimal raw, String message) {
        if (raw == null) {
            return BigDecimal.ZERO;
        }
        if (raw.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, message);
        }
        return raw;
    }

    private int sanitizeProgress(Integer raw, int fallback) {
        int val = raw != null ? raw : fallback;
        if (val < 0 || val > 100) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Tiến độ dự án phải nằm trong khoảng 0 đến 100%.");
        }
        return val;
    }

    private void validateProjectDates(LocalDate startDate, LocalDate endDate) {
        if (startDate == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Ngày bắt đầu dự án không được để trống.");
        }
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Ngày kết thúc dự án không được nhỏ hơn ngày bắt đầu.");
        }
    }

    private String toLikePattern(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return null;
        }
        String escaped = keyword.trim()
                .toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }
}
