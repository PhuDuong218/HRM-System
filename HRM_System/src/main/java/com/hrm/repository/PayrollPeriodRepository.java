package com.hrm.repository;

import com.hrm.model.PayrollPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository JPA quản lý kỳ lương ({@link PayrollPeriod}, theo tháng/chu kỳ trả lương của doanh nghiệp).
 * Kế thừa {@link JpaRepository}; {@code @Repository} đánh dấu bean tầng truy xuất dữ liệu.
 */
@Repository
public interface PayrollPeriodRepository extends JpaRepository<PayrollPeriod, Long> {

    /**
     * Chức năng: Tìm kiếm kỳ lương theo mã kỳ duy nhất (ví dụ {@code 2026-04}).
     * Đầu vào: {@code periodCode} là mã kỳ lương.
     * Xử lý & Kết quả: Truy vấn theo {@code periodCode}, trả về {@code Optional<PayrollPeriod>}.
     */
    Optional<PayrollPeriod> findByPeriodCode(String periodCode);

    /**
     * Chức năng: Kiểm tra mã kỳ lương đã tồn tại hay chưa để ngăn tạo trùng kỳ lương.
     * Đầu vào: {@code periodCode} là mã kỳ lương cần kiểm tra.
     * Xử lý & Kết quả: Trả về {@code boolean}.
     */
    boolean existsByPeriodCode(String periodCode);
}