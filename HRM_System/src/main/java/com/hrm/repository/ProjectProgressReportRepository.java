package com.hrm.repository;

import com.hrm.model.ProjectProgressReport;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectProgressReportRepository extends JpaRepository<ProjectProgressReport, Long> {

    @Query("""
            SELECT r FROM ProjectProgressReport r
            JOIN FETCH r.reporter rep
            WHERE r.project.projectId = :projectId
            ORDER BY r.reportDate DESC, r.reportId DESC
            """)
    List<ProjectProgressReport> findByProjectIdWithReporter(@Param("projectId") Long projectId);

    boolean existsByProject_ProjectId(Long projectId);
}
