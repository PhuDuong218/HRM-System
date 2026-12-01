package com.hrm.repository;

import com.hrm.enums.ProjectExpenseStatus;
import com.hrm.model.ProjectExpense;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectExpenseRepository extends JpaRepository<ProjectExpense, Long> {

    @Query("""
            SELECT e FROM ProjectExpense e
            WHERE e.project.projectId = :projectId
              AND (:status IS NULL OR e.status = :status)
            ORDER BY e.expenseDate DESC, e.expenseId DESC
            """)
    List<ProjectExpense> findByProjectFiltered(
            @Param("projectId") Long projectId,
            @Param("status") ProjectExpenseStatus status);

    Optional<ProjectExpense> findByExpenseIdAndProject_ProjectId(Long expenseId, Long projectId);

    boolean existsByProject_ProjectId(Long projectId);

    @Query("""
            SELECT COALESCE(SUM(e.amount), 0)
            FROM ProjectExpense e
            WHERE e.project.projectId = :projectId
              AND e.status = :status
            """)
    BigDecimal sumAmountByProjectIdAndStatus(
            @Param("projectId") Long projectId,
            @Param("status") ProjectExpenseStatus status);

    @Query("""
            SELECT e.project.projectId, COALESCE(SUM(e.amount), 0)
            FROM ProjectExpense e
            WHERE e.project.projectId IN :projectIds
              AND e.status = com.hrm.enums.ProjectExpenseStatus.DA_DUYET
            GROUP BY e.project.projectId
            """)
    List<Object[]> sumApprovedByProjectIds(@Param("projectIds") Collection<Long> projectIds);
}
