package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.hrm.enums.AllowanceCalculationBasis;
import com.hrm.enums.AllowanceAmountType;

/**
 * Record DTO biểu diễn chi tiết một dòng phụ cấp đã tính toán cho nhân viên trong kỳ lương.
 * Lưu thông tin loại phụ cấp, khoảng hiệu lực, cơ sở tính (basis), đơn giá, số đơn vị hưởng, thành tiền gốc, cờ tính thuế/BHXH và tham chiếu mức lương nền.
 */
public record AllowanceLine(Long employeeAllowanceId, Long allowanceTypeId, String typeCode,
        LocalDate from, LocalDate to, AllowanceCalculationBasis basis, BigDecimal unitAmount,
        BigDecimal eligibleUnits, BigDecimal rawAmount, String sourceReference, String policyVersion,
        boolean isTaxable, boolean countsForSocialInsurance, int effectiveDays, int periodDays,
        AllowanceAmountType amountType, BigDecimal configuredAmount, SalaryRateSegment salaryReference) {
}
