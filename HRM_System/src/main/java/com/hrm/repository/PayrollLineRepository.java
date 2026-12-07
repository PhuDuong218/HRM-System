package com.hrm.repository;

import com.hrm.model.PayrollLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository JPA quản lý các dòng khoản thu nhập và khấu trừ chi tiết ({@link PayrollLine}) thuộc từng chi tiết lương nhân viên.
 * Kế thừa {@link JpaRepository}; {@code @Repository} đánh dấu bean tầng truy xuất dữ liệu.
 */
@Repository
public interface PayrollLineRepository extends JpaRepository<PayrollLine, Long> {
    /**
     * Chức năng: Lấy danh sách các dòng cấu phần lương của một chi tiết lương nhân viên, sắp xếp theo thứ tự dòng tăng dần.
     * Đầu vào: {@code payrollDetailId} là ID bản ghi {@link com.hrm.model.PayrollDetail}.
     * Xử lý & Kết quả: Truy vấn sắp xếp theo {@code lineNo} tăng dần, trả về {@code List<PayrollLine>}.
     */
    List<PayrollLine> findByPayrollDetailIdOrderByLineNoAsc(Long payrollDetailId);

    /**
     * Chức năng: Lấy hàng loạt các dòng cấu phần lương cho nhiều chi tiết lương cùng lúc (tránh truy vấn lặp theo từng nhân viên).
     * Đầu vào: {@code payrollDetailIds} là tập hợp ID chi tiết lương.
     * Xử lý & Kết quả: Truy vấn với điều kiện {@code IN}, sắp xếp theo {@code payrollDetailId} và {@code lineNo} tăng dần, trả về {@code List<PayrollLine>}.
     */
    List<PayrollLine> findByPayrollDetailIdInOrderByPayrollDetailIdAscLineNoAsc(java.util.Collection<Long> payrollDetailIds);

    /**
     * Chức năng: Xóa hàng loạt các dòng lương thuộc danh sách {@code payrollDetailIds} khi tính lại bảng lương nháp.
     * Đầu vào: {@code payrollDetailIds} là danh sách ID chi tiết lương cần xóa dòng.
     * Xử lý & Kết quả: Xóa toàn bộ bản ghi khớp danh sách, không trả về giá trị.
     */
    void deleteByPayrollDetailIdIn(List<Long> payrollDetailIds);
}