package com.hrm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * DTO nhận dữ liệu đầu vào từ client khi tạo mới hoặc cập nhật một kỳ lương.
 * Sử dụng các annotation Jakarta Validation để ràng buộc dữ liệu hợp lệ trước khi xử lý ở Service.
 */
public class PayrollPeriodRequestDTO {

    // @NotBlank: bắt buộc nhập mã kỳ lương; @Size: giới hạn độ dài tối đa 50 ký tự
    @NotBlank(message = "Mã kỳ lương không được để trống!")
    @Size(max = 50, message = "Mã kỳ lương tối đa 50 ký tự!")
    private String periodCode;

    // @NotNull: bắt buộc cung cấp ngày bắt đầu kỳ lương
    @NotNull(message = "Ngày bắt đầu kỳ không được để trống!")
    private LocalDate periodStart;

    // @NotNull: bắt buộc cung cấp ngày kết thúc kỳ lương
    @NotNull(message = "Ngày kết thúc kỳ không được để trống!")
    private LocalDate periodEnd;

    public String getPeriodCode() { return periodCode; }
    public void setPeriodCode(String periodCode) { this.periodCode = periodCode; }

    public LocalDate getPeriodStart() { return periodStart; }
    public void setPeriodStart(LocalDate periodStart) { this.periodStart = periodStart; }

    public LocalDate getPeriodEnd() { return periodEnd; }
    public void setPeriodEnd(LocalDate periodEnd) { this.periodEnd = periodEnd; }
}