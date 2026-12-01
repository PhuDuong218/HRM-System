package com.hrm.repository;

import com.hrm.enums.ProjectPriority;
import com.hrm.enums.ProjectTaskStatus;
import com.hrm.model.ProjectTask;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectTaskRepository extends JpaRepository<ProjectTask, Long> {

    @Query("""
            SELECT t FROM ProjectTask t
            LEFT JOIN FETCH t.assignee a
            WHERE t.project.projectId = :projectId
              AND (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:assigneeId IS NULL OR a.employeeId = :assigneeId)
            ORDER BY
                CASE t.status
                    WHEN com.hrm.enums.ProjectTaskStatus.HOAN_THANH THEN 1
                    ELSE 0
                END ASC,
                CASE WHEN t.dueDate IS NULL THEN 1 ELSE 0 END ASC,
                t.dueDate ASC,
                t.taskId DESC
            """)
    List<ProjectTask> findByProjectFiltered(
            @Param("projectId") Long projectId,
            @Param("status") ProjectTaskStatus status,
            @Param("priority") ProjectPriority priority,
            @Param("assigneeId") Long assigneeId);

    @Query("""
            SELECT t FROM ProjectTask t
            LEFT JOIN FETCH t.assignee a
            WHERE t.project.projectId = :projectId
              AND a.employeeId = :assigneeId
            ORDER BY
                CASE t.status
                    WHEN com.hrm.enums.ProjectTaskStatus.HOAN_THANH THEN 1
                    ELSE 0
                END ASC,
                CASE WHEN t.dueDate IS NULL THEN 1 ELSE 0 END ASC,
                t.dueDate ASC,
                t.taskId DESC
            """)
    List<ProjectTask> findByProjectAndAssignee(
            @Param("projectId") Long projectId,
            @Param("assigneeId") Long assigneeId);

    @Query("""
            SELECT t FROM ProjectTask t
            LEFT JOIN FETCH t.assignee a
            WHERE t.taskId = :taskId AND t.project.projectId = :projectId
            """)
    Optional<ProjectTask> findByTaskIdAndProjectId(
            @Param("taskId") Long taskId,
            @Param("projectId") Long projectId);

    long countByProject_ProjectId(Long projectId);

    long countByProject_ProjectIdAndStatus(Long projectId, ProjectTaskStatus status);

    long countByProject_ProjectIdAndStatusNot(Long projectId, ProjectTaskStatus status);

    boolean existsByProject_ProjectId(Long projectId);

    @Query("""
            SELECT t.project.projectId, COUNT(t),
                   SUM(CASE WHEN t.status = com.hrm.enums.ProjectTaskStatus.HOAN_THANH THEN 1 ELSE 0 END)
            FROM ProjectTask t
            WHERE t.project.projectId IN :projectIds
            GROUP BY t.project.projectId
            """)
    List<Object[]> summarizeCountsByProjectIds(@Param("projectIds") Collection<Long> projectIds);

    @Query("""
            SELECT t.project.projectId, COUNT(t),
                   SUM(CASE WHEN t.status <> com.hrm.enums.ProjectTaskStatus.HOAN_THANH THEN 1 ELSE 0 END)
            FROM ProjectTask t
            WHERE t.project.projectId IN :projectIds
              AND t.assignee.employeeId = :employeeId
            GROUP BY t.project.projectId
            """)
    List<Object[]> summarizeMyTaskCounts(
            @Param("projectIds") Collection<Long> projectIds,
            @Param("employeeId") Long employeeId);
}
