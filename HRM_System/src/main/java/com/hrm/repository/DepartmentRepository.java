package com.hrm.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.hrm.model.Department;

/**
 * Repository ({@link Repository}) thao tác với bảng phòng ban ({@link Department}),
 * hỗ trợ kiểm tra trùng mã và tìm kiếm phân trang toàn bộ hoặc theo phạm vi quyền.
 */
@Repository
public interface DepartmentRepository extends JpaRepository<Department, Long> {
    /**
     * Chức năng: Kiểm tra mã phòng ban đã tồn tại trong hệ thống hay chưa.
     * Đầu vào: {@code departmentCode} - mã phòng ban.
     * Kết quả: {@code true} nếu mã phòng ban đã tồn tại.
     */
    boolean existsByDepartmentCode(String departmentCode);

    /**
     * Chức năng: Tìm kiếm phân trang danh sách phòng ban trên toàn hệ thống.
     * Đầu vào: {@code @Query} JPQL lọc theo từ khóa {@code keyword} (mã hoặc tên phòng ban), trạng thái {@code active} và {@code pageable}.
     * Kết quả: Trang {@link org.springframework.data.domain.Page} chứa các phòng ban phù hợp.
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT d FROM Department d
            WHERE (:keyword IS NULL OR LOWER(d.departmentCode) LIKE :keyword OR LOWER(d.departmentName) LIKE :keyword)
              AND (:active IS NULL OR d.isActive = :active)
            """)
    org.springframework.data.domain.Page<Department> search(
            @org.springframework.data.repository.query.Param("keyword") String keyword,
            @org.springframework.data.repository.query.Param("active") Boolean active,
            org.springframework.data.domain.Pageable pageable);

    /**
     * Chức năng: Tìm kiếm phân trang phòng ban trong phạm vi các ID phòng ban được phép truy cập.
     * Đầu vào: {@code @Query} bổ sung điều kiện {@code d.departmentId IN :scopeIds} cùng bộ lọc {@code keyword}, {@code active} và {@code pageable}.
     * Kết quả: Trang {@link org.springframework.data.domain.Page} các phòng ban thuộc phạm vi quyền.
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT d FROM Department d
            WHERE d.departmentId IN :scopeIds AND (:keyword IS NULL OR LOWER(d.departmentCode) LIKE :keyword OR LOWER(d.departmentName) LIKE :keyword)
              AND (:active IS NULL OR d.isActive = :active)
            """)
    org.springframework.data.domain.Page<Department> searchScoped(
            @org.springframework.data.repository.query.Param("keyword") String keyword,
            @org.springframework.data.repository.query.Param("active") Boolean active,
            @org.springframework.data.repository.query.Param("scopeIds") java.util.Collection<Long> scopeIds, org.springframework.data.domain.Pageable pageable);
}
