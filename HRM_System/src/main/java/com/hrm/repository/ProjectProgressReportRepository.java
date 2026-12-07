package com.hrm.repository;

import com.hrm.model.ProjectProgressReport;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repository quản lý các báo cáo tiến độ định kỳ của dự án ({@link ProjectProgressReport}).
 * Đánh dấu {@code @Repository} và kế thừa {@link JpaRepository} cho thực thể báo cáo tiến độ.
 */
@Repository
public interface ProjectProgressReportRepository extends JpaRepository<ProjectProgressReport, Long> {

    /**
     * Chức năng: Lấy danh sách báo cáo tiến độ của một dự án kèm thông tin người lập báo cáo.
     * Đầu vào / Annotation: {@code @Query} dùng {@code JOIN FETCH r.reporter} để tránh truy vấn N+1; {@code @Param("projectId")} là ID dự án.
     * Xử lý & Kết quả: Sắp xếp giảm dần theo ngày báo cáo và ID báo cáo, trả về {@link List} {@link ProjectProgressReport}.
     */
    @Query("""
            SELECT r FROM ProjectProgressReport r
            JOIN FETCH r.reporter rep
            WHERE r.project.projectId = :projectId
            ORDER BY r.reportDate DESC, r.reportId DESC
            """)
    List<ProjectProgressReport> findByProjectIdWithReporter(@Param("projectId") Long projectId);

    /**
     * Chức năng: Kiểm tra dự án đã có báo cáo tiến độ nào hay chưa (phục vụ kiểm tra ràng buộc xóa dự án).
     * Đầu vào: {@code projectId} là ID dự án cần kiểm tra.
     * Xử lý & Kết quả: Trả về {@code true} nếu đã tồn tại ít nhất một báo cáo tiến độ cho dự án này.
     */
    boolean existsByProject_ProjectId(Long projectId);
}
