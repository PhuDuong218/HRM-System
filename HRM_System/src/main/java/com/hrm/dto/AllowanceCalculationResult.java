package com.hrm.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Record DTO trả về kết quả tổng hợp tính phụ cấp của một nhân viên trong kỳ tính lương.
 * Chứa danh sách từng dòng phụ cấp (items), tổng tiền gốc (totalRaw), trạng thái làm tròn và tổng tiền sau làm tròn (totalRounded).
 */
public record AllowanceCalculationResult(Long employeeId, AllowancePeriod period,
        List<AllowanceLine> items, BigDecimal totalRaw, String roundingStatus, BigDecimal totalRounded) {
}
