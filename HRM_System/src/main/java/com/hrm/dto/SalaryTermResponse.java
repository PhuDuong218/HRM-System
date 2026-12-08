package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.hrm.enums.PayBasis;

/**
 * DTO (Java Record) trả về thông tin một kỳ hạn mức lương thuộc hợp đồng lao động.
 * Bao gồm khoảng thời gian hiệu lực, mức lương, hình thức trả, lương tham chiếu và danh sách cảnh báo nghiệp vụ (nếu có).
 */
public record SalaryTermResponse(
    Long salaryTermId, Long contractId,
    LocalDate effectiveFrom, LocalDate effectiveTo,
    BigDecimal baseSalary, PayBasis payBasis, String documentReference,
    BigDecimal officialReferenceSalary, PayBasis officialReferencePayBasis, java.util.List<String> warnings
) {}