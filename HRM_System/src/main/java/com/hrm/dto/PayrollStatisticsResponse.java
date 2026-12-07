package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * DTO dạng Java record trả về kết quả thống kê quỹ lương trong khoảng thời gian truy vấn.
 * Bao gồm số lượng đợt lương, tổng số bản ghi lương, tổng hợp tài chính toàn kỳ và chi tiết theo từng đợt lương.
 */
public record PayrollStatisticsResponse(
        LocalDate fromDate,
        LocalDate toDate,
        int batchCount,
        long payrollRecordCount,
        Amounts totals,
        List<BatchSummary> batches) {

    /**
     * Record lưu tổng hợp các chỉ tiêu tài chính của bảng lương (gộp, phụ cấp, thưởng, khấu trừ và thực nhận).
     */
    /** Allowances and bonuses are already included in grossPayroll. */
    public record Amounts(
            BigDecimal grossPayroll,
            BigDecimal allowances,
            BigDecimal bonuses,
            BigDecimal deductions,
            BigDecimal netPayroll) {
    }

    /**
     * Record tóm tắt số liệu thống kê lương của một đợt tính lương (batch) cụ thể trong kỳ báo cáo.
     */
    public record BatchSummary(
            Long periodId,
            String periodCode,
            LocalDate periodStart,
            LocalDate periodEnd,
            Long batchId,
            Integer versionNo,
            long employeeCount,
            Amounts totals) {
    }
}
