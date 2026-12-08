package com.hrm.dto;

import java.time.LocalDate;
import jakarta.validation.constraints.*;

/**
 * Record DTO tiếp nhận yêu cầu chấm dứt áp dụng một khoản phụ cấp cho nhân viên.
 * Kiểm tra @NotNull cho ngày ngừng hưởng (stopFrom) và @NotBlank/@Size(max=500) cho lý do kết thúc.
 */
public record AllowanceEndRequest(@NotNull LocalDate stopFrom,
        @NotBlank @Size(max=500) String reason) {}