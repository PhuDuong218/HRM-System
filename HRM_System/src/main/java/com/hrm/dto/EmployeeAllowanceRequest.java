package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.hrm.enums.AllowanceCalculationBasis;
import com.hrm.enums.AllowanceAmountType;
import jakarta.validation.constraints.*;

/**
 * DTO (dạng Java record) tiếp nhận yêu cầu gán mới hoặc cập nhật phụ cấp cho nhân viên.
 * Các trường và ràng buộc Jakarta Validation:
 * - allowanceTypeId (@NotNull, @Positive): ID loại phụ cấp được áp dụng.
 * - effectiveFrom (@NotNull), effectiveTo: Ngày bắt đầu và ngày kết thúc hiệu lực (effectiveTo có thể null nếu áp dụng dài hạn).
 * - calculationBasis (@NotNull): Căn cứ tính phụ cấp (theo ngày công, theo tháng...).
 * - amount (@NotNull, @DecimalMin 0.0000, @Digits 15,4): Mức tiền/giá trị phụ cấp không âm.
 * - conditionNote (@Size max 1000): Ghi chú điều kiện để nhân viên được hưởng phụ cấp.
 * - reason (@NotBlank, @Size max 500): Lý do thiết lập hoặc điều chỉnh phụ cấp (phục vụ lưu lịch sử).
 * - amountType: Kiểu giá trị phụ cấp (cố định hay tỷ lệ phần trăm).
 */
public record EmployeeAllowanceRequest(
    @NotNull @Positive Long allowanceTypeId,
    @NotNull LocalDate effectiveFrom, LocalDate effectiveTo,
    @NotNull AllowanceCalculationBasis calculationBasis,
    @NotNull @DecimalMin("0.0000") @Digits(integer=15,fraction=4) BigDecimal amount,
    @Size(max=1000) String conditionNote,
    @NotBlank @Size(max=500) String reason,
    AllowanceAmountType amountType
) {}
