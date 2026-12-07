package com.hrm.repository;

import com.hrm.enums.ProjectStatus;
import com.hrm.model.Project;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repository quản lý thông tin dự án ({@link Project}) trong phân hệ Quản lý dự án.
 * Đánh dấu {@code @Repository} và kế thừa {@link JpaRepository} hỗ trợ kiểm tra trùng mã và tìm kiếm dự án.
 */
@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {

    /**
     * Chức năng: Kiểm tra mã dự án đã tồn tại hay chưa (không phân biệt hoa thường) khi tạo dự án mới.
     * Đầu vào: {@code projectCode} là mã dự án cần kiểm tra.
     * Xử lý & Kết quả: Trả về {@code true} nếu mã dự án đã được sử dụng.
     */
    boolean existsByProjectCodeIgnoreCase(String projectCode);

    /**
     * Chức năng: Kiểm tra trùng mã dự án khi cập nhật, loại trừ chính bản ghi dự án đang chỉnh sửa.
     * Đầu vào: {@code projectCode} là mã dự án mới và {@code projectId} là ID dự án hiện tại.
     * Xử lý & Kết quả: Trả về {@code true} nếu có dự án khác đang dùng cùng mã này.
     */
    boolean existsByProjectCodeIgnoreCaseAndProjectIdNot(String projectCode, Long projectId);

    /**
     * Chức năng: Tìm kiếm danh sách dự án theo từ khóa (mã, tên hoặc mô tả dự án) và trạng thái thực hiện.
     * Đầu vào / Annotation: {@code @Query} JPQL sử dụng {@code ESCAPE '!'} cho ký tự đặc biệt trong {@code LIKE}; {@code @Param("keyword")} và {@code @Param("status")} cho phép {@code null}.
     * Xử lý & Kết quả: Ưu tiên hiển thị dự án {@code DANG_THUC_HIEN}, rồi đến {@code CHUAN_BI}, sắp xếp theo ngày bắt đầu mới nhất và trả về {@link List} {@link Project}.
     */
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
