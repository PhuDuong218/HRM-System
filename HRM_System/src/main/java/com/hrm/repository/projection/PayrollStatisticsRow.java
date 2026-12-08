package com.hrm.repository.projection;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Interface Projection ánh xạ kết quả thống kê tổng hợp quỹ lương theo từng kỳ lương và đợt chạy lương (batch).
 * Cung cấp số lượng nhân viên, tổng thu nhập gộp (gross), phụ cấp, thưởng và các khoản khấu trừ cho báo cáo tài chính nhân sự.
 */
public interface PayrollStatisticsRow {

    /**
     * Chức năng: Lấy ID kỳ lương.
     * Kết quả: ID kỳ lương ({@link Long}).
     */
    Long getPeriodId();

    /**
     * Chức năng: Lấy mã kỳ lương (ví dụ: 2026-03).
     * Kết quả: Chuỗi mã kỳ lương.
     */
    String getPeriodCode();

    /**
     * Chức năng: Lấy ngày bắt đầu kỳ lương.
     * Kết quả: Ngày bắt đầu ({@link LocalDate}).
     */
    LocalDate getPeriodStart();

    /**
     * Chức năng: Lấy ngày kết thúc kỳ lương.
     * Kết quả: Ngày kết thúc ({@link LocalDate}).
     */
    LocalDate getPeriodEnd();

    /**
     * Chức năng: Lấy ID đợt tính lương (payroll batch) được tổng hợp.
     * Kết quả: ID đợt tính lương ({@link Long}).
     */
    Long getBatchId();

    /**
     * Chức năng: Lấy số phiên bản của đợt tính lương.
     * Kết quả: Số phiên bản ({@link Integer}).
     */
    Integer getVersionNo();

    /**
     * Chức năng: Lấy tổng số nhân viên có trong đợt tính lương.
     * Kết quả: Số lượng nhân viên ({@link Long}).
     */
    Long getEmployeeCount();

    /**
     * Chức năng: Lấy tổng quỹ lương gộp (Gross Payroll) của đợt tính lương.
     * Kết quả: Tổng tiền lương gộp ({@link BigDecimal}).
     */
    BigDecimal getGrossPayroll();

    /**
     * Chức năng: Lấy tổng các khoản phụ cấp chi trả trong đợt tính lương.
     * Kết quả: Tổng phụ cấp ({@link BigDecimal}).
     */
    BigDecimal getAllowances();

    /**
     * Chức năng: Lấy tổng các khoản thưởng chi trả trong đợt tính lương.
     * Kết quả: Tổng tiền thưởng ({@link BigDecimal}).
     */
    BigDecimal getBonuses();

    /**
     * Chức năng: Lấy tổng các khoản khấu trừ (bảo hiểm, thuế, phạt...) trong đợt tính lương.
     * Kết quả: Tổng khấu trừ ({@link BigDecimal}).
     */
    BigDecimal getDeductions();
}
