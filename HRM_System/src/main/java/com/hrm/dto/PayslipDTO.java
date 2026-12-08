package com.hrm.dto;

import java.time.LocalDateTime;

/**
 * DTO đại diện cho thông tin cơ bản của một phiếu lương (payslip) đã được phát hành.
 * Dùng để liệt kê danh sách phiếu lương hoặc liên kết tới bản ghi chi tiết lương và tệp đính kèm.
 */
public class PayslipDTO {
    // ID định danh của phiếu lương
    private Long payslipId;
    // ID bản ghi chi tiết lương của nhân viên trong đợt tính lương
    private Long payrollDetailId;
    // Số hiệu phiếu lương duy nhất phục vụ tra cứu/đối soát
    private String payslipNumber;
    // Thời điểm phát hành phiếu lương
    private LocalDateTime issuedAt;
    // Đường dẫn hoặc mã tham chiếu tệp phiếu lương (PDF/lưu trữ) nếu có
    private String fileReference;

    /**
     * Chức năng: Khởi tạo đối tượng PayslipDTO rỗng.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Tạo thể hiện mặc định phục vụ mapping hoặc deserialize dữ liệu.
     */
    public PayslipDTO() {}

    /**
     * Chức năng: Khởi tạo đầy đủ thông tin tóm tắt của một phiếu lương đã phát hành.
     * Đầu vào: ID phiếu lương, ID chi tiết lương, số hiệu phiếu, thời điểm phát hành và tham chiếu tệp.
     * Xử lý & Kết quả: Gán các giá trị đầu vào vào các thuộc tính tương ứng của DTO.
     */
    public PayslipDTO(Long payslipId, Long payrollDetailId, String payslipNumber, LocalDateTime issuedAt, String fileReference) {
        this.payslipId = payslipId;
        this.payrollDetailId = payrollDetailId;
        this.payslipNumber = payslipNumber;
        this.issuedAt = issuedAt;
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