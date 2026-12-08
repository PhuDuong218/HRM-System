package com.hrm.dto;
import java.time.LocalDate;
/**
 * Record DTO xác định kỳ tính phụ cấp (gồm mã kỳ lương và khoảng thời gian từ ngày đến ngày).
 */
public record AllowancePeriod(Long periodId,LocalDate from,LocalDate to) {}