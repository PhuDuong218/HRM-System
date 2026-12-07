package com.hrm.dto;

import java.time.LocalDate;

/**
 * DTO biểu diễn thông tin một kỳ lương (thường tương ứng với một tháng trả lương).
 * Dùng để truyền tải dữ liệu kỳ lương giữa tầng Service, Controller và giao diện quản lý lương.
 */
public class PayrollPeriodDTO {
    // ID định danh duy nhất của kỳ lương
    private Long periodId;
    // Mã kỳ lương hiển thị nghiệp vụ (ví dụ: 2026-03)
    private String periodCode;
    // Ngày bắt đầu và ngày kết thúc của kỳ tính lương
    private LocalDate periodStart;
    private LocalDate periodEnd;

    /**
     * Chức năng: Khởi tạo đối tượng PayrollPeriodDTO rỗng.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Tạo thể hiện mặc định phục vụ binding/mapping dữ liệu.
     */
    public PayrollPeriodDTO() {}

    /**
     * Chức năng: Khởi tạo đầy đủ thông tin một kỳ lương để trả về cho client.
     * Đầu vào: ID kỳ lương, mã kỳ, ngày bắt đầu và ngày kết thúc kỳ.
     * Xử lý & Kết quả: Gán các giá trị đầu vào vào các thuộc tính tương ứng của DTO.
     */
    public PayrollPeriodDTO(Long periodId, String periodCode, LocalDate periodStart, LocalDate periodEnd) {
        this.periodId = periodId;
        this.periodCode = periodCode;
        this.periodStart = periodStart;
        this.periodEnd = periodEnd;
    }

    public Long getPeriodId() { return periodId; }
    public void setPeriodId(Long periodId) { this.periodId = periodId; }

    public String getPeriodCode() { return periodCode; }
    public void setPeriodCode(String periodCode) { this.periodCode = periodCode; }

    public LocalDate getPeriodStart() { return periodStart; }
    public void setPeriodStart(LocalDate periodStart) { this.periodStart = periodStart; }

    public LocalDate getPeriodEnd() { return periodEnd; }
    public void setPeriodEnd(LocalDate periodEnd) { this.periodEnd = periodEnd; }
}