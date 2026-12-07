package com.hrm.dto;

import jakarta.validation.constraints.NotNull;

/**
 * DTO nhận dữ liệu đầu vào khi yêu cầu khởi tạo bảng lương nháp (Draft Payroll Batch).
 * Dùng để truyền ID kỳ lương cần tính toán và tạo bản nháp bảng lương.
 */
public class CreateDraftBatchRequestDTO {

    // ID kỳ lương cần tạo bảng lương nháp (@NotNull đảm bảo không được để trống)
    @NotNull(message = "ID kỳ lương không được để trống!")
    private Long periodId;

    public Long getPeriodId() {
        return periodId;
    }

    public void setPeriodId(Long periodId) {
        this.periodId = periodId;
    }
}