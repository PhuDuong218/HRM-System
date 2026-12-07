package com.hrm.repository;

import com.hrm.model.Payslip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Repository quản lý truy vấn dữ liệu phiếu lương ({@link Payslip}) của nhân viên.
 * Đánh dấu {@code @Repository} và kế thừa {@link JpaRepository} để hỗ trợ các thao tác CRUD chuẩn với khóa chính {@code Long}.
 */
@Repository
public interface PayslipRepository extends JpaRepository<Payslip, Long> {
    /**
     * Chức năng: Tìm kiếm phiếu lương tương ứng với một chi tiết bảng lương cụ thể.
     * Đầu vào: {@code payrollDetailId} là ID của bản ghi chi tiết lương ({@code PayrollDetail}).
     * Xử lý & Kết quả: Spring Data JPA tự sinh truy vấn theo tên hàm và trả về {@link Optional} chứa {@link Payslip} nếu tồn tại.
     */
    Optional<Payslip> findByPayrollDetailId(Long payrollDetailId);
    /**
     * Chức năng: Kiểm tra xem chi tiết bảng lương đã được phát hành phiếu lương hay chưa (tránh tạo trùng).
     * Đầu vào: {@code payrollDetailId} là ID chi tiết lương cần kiểm tra.
     * Xử lý & Kết quả: Truy vấn đếm tồn tại trong DB và trả về {@code true} nếu đã có phiếu lương, ngược lại {@code false}.
     */
    boolean existsByPayrollDetailId(Long payrollDetailId);
}