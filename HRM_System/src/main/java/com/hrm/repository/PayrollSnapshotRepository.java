package com.hrm.repository;

import com.hrm.model.PayrollSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Repository JPA quản lý ảnh chụp nhanh thông số và chính sách tính lương ({@link PayrollSnapshot}) tại thời điểm chạy bảng lương.
 * Kế thừa {@link JpaRepository}; {@code @Repository} đánh dấu bean tầng truy xuất dữ liệu.
 */
@Repository
public interface PayrollSnapshotRepository extends JpaRepository<PayrollSnapshot, Long> {
    /**
     * Chức năng: Xóa hàng loạt các bản ghi snapshot thuộc danh sách {@code payrollDetailIds} khi tính lại hoặc làm mới bảng lương nháp.
     * Đầu vào: {@code payrollDetailIds} là danh sách ID chi tiết lương cần xóa snapshot.
     * Xử lý & Kết quả: Xóa toàn bộ bản ghi khớp danh sách, không trả về giá trị.
     */
    void deleteByPayrollDetailIdIn(List<Long> payrollDetailIds);
}