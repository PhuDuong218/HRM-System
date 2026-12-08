package com.hrm.dto;

import java.time.LocalDate;
import jakarta.validation.constraints.*;

/** effectiveFrom is the first date on which the employee no longer acts as head. */
/**
 * DTO (dạng Java record) tiếp nhận yêu cầu kết thúc vai trò Trưởng phòng của nhân viên.
 * Các trường được kiểm tra hợp lệ bằng Jakarta Validation:
 * - effectiveFrom (@NotNull): Ngày đầu tiên nhân viên thôi giữ chức vụ Trưởng phòng.
 * - nextPositionId (@NotNull, @Positive): ID chức vụ mới mà nhân viên sẽ đảm nhận sau khi thôi làm Trưởng phòng.
 * - reason (@NotBlank, @Size max 1000): Lý do miễn nhiệm hoặc kết thúc nhiệm kỳ Trưởng phòng.
 */
public record DepartmentHeadEndRequest(
        @NotNull LocalDate effectiveFrom,
        @NotNull @Positive Long nextPositionId,
        @NotBlank @Size(max=1000) String reason) {}
