package com.hrm.repository.projection;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Interface Projection ánh xạ thông tin phiếu lương đã phát hành của nhân viên.
 * Kết hợp dữ liệu phiếu lương với thông tin kỳ lương để phục vụ tra cứu và tải file phiếu lương.
 */
public interface EmployeePayslipView {

    /**
     * Chức năng: Lấy ID của phiếu lương.
     * Kết quả: ID phiếu lương ({@link Long}).
     */
    Long getPayslipId();

    /**
     * Chức năng: Lấy ID dòng chi tiết bảng lương gắn với phiếu lương này.
     * Kết quả: ID chi tiết bảng lương ({@link Long}).
     */
    Long getPayrollDetailId();

    /**
     * Chức năng: Lấy số hiệu phiếu lương duy nhất.
     * Kết quả: Chuỗi số phiếu lương.
     */
    String getPayslipNumber();

    /**
     * Chức năng: Lấy thời điểm phát hành phiếu lương cho nhân viên.
     * Kết quả: Ngày giờ phát hành ({@link LocalDateTime}).
     */
    LocalDateTime getIssuedAt();

    /**
     * Chức năng: Lấy đường dẫn hoặc mã tham chiếu file phiếu lương (PDF/tài liệu đính kèm).
     * Kết quả: Chuỗi tham chiếu tệp phiếu lương.
     */
    String getFileReference();

    /**
     * Chức năng: Lấy mã kỳ lương tương ứng với phiếu lương.
     * Kết quả: Mã kỳ lương.
     */
    String getPeriodCode();

    /**
     * Chức năng: Lấy ngày bắt đầu kỳ lương của phiếu lương.
     * Kết quả: Ngày bắt đầu ({@link LocalDate}).
     */
    LocalDate getPeriodStart();

    /**
     * Chức năng: Lấy ngày kết thúc kỳ lương của phiếu lương.
     * Kết quả: Ngày kết thúc ({@link LocalDate}).
     */
    LocalDate getPeriodEnd();
}
