package com.hrm.repository;

import com.hrm.model.ProjectMember;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectMemberRepository extends JpaRepository<ProjectMember, Long> {

    @Query("""
            SELECT pm FROM ProjectMember pm
            JOIN FETCH pm.employee e
            WHERE pm.project.projectId = :projectId
              AND (:activeOnly = FALSE OR pm.leftDate IS NULL)
            ORDER BY
                CASE WHEN pm.leftDate IS NULL THEN 0 ELSE 1 END ASC,
                CASE pm.projectRole
                    WHEN com.hrm.enums.ProjectMemberRole.TRUONG_DU_AN THEN 0
                    ELSE 1
                END ASC,
                pm.joinedDate DESC,
                pm.projectMemberId DESC
            """)
    List<ProjectMember> findMembersByProjectId(
            @Param("projectId") Long projectId,
            @Param("activeOnly") boolean activeOnly);

    @Query("""
            SELECT pm FROM ProjectMember pm
            JOIN FETCH pm.employee e
            WHERE pm.project.projectId IN :projectIds
            ORDER BY
                CASE WHEN pm.leftDate IS NULL THEN 0 ELSE 1 END ASC,
                CASE pm.projectRole
                    WHEN com.hrm.enums.ProjectMemberRole.TRUONG_DU_AN THEN 0
                    ELSE 1
                END ASC,
                pm.joinedDate ASC,
                pm.projectMemberId ASC
            """)
    List<ProjectMember> findAllByProjectIdsWithEmployee(@Param("projectIds") Collection<Long> projectIds);

    @Query("""
            SELECT pm FROM ProjectMember pm
            JOIN FETCH pm.project p
            JOIN FETCH pm.employee e
            WHERE pm.employee.employeeId = :employeeId
            ORDER BY
                CASE WHEN pm.leftDate IS NULL THEN 0 ELSE 1 END ASC,
                CASE p.status
                    WHEN com.hrm.enums.ProjectStatus.DANG_THUC_HIEN THEN 0
                    WHEN com.hrm.enums.ProjectStatus.CHUAN_BI THEN 1
                    ELSE 2
                END ASC,
                pm.joinedDate DESC,
                pm.projectMemberId DESC
            """)
    List<ProjectMember> findAllByEmployeeIdWithProject(@Param("employeeId") Long employeeId);

    boolean existsByProject_ProjectIdAndEmployee_EmployeeIdAndLeftDateIsNull(Long projectId, Long employeeId);

    boolean existsByProject_ProjectIdAndEmployee_EmployeeId(Long projectId, Long employeeId);

    boolean existsByProject_ProjectId(Long projectId);

    Optional<ProjectMember> findByProjectMemberIdAndProject_ProjectId(Long projectMemberId, Long projectId);

    @Query("""
            SELECT pm FROM ProjectMember pm
            JOIN FETCH pm.project p
            WHERE pm.leftDate IS NULL
              AND pm.project.projectId IN :projectIds
            """)
    List<ProjectMember> findActiveByProjectIds(@Param("projectIds") Collection<Long> projectIds);

    @Query("""
            SELECT pm FROM ProjectMember pm
            JOIN FETCH pm.project p
            WHERE pm.joinedDate <= :periodEnd
              AND (pm.leftDate IS NULL OR pm.leftDate >= :periodStart)
              AND pm.projectAllowance > 0
            ORDER BY pm.employee.employeeId ASC, p.projectCode ASC, pm.projectMemberId ASC
            """)
    List<ProjectMember> findActiveAllowancesForPeriod(
            @Param("periodStart") LocalDate periodStart,
            @Param("periodEnd") LocalDate periodEnd);
}
