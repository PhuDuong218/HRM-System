package com.hrm.dto;
import java.time.LocalDate;
import java.math.BigDecimal;
/**
 * DTO (dạng Java record) biểu diễn thông tin một ngày công đủ điều kiện hưởng phụ cấp của nhân viên.
 * Dùng trong quá trình tổng hợp công và tính toán phụ cấp lương:
 * - date: Ngày làm việc phát sinh điều kiện hưởng phụ cấp.
 * - eligibleDays: Số ngày công hợp lệ được tính hưởng phụ cấp (dùng BigDecimal để tránh sai số thập phân).
 * - eligibleHours: Số giờ công hợp lệ được tính hưởng phụ cấp trong ngày đó.
 */
public record EligibleAllowanceDay(LocalDate date,BigDecimal eligibleDays,BigDecimal eligibleHours) {}