package com.hrm.model;

import jakarta.persistence.*;
import java.time.LocalDate;

/**
 * Entity ánh xạ bảng {@code payroll_periods}, quản lý các kỳ tính lương (theo tháng/chu kỳ) trong hệ thống HRM.
 * Kế thừa {@link BaseEntity}; {@code @Entity} và {@code @Table} ánh xạ khoảng thời gian bắt đầu và kết thúc của mỗi kỳ lương.
 */
@Entity
@Table(name = "payroll_periods")
public class PayrollPeriod extends BaseEntity {

    /** Khóa chính định danh kỳ lương, tự tăng theo chiến lược {@code IDENTITY}. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "period_id")
    private Long periodId;

    /** Mã kỳ lương duy nhất ({@code unique = true}, ví dụ: 2026-03), dùng để tra cứu và phân biệt các kỳ lương. */
    @Column(name = "period_code", unique = true, nullable = false, length = 50)
    private String periodCode;

    /** Ngày bắt đầu của kỳ tính công và lương (bắt buộc). */
    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    /** Ngày kết thúc của kỳ tính công và lương (bắt buộc). */
    @Column(name = "period_end", nullable = false)
    private LocalDate periodEnd;

    // --- CONSTRUCTORS ---
    /** Constructor mặc định không tham số phục vụ JPA khởi tạo entity. */
    public PayrollPeriod() {
    }

    /**
     * Khởi tạo một kỳ lương mới với mã kỳ và mốc thời gian bắt đầu/kết thúc.
     *
     * @param periodCode mã định danh kỳ lương
     * @param periodStart ngày bắt đầu kỳ lương
     * @param periodEnd ngày kết thúc kỳ lương
     */
    public PayrollPeriod(String periodCode, LocalDate periodStart, LocalDate periodEnd) {
        this.periodCode = periodCode;
        this.periodStart = periodStart;
        this.periodEnd = periodEnd;
    }

    // --- GETTERS & SETTERS ---
    public Long getPeriodId() {
        return periodId;
    }

    public void setPeriodId(Long periodId) {
        this.periodId = periodId;
    }

    public String getPeriodCode() {
        return periodCode;
    }

    public void setPeriodCode(String periodCode) {
        this.periodCode = periodCode;
    }

    public LocalDate getPeriodStart() {
        return periodStart;
    }

    public void setPeriodStart(LocalDate periodStart) {
        this.periodStart = periodStart;
    }

    public LocalDate getPeriodEnd() {
        return periodEnd;
    }

    public void setPeriodEnd(LocalDate periodEnd) {
        this.periodEnd = periodEnd;
    }
}