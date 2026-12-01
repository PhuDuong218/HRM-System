package com.hrm.repository;

import com.hrm.enums.ProjectIssueSeverity;
import com.hrm.enums.ProjectIssueStatus;
import com.hrm.enums.ProjectIssueType;
import com.hrm.model.ProjectIssue;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectIssueRepository extends JpaRepository<ProjectIssue, Long> {

    @Query("""
            SELECT i FROM ProjectIssue i
            JOIN FETCH i.reporter rep
            LEFT JOIN FETCH i.assignee a
            WHERE i.project.projectId = :projectId
              AND (:status IS NULL OR i.status = :status)
              AND (:severity IS NULL OR i.severity = :severity)
              AND (:issueType IS NULL OR i.issueType = :issueType)
            ORDER BY
                CASE i.status
                    WHEN com.hrm.enums.ProjectIssueStatus.DA_GIAI_QUYET THEN 1
                    ELSE 0
                END ASC,
                CASE i.severity
                    WHEN com.hrm.enums.ProjectIssueSeverity.NGHIEM_TRONG THEN 0
                    WHEN com.hrm.enums.ProjectIssueSeverity.CAO THEN 1
                    WHEN com.hrm.enums.ProjectIssueSeverity.TRUNG_BINH THEN 2
                    ELSE 3
                END ASC,
                i.createdAt DESC,
                i.issueId DESC
            """)
    List<ProjectIssue> findByProjectFiltered(
            @Param("projectId") Long projectId,
            @Param("status") ProjectIssueStatus status,
            @Param("severity") ProjectIssueSeverity severity,
            @Param("issueType") ProjectIssueType issueType);

    @Query("""
            SELECT i FROM ProjectIssue i
            JOIN FETCH i.reporter rep
            LEFT JOIN FETCH i.assignee a
            WHERE i.issueId = :issueId AND i.project.projectId = :projectId
            """)
    Optional<ProjectIssue> findByIssueIdAndProjectId(
            @Param("issueId") Long issueId,
            @Param("projectId") Long projectId);

    long countByProject_ProjectIdAndSeverityAndStatusNot(
            Long projectId,
            ProjectIssueSeverity severity,
            ProjectIssueStatus status);

    boolean existsByProject_ProjectId(Long projectId);

    @Query("""
            SELECT i.project.projectId, COUNT(i)
            FROM ProjectIssue i
            WHERE i.project.projectId IN :projectIds
              AND i.status <> com.hrm.enums.ProjectIssueStatus.DA_GIAI_QUYET
            GROUP BY i.project.projectId
            """)
    List<Object[]> countOpenIssuesByProjectIds(@Param("projectIds") Collection<Long> projectIds);
}
