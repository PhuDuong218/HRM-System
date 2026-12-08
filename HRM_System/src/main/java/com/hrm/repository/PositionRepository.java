package com.hrm.repository;

import com.hrm.model.Position;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository quản lý danh mục chức vụ / vị trí công việc ({@link Position}) trong doanh nghiệp.
 * Đánh dấu {@code @Repository} và kế thừa {@link JpaRepository} cho thực thể {@link Position}.
 */
@Repository
public interface PositionRepository extends JpaRepository<Position, Long> {
    
    /**
     * Chức năng: Tìm kiếm thông tin chức vụ theo mã chức vụ duy nhất.
     * Đầu vào: {@code positionCode} là mã chức vụ cần tra cứu.
     * Xử lý & Kết quả: Tự động sinh truy vấn theo tên hàm và trả về đối tượng {@link Position} (hoặc {@code null} nếu không có).
     */
    // Spring Boot sẽ tự động viết câu lệnh SQL dựa trên tên hàm này:
    // "SELECT * FROM positions WHERE position_code = ?"
    Position findByPositionCode(String positionCode);

    
    /**
     * Chức năng: Kiểm tra mã chức vụ đã tồn tại hay chưa khi tạo mới hoặc cập nhật danh mục chức vụ.
     * Đầu vào: {@code positionCode} là mã chức vụ cần kiểm tra.
     * Xử lý & Kết quả: Trả về {@code true} nếu mã chức vụ đã có trong bảng {@code positions}.
     */
    boolean existsByPositionCode(String positionCode);

    /**
     * Chức năng: Tìm kiếm và phân trang danh sách chức vụ theo từ khóa (mã/tên chức vụ) và trạng thái hoạt động.
     * Đầu vào / Annotation: {@code @Query} JPQL động kết hợp {@code @Param("keyword")}, {@code @Param("active")} (cho phép {@code null} để bỏ qua điều kiện) và {@code pageable}.
     * Xử lý & Kết quả: Lọc dữ liệu không phân biệt hoa thường và trả về {@link org.springframework.data.domain.Page} chứa các {@link Position}.
     */
    @org.springframework.data.jpa.repository.Query("""
            SELECT p FROM Position p
            WHERE (:keyword IS NULL OR LOWER(p.positionCode) LIKE :keyword OR LOWER(p.positionName) LIKE :keyword)
              AND (:active IS NULL OR p.isActive = :active)
            """)
    org.springframework.data.domain.Page<Position> search(
            @org.springframework.data.repository.query.Param("keyword") String keyword,
            @org.springframework.data.repository.query.Param("active") Boolean active,
            org.springframework.data.domain.Pageable pageable);
}
