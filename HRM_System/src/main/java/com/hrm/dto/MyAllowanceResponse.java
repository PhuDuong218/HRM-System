package com.hrm.dto;

import com.hrm.enums.AllowanceAmountType;
import com.hrm.enums.AllowanceCalculationBasis;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * DTO (Record) trả về danh sách các khoản phụ cấp đang hoặc đã áp dụng cho chính nhân viên đăng nhập (cổng thông tin cá nhân).
 * @param employeeAllowanceId ID bản ghi phụ cấp gắn với nhân viên
 * @param allowanceTypeId ID loại phụ cấp trong danh mục
 * @param typeCode Mã loại phụ cấp
 * @param typeName Tên loại phụ cấp (ví dụ: ăn trưa, xăng xe, điện thoại)
 * @param effectiveFrom Ngày bắt đầu hiệu lực hưởng phụ cấp
 * @param effectiveTo Ngày kết thúc hiệu lực (null nếu vô thời hạn)
 * @param calculationBasis Cơ sở tính phụ cấp (theo ngày công, cố định tháng...)
 * @param amountType Kiểu giá trị phụ cấp (số tiền cố định hay phần trăm)
 * @param amount Mức phụ cấp được hưởng
 */
public record MyAllowanceResponse(
        Long employeeAllowanceId, Long allowanceTypeId, String typeCode, String typeName,
        LocalDate effectiveFrom, LocalDate effectiveTo, AllowanceCalculationBasis calculationBasis,
        AllowanceAmountType amountType, BigDecimal amount) {}
