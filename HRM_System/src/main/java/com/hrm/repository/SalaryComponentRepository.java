package com.hrm.repository;

import com.hrm.model.SalaryComponent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository thao tác với danh mục thành phần lương ({@link SalaryComponent}) như lương cơ bản, phụ cấp, thưởng, khấu trừ.
 * Annotation {@code @Repository} đánh dấu interface là tầng truy xuất dữ liệu của Spring Data JPA.
 */
@Repository
public interface SalaryComponentRepository extends JpaRepository<SalaryComponent, Long> {

    /**
     * Chức năng: Tìm kiếm thành phần lương theo mã thành phần duy nhất.
     * Đầu vào: {@code componentCode} - mã thành phần lương (ví dụ: BASE, ALLOWANCE...).
     * Kết quả: {@link Optional} chứa {@link SalaryComponent} tương ứng nếu tồn tại.
     */
    Optional<SalaryComponent> findByComponentCode(String componentCode);

    /**
     * Chức năng: Kiểm tra mã thành phần lương đã tồn tại trong hệ thống chưa.
     * Đầu vào: {@code componentCode} - mã thành phần lương cần kiểm tra trùng lặp.
     * Kết quả: {@code true} nếu mã đã được sử dụng, {@code false} nếu hợp lệ để tạo mới.
     */
    boolean existsByComponentCode(String componentCode);
}