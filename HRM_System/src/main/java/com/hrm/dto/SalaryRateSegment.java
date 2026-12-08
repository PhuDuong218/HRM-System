package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.hrm.enums.PayBasis;

/**
 * DTO (Java Record) biểu diễn một phân đoạn mức lương có hiệu lực theo khoảng thời gian [from, to].
 * Dùng khi tính lương theo từng chặng thời gian (prorate) nếu nhân viên có điều chỉnh lương giữa kỳ công.
 */
public record SalaryRateSegment(
    Long employeeId, Long contractId, Long salaryTermId,
    LocalDate from, LocalDate to, BigDecimal baseSalary, PayBasis payBasis
) {}