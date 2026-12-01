package com.hrm.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.hrm.dto.ProjectDTOs.MyProjectResponse;
import com.hrm.dto.ProjectDTOs.ProjectMemberEndRequest;
import com.hrm.dto.ProjectDTOs.ProjectMemberRequest;
import com.hrm.enums.EmploymentStatus;
import com.hrm.enums.ProjectMemberRole;
import com.hrm.enums.ProjectStatus;
import com.hrm.exception.BusinessException;
import com.hrm.model.Employee;
import com.hrm.model.Project;
import com.hrm.model.ProjectMember;
import com.hrm.repository.EmployeeRepository;
import com.hrm.repository.ProjectMemberRepository;
import com.hrm.repository.ProjectRepository;
import com.hrm.security.AuthenticatedAccount;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ProjectServiceTest {

    private ProjectRepository projectRepository;
    private ProjectMemberRepository memberRepository;
    private EmployeeRepository employeeRepository;
    private ProjectService projectService;

    @BeforeEach
    void setUp() {
        projectRepository = mock(ProjectRepository.class);
        memberRepository = mock(ProjectMemberRepository.class);
        employeeRepository = mock(EmployeeRepository.class);
        projectService = new ProjectService(projectRepository, memberRepository, employeeRepository, null);
    }

    @Test
    void rejectsDuplicateActiveMemberInSameProject() {
        Project p = new Project();
        p.setProjectId(1L);
        p.setProjectCode("DA-01");
        p.setProjectName("Dự án 01");
        p.setStatus(ProjectStatus.DANG_THUC_HIEN);

        Employee e = new Employee();
        e.setEmployeeId(20L);
        e.setFullName("Nguyễn Văn A");
        e.setEmploymentStatus(EmploymentStatus.DANG_LAM);

        when(projectRepository.findById(1L)).thenReturn(Optional.of(p));
        when(employeeRepository.findById(20L)).thenReturn(Optional.of(e));
        when(memberRepository.existsByProject_ProjectIdAndEmployee_EmployeeIdAndLeftDateIsNull(1L, 20L))
                .thenReturn(true);

        ProjectMemberRequest req = new ProjectMemberRequest(
                20L, ProjectMemberRole.THANH_VIEN, new BigDecimal("1500000"), LocalDate.of(2026, 1, 10), null);

        BusinessException ex = assertThrows(BusinessException.class, () -> projectService.addMember(1L, req));
        assertEquals(HttpStatus.CONFLICT, ex.getStatus());
    }

    @Test
    void rejectsLeaveDateBeforeJoinedDate() {
        Project p = new Project();
        p.setProjectId(1L);

        ProjectMember pm = new ProjectMember();
        pm.setProjectMemberId(5L);
        pm.setProject(p);
        pm.setJoinedDate(LocalDate.of(2026, 3, 15));

        when(memberRepository.findByProjectMemberIdAndProject_ProjectId(5L, 1L)).thenReturn(Optional.of(pm));

        ProjectMemberEndRequest req = new ProjectMemberEndRequest(LocalDate.of(2026, 3, 1), "Rời dự án");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> projectService.endMemberParticipation(1L, 5L, req));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void getMyProjectsUsesJwtActorEmployeeIdAndReturnsTeammates() {
        Project p = new Project();
        p.setProjectId(10L);
        p.setProjectCode("DA-ERP");
        p.setProjectName("Nâng cấp ERP");
        p.setStartDate(LocalDate.of(2026, 1, 1));
        p.setStatus(ProjectStatus.DANG_THUC_HIEN);

        Employee me = new Employee();
        me.setEmployeeId(7L);
        me.setEmployeeCode("NV007");
        me.setFullName("Trần Thị B");

        Employee teammate = new Employee();
        teammate.setEmployeeId(8L);
        teammate.setEmployeeCode("NV008");
        teammate.setFullName("Lê Văn C");

        ProjectMember myRow = new ProjectMember();
        myRow.setProjectMemberId(100L);
        myRow.setProject(p);
        myRow.setEmployee(me);
        myRow.setProjectRole(ProjectMemberRole.TRUONG_DU_AN);
        myRow.setJoinedDate(LocalDate.of(2026, 1, 5));
        myRow.setProjectAllowance(new BigDecimal("3000000"));

        ProjectMember peerRow = new ProjectMember();
        peerRow.setProjectMemberId(101L);
        peerRow.setProject(p);
        peerRow.setEmployee(teammate);
        peerRow.setProjectRole(ProjectMemberRole.THANH_VIEN);
        peerRow.setJoinedDate(LocalDate.of(2026, 1, 6));
        peerRow.setProjectAllowance(new BigDecimal("1200000"));

        when(memberRepository.findAllByEmployeeIdWithProject(7L)).thenReturn(List.of(myRow));
        when(memberRepository.findAllByProjectIdsWithEmployee(any())).thenReturn(List.of(myRow, peerRow));

        AuthenticatedAccount actor = new AuthenticatedAccount(99L, 7L, "tranthib", "EMPLOYEE");
        List<MyProjectResponse> result = projectService.getMyProjects(actor);

        assertEquals(1, result.size());
        MyProjectResponse item = result.get(0);
        assertEquals("DA-ERP", item.projectCode());
        assertEquals(ProjectMemberRole.TRUONG_DU_AN, item.projectRole());
        assertEquals(0, new BigDecimal("3000000").compareTo(item.monthlyAllowance()));
        assertEquals(2, item.teammates().size());
        assertEquals(2, item.activeTeammateCount());
        verify(memberRepository).findAllByEmployeeIdWithProject(7L);
    }
}
