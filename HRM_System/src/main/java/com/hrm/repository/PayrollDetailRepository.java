package com.hrm.repository;

import com.hrm.model.PayrollDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository JPA quản lý chi tiết bảng lương theo từng nhân viên trong một đợt lương ({@link PayrollDetail}).
 * Kế thừa {@link JpaRepository} và cung cấp các truy vấn native SQL kiểm tra điều kiện chấm công, hợp đồng lương trước khi tính toán.
 * {@code @Repository} đánh dấu bean tầng truy xuất dữ liệu.
 */
@Repository
public interface PayrollDetailRepository extends JpaRepository<PayrollDetail, Long> {
    /**
     * Chức năng: Tìm danh sách nhân viên có chấm công {@code DI_LAM} đã xác nhận trong kỳ của đợt {@code NHAP} nhưng thiếu hợp đồng/điều khoản lương cơ bản hợp lệ.
     * Đầu vào: {@code @Param("batchId")} là ID đợt lương; dùng {@code @Query(nativeQuery = true)} đối chiếu {@code attendance_records} với {@code contracts} và {@code contract_salary_terms}.
     * Xử lý & Kết quả: Trả về {@code List<Long>} chứa các {@code employee_id} thiếu cấu hình lương ({@code base_salary > 0}) tại ngày làm việc.
     */
    @org.springframework.data.jpa.repository.Query(value = """
            SELECT DISTINCT a.employee_id
            FROM dbo.payroll_batches b
            JOIN dbo.payroll_periods p ON p.period_id = b.period_id
            JOIN dbo.attendance_records a ON a.work_date BETWEEN p.period_start AND p.period_end
            WHERE b.batch_id = :batchId AND b.status = 'NHAP'
              AND a.invalidated_at IS NULL AND a.verification_status = 'DA_XAC_NHAN'
              AND a.attendance_result = 'DI_LAM'
              AND NOT EXISTS (
                  SELECT 1 FROM dbo.contracts c
                  JOIN dbo.contract_salary_terms t ON t.contract_id = c.contract_id
                  WHERE c.employee_id = a.employee_id AND c.status IN ('DA_KY', 'DA_KET_THUC')
                    AND c.start_date <= a.work_date AND (c.end_date IS NULL OR c.end_date >= a.work_date)
                    AND t.effective_from <= a.work_date AND (t.effective_to IS NULL OR t.effective_to >= a.work_date)
                    AND t.base_salary > 0
              )
            ORDER BY a.employee_id
            """, nativeQuery = true)
    List<Long> findEmployeesMissingSalary(@org.springframework.data.repository.query.Param("batchId") Long batchId);

    /**
     * Chức năng: Lấy danh sách ID nhân viên có bản ghi chấm công hợp lệ đã xác nhận ({@code DA_XAC_NHAN}, chưa bị hủy) trong kỳ lương của đợt nháp ({@code NHAP}).
     * Đầu vào: {@code @Param("batchId")} là ID đợt lương; sử dụng {@code @Query(nativeQuery = true)}.
     * Xử lý & Kết quả: Lọc các bản ghi chấm công thuộc khoảng thời gian kỳ lương, trả về {@code List<Long>}.
     */
    @org.springframework.data.jpa.repository.Query(value = """
            SELECT DISTINCT a.employee_id
            FROM dbo.payroll_batches b
            JOIN dbo.payroll_periods p ON p.period_id = b.period_id
            JOIN dbo.attendance_records a ON a.work_date BETWEEN p.period_start AND p.period_end
            WHERE b.batch_id = :batchId AND b.status = 'NHAP'
              AND a.invalidated_at IS NULL AND a.verification_status = 'DA_XAC_NHAN'
            ORDER BY a.employee_id
            """, nativeQuery = true)
    List<Long> findDraftEmployeesWithConfirmedAttendance(
            @org.springframework.data.repository.query.Param("batchId") Long batchId);

    /**
     * Chức năng: Kiểm tra đợt lương hiện tại có đang chứa dữ liệu snapshot tạm tính theo phiên bản chính sách {@code HRM-DRAFT-2026.1} hay không.
     * Đầu vào: {@code @Param("batchId")} là ID đợt lương; sử dụng {@code @Query(nativeQuery = true)}.
     * Xử lý & Kết quả: Kiểm tra tồn tại trên {@code payroll_details} nối {@code payroll_snapshots} và ép kiểu sang {@code bit}, trả về {@code boolean}.
     */
    @org.springframework.data.jpa.repository.Query(value = """
            SELECT CAST(CASE WHEN EXISTS (
                SELECT 1 FROM dbo.payroll_details d
                JOIN dbo.payroll_snapshots s ON s.payroll_detail_id = d.payroll_detail_id
                WHERE d.batch_id = :batchId AND s.policy_version = 'HRM-DRAFT-2026.1'
            ) THEN 1 ELSE 0 END AS bit)
            """, nativeQuery = true)
    boolean hasProvisionalDraft(@org.springframework.data.repository.query.Param("batchId") Long batchId);

    /**
     * Chức năng: Lấy toàn bộ danh sách chi tiết bảng lương nhân viên thuộc một đợt lương.
     * Đầu vào: {@code batchId} là ID đợt lương.
     * Xử lý & Kết quả: Truy vấn theo {@code batchId}, trả về {@code List<PayrollDetail>}.
     */
    List<PayrollDetail> findByBatchId(Long batchId);

    /**
     * Chức năng: Tìm bản ghi chi tiết bảng lương của một nhân viên cụ thể trong một đợt lương.
     * Đầu vào: {@code batchId} là ID đợt lương, {@code employeeId} là ID nhân viên.
     * Xử lý & Kết quả: Trả về {@code Optional<PayrollDetail>}.
     */
    Optional<PayrollDetail> findByBatchIdAndEmployeeId(Long batchId, Long employeeId);

    /**
     * Chức năng: Xóa toàn bộ bản ghi chi tiết lương thuộc một đợt (dùng khi tính lại hoặc hủy bảng lương nháp).
     * Đầu vào: {@code batchId} là ID đợt lương.
     * Xử lý & Kết quả: Thực thi xóa theo {@code batchId}, không trả về giá trị.
     */
    void deleteByBatchId(Long batchId);
}