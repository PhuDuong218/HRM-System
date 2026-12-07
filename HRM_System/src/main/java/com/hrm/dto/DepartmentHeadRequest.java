package com.hrm.dto;

import java.time.LocalDate;
import jakarta.validation.constraints.*;

/**
 * DTO (dạng Java record) tiếp nhận yêu cầu bổ nhiệm Trưởng phòng cho một phòng ban.
 * Các trường được kiểm tra hợp lệ bằng Jakarta Validation:
 * - employeeId (@NotNull, @Positive): ID nhân viên được bổ nhiệm làm Trưởng phòng.
 * - effectiveFrom (@NotNull): Ngày bắt đầu có hiệu lực bổ nhiệm.
 * - previousHeadPositionId (@Positive): ID chức vụ mới dành cho Trưởng phòng tiền nhiệm (nếu cần điều chuyển).
 * - reason (@NotBlank, @Size max 1000): Lý do hoặc căn cứ bổ nhiệm.
 */
public record DepartmentHeadRequest(
        @NotNull @Positive Long employeeId,
        @NotNull LocalDate effectiveFrom,
        @Positive Long previousHeadPositionId,
        @NotBlank @Size(max=1000) String reason) {}
