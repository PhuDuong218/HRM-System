package com.hrm.repository;

import com.hrm.enums.ProjectStatus;
import com.hrm.model.Project;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {

    boolean existsByProjectCodeIgnoreCase(String projectCode);

    boolean existsByProjectCodeIgnoreCaseAndProjectIdNot(String projectCode, Long projectId);

    @Query("""
            SELECT p FROM Project p
            WHERE (:status IS NULL OR p.status = :status)
              AND (
                  :keyword IS NULL
                  OR LOWER(p.projectCode) LIKE :keyword ESCAPE '!'
                  OR LOWER(p.projectName) LIKE :keyword ESCAPE '!'
                  OR LOWER(COALESCE(p.description, '')) LIKE :keyword ESCAPE '!'
              )
            ORDER BY
                CASE p.status
                    WHEN com.hrm.enums.ProjectStatus.DANG_THUC_HIEN THEN 0
                    WHEN com.hrm.enums.ProjectStatus.CHUAN_BI THEN 1
                    ELSE 2
                END ASC,
                p.startDate DESC,
                p.projectId DESC
            """)
    List<Project> searchProjects(
            @Param("keyword") String keyword,
            @Param("status") ProjectStatus status);
}
