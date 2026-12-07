package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.hrm.enums.AllowanceCalculationBasis;
import com.hrm.enums.AllowanceAmountType;

/**
 * DTO (dạng Java record) trả về thông tin chi tiết một khoản phụ cấp đã gán cho nhân viên.
 * Bao gồm thông tin định danh (employeeAllowanceId, employeeId), loại phụ cấp (allowanceTypeId, typeCode, typeName),
 * thời gian hiệu lực (effectiveFrom, effectiveTo), căn cứ tính (calculationBasis), giá trị (amount, amountType)
 * và ghi chú điều kiện hưởng (conditionNote).
 */
public record EmployeeAllowanceResponse(Long employeeAllowanceId,Long employeeId,
    Long allowanceTypeId,String typeCode,String typeName,LocalDate effectiveFrom,
    LocalDate effectiveTo,AllowanceCalculationBasis calculationBasis,BigDecimal amount,String conditionNote,
    AllowanceAmountType amountType) {}
