package com.hrm.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Entity ánh xạ bảng {@code payslips}, đại diện cho phiếu lương chính thức được phát hành cho nhân viên sau khi chốt đợt lương.
 * Kế thừa {@link BaseEntity}; {@code @Entity} và {@code @Table} quản lý số phiếu lương duy nhất, thời điểm phát hành và đường dẫn tệp đính kèm.
 */
@Entity
@Table(name = "payslips")
public class Payslip extends BaseEntity {

    /** Khóa chính định danh phiếu lương, tự tăng theo chiến lược {@code IDENTITY}. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payslip_id")
    private Long payslipId;

    /** ID chi tiết lương ({@code payroll_details}) gắn 1-1 duy nhất ({@code unique = true}) với phiếu lương này. */
    @Column(name = "payroll_detail_id", unique = true, nullable = false)
    private Long payrollDetailId;

    /** Số hiệu phiếu lương duy nhất ({@code unique = true}) dùng để tra cứu và in ấn cho nhân viên. */
    @Column(name = "payslip_number", unique = true, nullable = false, length = 50)
    private String payslipNumber;

    /** Thời điểm phát hành phiếu lương chính thức (mặc định lấy thời gian hiện tại). */
    @Column(name = "issued_at", nullable = false)
    private LocalDateTime issuedAt = LocalDateTime.now();

    /** Đường dẫn hoặc tham chiếu tệp phiếu lương (PDF/tài liệu lưu trữ) nếu hệ thống có xuất file. */
    @Column(name = "file_reference", length = 1000)
    private String fileReference;

    /** Constructor mặc định phục vụ JPA khởi tạo entity. */
    public Payslip() {}

    /**
     * Khởi tạo phiếu lương mới gắn với một bản ghi chi tiết lương đã tính.
     *
     * @param payrollDetailId ID chi tiết lương của nhân viên
     * @param payslipNumber số hiệu phiếu lương duy nhất
     * @param issuedAt thời điểm phát hành (mặc định thời gian hiện tại nếu truyền {@code null})
     * @param fileReference đường dẫn hoặc mã tham chiếu tệp phiếu lương (nếu có)
     */
    public Payslip(Long payrollDetailId, String payslipNumber, LocalDateTime issuedAt, String fileReference) {
        this.payrollDetailId = payrollDetailId;
        this.payslipNumber = payslipNumber;
        // Gán thời điểm hiện tại nếu ngày phát hành chưa được truyền vào
        this.issuedAt = issuedAt != null ? issuedAt : LocalDateTime.now();
        this.fileReference = fileReference;
    }

    public Long getPayslipId() { return payslipId; }
    public void setPayslipId(Long payslipId) { this.payslipId = payslipId; }
    public Long getPayrollDetailId() { return payrollDetailId; }
    public void setPayrollDetailId(Long payrollDetailId) { this.payrollDetailId = payrollDetailId; }
    public String getPayslipNumber() { return payslipNumber; }
    public void setPayslipNumber(String payslipNumber) { this.payslipNumber = payslipNumber; }
    public LocalDateTime getIssuedAt() { return issuedAt; }
    public void setIssuedAt(LocalDateTime issuedAt) { this.issuedAt = issuedAt; }
    public String getFileReference() { return fileReference; }
    public void setFileReference(String fileReference) { this.fileReference = fileReference; }
}