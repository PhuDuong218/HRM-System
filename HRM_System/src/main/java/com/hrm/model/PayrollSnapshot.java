package com.hrm.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Entity ánh xạ bảng {@code payroll_snapshots}, lưu ảnh chụp (snapshot) dữ liệu đầu vào tại thời điểm tính lương của từng nhân viên.
 * Giúp kiểm toán (audit) và tái dựng lại nguyên nhân ra số liệu lương ngay cả khi hợp đồng, công hay chính sách lương về sau thay đổi.
 */
@Entity
@Table(name = "payroll_snapshots")
public class PayrollSnapshot extends BaseEntity {

    /** Khóa chính dùng chung trực tiếp với {@code payroll_detail_id} của bảng {@code payroll_details} (quan hệ 1-1). */
    @Id
    @Column(name = "payroll_detail_id")
    private Long payrollDetailId; // Dùng chung ID với payroll_details

    /** Phiên bản cấu trúc JSON snapshot để hỗ trợ đọc tương thích khi nâng cấp hệ thống (mặc định {@code 1}). */
    @Column(name = "schema_version", nullable = false)
    private Integer schemaVersion = 1;

    /** Phiên bản chính sách/công thức tính lương áp dụng tại thời điểm chụp dữ liệu (mặc định {@code "2026.1"}). */
    @Column(name = "policy_version", nullable = false, length = 100)
    private String policyVersion = "2026.1";

    /** Chuỗi JSON lưu toàn bộ dữ liệu đầu vào (công, phép, OT, hợp đồng...) nhờ {@code @Lob} với kiểu {@code NVARCHAR(MAX)}. */
    @Lob
    @Column(name = "input_snapshot_json", nullable = false, columnDefinition = "NVARCHAR(MAX)")
    private String inputSnapshotJson;

    /** Thời điểm chụp dữ liệu đầu vào để tính lương (mặc định thời gian hiện tại). */
    @Column(name = "captured_at", nullable = false)
    private LocalDateTime capturedAt = LocalDateTime.now();

    /** Constructor mặc định phục vụ JPA khởi tạo entity. */
    public PayrollSnapshot() {}

    public Long getPayrollDetailId() { return payrollDetailId; }
    public void setPayrollDetailId(Long payrollDetailId) { this.payrollDetailId = payrollDetailId; }

    public Integer getSchemaVersion() { return schemaVersion; }
    public void setSchemaVersion(Integer schemaVersion) { this.schemaVersion = schemaVersion; }

    public String getPolicyVersion() { return policyVersion; }
    public void setPolicyVersion(String policyVersion) { this.policyVersion = policyVersion; }

    public String getInputSnapshotJson() { return inputSnapshotJson; }
    public void setInputSnapshotJson(String inputSnapshotJson) { this.inputSnapshotJson = inputSnapshotJson; }

    public LocalDateTime getCapturedAt() { return capturedAt; }
    public void setCapturedAt(LocalDateTime capturedAt) { this.capturedAt = capturedAt; }
}