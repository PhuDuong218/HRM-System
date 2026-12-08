
package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * DTO nhận dữ liệu đầu vào từ Client khi tạo mới hoặc điều chỉnh hạn mức nghỉ phép cho nhân viên.
 * Tích hợp Jakarta Bean Validation (@NotNull, @Positive, @DecimalMin, @Digits, @Size) để kiểm tra hợp lệ trước khi xử lý ở Service.
 */
public class LeaveEntitlementRequestDTO {
    // Lý do cấp hoặc điều chỉnh hạn mức phép; @Size giới hạn tối đa 1000 ký tự
    @jakarta.validation.constraints.Size(max = 1000, message = "Lý do không vượt quá 1000 ký tự")
    private String reason;
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }


    // ID nhân viên nhận hạn mức phép; bắt buộc (@NotNull) và phải là số dương (@Positive)
    @NotNull(message = "ID nhân viên không được để trống")
    @Positive(message = "ID nhân viên phải lớn hơn 0")
    private Long employeeId;

    // ID loại nghỉ phép áp dụng; bắt buộc (@NotNull) và phải lớn hơn 0 (@Positive)
    @NotNull(message = "ID loại nghỉ không được để trống")
    @Positive(message = "ID loại nghỉ phải lớn hơn 0")
    private Long leaveTypeId;

    // Ngày bắt đầu kỳ áp dụng hạn mức phép; không được null (@NotNull)
    @NotNull(message = "Ngày bắt đầu kỳ không được để trống")
    private LocalDate periodStart;

    // Ngày kết thúc kỳ áp dụng hạn mức phép; không được null (@NotNull)
    @NotNull(message = "Ngày kết thúc kỳ không được để trống")
    private LocalDate periodEnd;

    // Số giờ nghỉ được cấp trong kỳ; bắt buộc > 0 (@DecimalMin inclusive=false) và tối đa 5 chữ số nguyên, 4 chữ số thập phân (@Digits)
    @NotNull(message = "Số giờ nghỉ được cấp không được để trống")
    @DecimalMin(value = "0.0", inclusive = false,
            message = "Số giờ nghỉ phải lớn hơn 0")
    @Digits(integer = 5, fraction = 4,
            message = "Số giờ không đúng định dạng decimal(9,4)")
    private BigDecimal entitledHours;

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public Long getLeaveTypeId() {
        return leaveTypeId;
    }

    public void setLeaveTypeId(Long leaveTypeId) {
        this.leaveTypeId = leaveTypeId;
    }

    public LocalDate getPeriodStart() {
        return periodStart;
    }

    public void setPeriodStart(LocalDate periodStart) {
        this.periodStart = periodStart;
    }

    public LocalDate getPeriodEnd() {
        return periodEnd;
    }

    public void setPeriodEnd(LocalDate periodEnd) {
        this.periodEnd = periodEnd;
    }

    public BigDecimal getEntitledHours() {
        return entitledHours;
    }

    public void setEntitledHours(BigDecimal entitledHours) {
        this.entitledHours = entitledHours;
    }
}
