package com.hrm.dto;
import java.time.LocalDate;
import jakarta.validation.constraints.*;
/**
 * DTO (Record) tiếp nhận yêu cầu tuyển dụng lại nhân viên đã nghỉ việc (Rehire).
 * Gồm ngày hiệu lực (@NotNull, @PastOrPresent), phòng ban & chức vụ mới (@NotNull, @Positive) và lý do tuyển lại (@NotBlank, tối đa 1000 ký tự).
 */
public record EmployeeRehireRequest(@NotNull @PastOrPresent LocalDate effectiveDate,
 @NotNull @Positive Long departmentId,@NotNull @Positive Long positionId,@NotBlank @Size(max=1000) String reason) {}
