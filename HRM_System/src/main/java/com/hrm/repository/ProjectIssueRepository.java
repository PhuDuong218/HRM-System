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

/**
 * Repository quản lý các vấn đề / sự cố phát sinh trong dự án ({@link ProjectIssue}).
 * Đánh dấu {@code @Repository} và kế thừa {@link JpaRepository} hỗ trợ lọc, đếm và theo dõi xử lý sự cố dự án.
 */
@Repository
public interface ProjectIssueRepository extends JpaRepository<ProjectIssue, Long> {

    /**
     * Chức năng: Truy vấn danh sách sự cố của một dự án theo bộ lọc trạng thái, mức độ nghiêm trọng và loại sự cố.
     * Đầu vào / Annotation: {@code @Query} dùng {@code JOIN FETCH} tải sẵn người báo cáo ({@code reporter}) và người xử lý ({@code assignee}); các {@code @Param} lọc cho phép {@code null}.
     * Xử lý & Kết quả: Ưu tiên sắp xếp sự cố chưa giải quyết trước, sau đó theo độ nghiêm trọng giảm dần và mới nhất, trả về {@link List} {@link ProjectIssue}.
     */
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

    /**
     * Chức năng: Lấy chi tiết một sự cố cụ thể thuộc đúng dự án chỉ định, kèm thông tin người báo cáo và người phụ trách.
     * Đầu vào / Annotation: {@code @Query} với {@code JOIN FETCH}; {@code @Param("issueId")} và {@code @Param("projectId")}.
     * Xử lý & Kết quả: Trả về {@link Optional} chứa {@link ProjectIssue} nếu tìm thấy trong phạm vi dự án.
     */
    @Query("""
            SELECT i FROM ProjectIssue i
            JOIN FETCH i.reporter rep
            LEFT JOIN FETCH i.assignee a
            WHERE i.issueId = :issueId AND i.project.projectId = :projectId
            """)
    Optional<ProjectIssue> findByIssueIdAndProjectId(
            @Param("issueId") Long issueId,
            @Param("projectId") Long projectId);

    /**
     * Chức năng: Đếm số sự cố của dự án có mức độ nghiêm trọng chỉ định nhưng chưa ở trạng thái kết thúc/đã giải quyết.
     * Đầu vào: {@code projectId} là ID dự án, {@code severity} là mức độ nghiêm trọng, {@code status} là trạng thái cần loại trừ.
     * Xử lý & Kết quả: Trả về số lượng bản ghi khớp điều kiện kiểu {@code long}.
     */
    long countByProject_ProjectIdAndSeverityAndStatusNot(
            Long projectId,
            ProjectIssueSeverity severity,
            ProjectIssueStatus status);

    /**
     * Chức năng: Kiểm tra dự án đã từng ghi nhận sự cố nào chưa (phục vụ kiểm tra ràng buộc xóa dự án).
     * Đầu vào: {@code projectId} là ID dự án cần kiểm tra.
     * Xử lý & Kết quả: Trả về {@code true} nếu có ít nhất một sự cố thuộc dự án.
     */
    boolean existsByProject_ProjectId(Long projectId);

    /**
     * Chức năng: Đếm số lượng sự cố đang mở (chưa ở trạng thái {@code DA_GIAI_QUYET}) theo nhóm cho nhiều dự án cùng lúc.
     * Đầu vào / Annotation: {@code @Query} sử dụng {@code GROUP BY}; {@code @Param("projectIds")} là tập hợp ID dự án.
     * Xử lý & Kết quả: Trả về {@link List} mảng {@code Object[]} gồm {@code [projectId, count]} để gắn vào màn hình tổng quan dự án.
     */
    @Query("""
            SELECT i.project.projectId, COUNT(i)
            FROM ProjectIssue i
            WHERE i.project.projectId IN :projectIds
              AND i.status <> com.hrm.enums.ProjectIssueStatus.DA_GIAI_QUYET
            GROUP BY i.project.projectId
            """)
    List<Object[]> countOpenIssuesByProjectIds(@Param("projectIds") Collection<Long> projectIds);
}
