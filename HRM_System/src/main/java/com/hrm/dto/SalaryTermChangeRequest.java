package com.hrm.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * DTO (Java Record) nhận yêu cầu thay đổi/điều chỉnh kỳ hạn mức lương trên hợp đồng lao động.
 * Bọc đối tượng {@link SalaryTermRequest} kèm @NotNull và @Valid để kích hoạt kiểm tra hợp lệ lồng nhau.
 */
public record SalaryTermChangeRequest(@NotNull @Valid SalaryTermRequest newTerm) {}