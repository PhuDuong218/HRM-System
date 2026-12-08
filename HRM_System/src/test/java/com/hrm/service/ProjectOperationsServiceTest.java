package com.hrm.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.hrm.dto.ProjectDTOs.ProjectExpenseDecisionRequest;
import com.hrm.dto.ProjectDTOs.ProjectExpenseSummaryResponse;
import com.hrm.dto.ProjectDTOs.ProjectTaskResponse;
import com.hrm.dto.ProjectDTOs.ProjectTaskStatusUpdateRequest;
import com.hrm.enums.ProjectExpenseStatus;
import com.hrm.enums.ProjectIssueSeverity;
import com.hrm.enums.ProjectIssueStatus;
import com.hrm.enums.ProjectStatus;
import com.hrm.enums.ProjectTaskStatus;
import com.hrm.exception.BusinessException;
import com.hrm.model.Employee;
import com.hrm.model.Project;
import com.hrm.model.ProjectExpense;
import com.hrm.model.ProjectMember;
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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ProjectOperationsServiceTest {

    private ProjectRepository projectRepository;
    private ProjectMemberRepository memberRepository;
    private EmployeeRepository employeeRepository;
    private ProjectTaskRepository taskRepository;
    private ProjectProgressReportRepository reportRepository;
    private ProjectIssueRepository issueRepository;
    private ProjectExpenseRepository expenseRepository;
    private ProjectOperationsService operationsService;
    private ProjectService projectService;

    @BeforeEach
    void setUp() {
        projectRepository = mock(ProjectRepository.class);
        memberRepository = mock(ProjectMemberRepository.class);
        employeeRepository = mock(EmployeeRepository.class);
        taskRepository = mock(ProjectTaskRepository.class);
        reportRepository = mock(ProjectProgressReportRepository.class);
        issueRepository = mock(ProjectIssueRepository.class);
        expenseRepository = mock(ProjectExpenseRepository.class);

        operationsService = new ProjectOperationsService(
                projectRepository, memberRepository, employeeRepository,
                taskRepository, reportRepository, issueRepository, expenseRepository);
        projectService = new ProjectService(
                projectRepository, memberRepository, employeeRepository,
                taskRepository, reportRepository, issueRepository, expenseRepository, null);
    }

    @Test
    void recalculatesProjectProgressWhenTaskCompleted() {
        Project project = new Project();
        project.setProjectId(1L);
        project.setProgressPercent(0);

        ProjectTask task = new ProjectTask();
        task.setTaskId(10L);
        task.setProject(project);
        task.setTitle("Thiết kế API");
        task.setStatus(ProjectTaskStatus.DANG_LAM);

        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));
        when(taskRepository.findByTaskIdAndProjectId(10L, 1L)).thenReturn(Optional.of(task));
        when(taskRepository.saveAndFlush(any(ProjectTask.class))).thenAnswer(inv -> inv.getArgument(0));
        when(taskRepository.countByProject_ProjectId(1L)).thenReturn(4L);
        when(taskRepository.countByProject_ProjectIdAndStatus(1L, ProjectTaskStatus.HOAN_THANH)).thenReturn(2L);

        ProjectTaskResponse res = operationsService.updateTaskStatus(
                1L, 10L, new ProjectTaskStatusUpdateRequest(ProjectTaskStatus.HOAN_THANH, "https://docs.example/api"));

        assertEquals(ProjectTaskStatus.HOAN_THANH, res.status());
        assertNotNull(res.completedAt());
        assertEquals(50, res.projectProgressPercent());
        assertEquals(50, project.getProgressPercent());
    }

    @Test
    void blocksClosingProjectWhenUnfinishedTasksOrCriticalIssuesRemain() {
        Project project = new Project();
        project.setProjectId(2L);
        project.setStatus(ProjectStatus.DANG_THUC_HIEN);

        when(projectRepository.findById(2L)).thenReturn(Optional.of(project));
        when(taskRepository.countByProject_ProjectIdAndStatusNot(2L, ProjectTaskStatus.HOAN_THANH)).thenReturn(3L);
        when(issueRepository.countByProject_ProjectIdAndSeverityAndStatusNot(
                2L, ProjectIssueSeverity.NGHIEM_TRONG, ProjectIssueStatus.DA_GIAI_QUYET)).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> projectService.updateProjectStatus(2L, ProjectStatus.HOAN_THANH));

        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
        assertTrue(ex.getMessage().contains("3 đầu việc chưa hoàn thành"));
        assertTrue(ex.getMessage().contains("1 vấn đề/rủi ro mức Nghiêm trọng"));
    }

    @Test
    void computesBudgetVsAllowanceAndApprovedExpenses() {
        Project project = new Project();
        project.setProjectId(3L);
        project.setBudgetAmount(new BigDecimal("10000000"));

        ProjectMember m1 = new ProjectMember();
        m1.setProject(project);
        m1.setProjectAllowance(new BigDecimal("4000000"));

        ProjectExpense e1 = new ProjectExpense();
        e1.setExpenseId(100L);
        e1.setProject(project);
        e1.setTitle("Thuê máy chủ cloud");
        e1.setAmount(new BigDecimal("7500000"));
        e1.setExpenseDate(LocalDate.of(2026, 5, 1));
        e1.setStatus(ProjectExpenseStatus.DA_DUYET);

        when(projectRepository.findById(3L)).thenReturn(Optional.of(project));
        when(expenseRepository.findByProjectFiltered(3L, null)).thenReturn(List.of(e1));
        when(memberRepository.findActiveByProjectIds(List.of(3L))).thenReturn(List.of(m1));
        when(expenseRepository.sumAmountByProjectIdAndStatus(3L, ProjectExpenseStatus.DA_DUYET))
                .thenReturn(new BigDecimal("7500000"));
        when(expenseRepository.sumAmountByProjectIdAndStatus(3L, ProjectExpenseStatus.CHO_DUYET))
                .thenReturn(BigDecimal.ZERO);

        ProjectExpenseSummaryResponse summary = operationsService.getExpenseSummary(3L, null);

        assertEquals(0, new BigDecimal("10000000").compareTo(summary.budgetAmount()));
        assertEquals(0, new BigDecimal("4000000").compareTo(summary.totalMonthlyAllowance()));
        assertEquals(0, new BigDecimal("7500000").compareTo(summary.approvedExpenseTotal()));
        assertEquals(0, new BigDecimal("11500000").compareTo(summary.totalCommittedCost()));
        assertEquals(0, new BigDecimal("-1500000").compareTo(summary.remainingBudget()));
        assertTrue(summary.overBudget());
    }

    @Test
    void rejectsNonAssigneeEmployeeUpdatingTaskStatus() {
        Project project = new Project();
        project.setProjectId(4L);

        Employee other = new Employee();
        other.setEmployeeId(99L);

        ProjectTask task = new ProjectTask();
        task.setTaskId(20L);
        task.setProject(project);
        task.setAssignee(other);

        when(memberRepository.existsByProject_ProjectIdAndEmployee_EmployeeId(4L, 7L)).thenReturn(true);
        when(projectRepository.findById(4L)).thenReturn(Optional.of(project));
        when(taskRepository.findByTaskIdAndProjectId(20L, 4L)).thenReturn(Optional.of(task));

        AuthenticatedAccount actor = new AuthenticatedAccount(50L, 7L, "emp7", "EMPLOYEE");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> operationsService.updateMyTaskStatus(
                        4L, 20L, new ProjectTaskStatusUpdateRequest(ProjectTaskStatus.DANG_LAM, null), actor));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
    }

    @Test
    void rejectsExpenseRejectionWithoutReason() {
        Project project = new Project();
        project.setProjectId(5L);

        ProjectExpense expense = new ProjectExpense();
        expense.setExpenseId(30L);
        expense.setProject(project);
        expense.setStatus(ProjectExpenseStatus.CHO_DUYET);

        when(projectRepository.findById(5L)).thenReturn(Optional.of(project));
        when(expenseRepository.findByExpenseIdAndProject_ProjectId(30L, 5L)).thenReturn(Optional.of(expense));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> operationsService.rejectExpense(5L, 30L, new ProjectExpenseDecisionRequest("   "), null));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }
}
