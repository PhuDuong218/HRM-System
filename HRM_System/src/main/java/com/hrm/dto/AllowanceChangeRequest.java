package com.hrm.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Record DTO tiếp nhận yêu cầu điều chỉnh / thay thế khoản phụ cấp của nhân viên.
 * Sử dụng @NotNull và @Valid để đảm bảo dữ liệu phụ cấp mới (newAllowance) được truyền đầy đủ và hợp lệ.
 */
public record AllowanceChangeRequest(@NotNull @Valid EmployeeAllowanceRequest newAllowance) {}