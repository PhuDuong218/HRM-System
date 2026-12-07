
package com.hrm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Entity ánh xạ bảng {@code payroll_details}, đại diện cho hồ sơ tính lương của một nhân viên trong một đợt chạy lương ({@code batch}).
 * {@code @Table} thiết lập {@code @UniqueConstraint} trên cặp {@code (batch_id, employee_id)} để mỗi nhân viên chỉ có một bản ghi chi tiết trong một đợt lương.
 */
@Entity
@Table(name = "payroll_details", uniqueConstraints = {
        @UniqueConstraint(name = "UQ_payroll_details_batch_employee", columnNames = { "batch_id", "employee_id" })
})
public class PayrollDetail extends BaseEntity {

    /** Khóa chính định danh bản ghi chi tiết lương của nhân viên, tự tăng theo chiến lược {@code IDENTITY}. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payroll_detail_id")
    private Long payrollDetailId;

    /** ID đợt tính lương ({@code payroll_batches}) chứa bản ghi này (bắt buộc). */
    @Column(name = "batch_id", nullable = false)
    private Long batchId;

    /** ID nhân viên được tính lương trong đợt (bắt buộc). */
    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    /** Constructor mặc định không tham số phục vụ JPA khởi tạo entity. */
    public PayrollDetail() {
    }

    /**
     * Khởi tạo bản ghi chi tiết lương gắn với một đợt tính lương và nhân viên cụ thể.
     *
     * @param batchId ID đợt tính lương
     * @param employeeId ID nhân viên
     */
    public PayrollDetail(Long batchId, Long employeeId) {
        this.batchId = batchId;
        this.employeeId = employeeId;
    }

    public Long getPayrollDetailId() {
        return payrollDetailId;
    }

    public void setPayrollDetailId(Long payrollDetailId) {
        this.payrollDetailId = payrollDetailId;
    }

    public Long getBatchId() {
        return batchId;
    }

    public void setBatchId(Long batchId) {
        this.batchId = batchId;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }
}
