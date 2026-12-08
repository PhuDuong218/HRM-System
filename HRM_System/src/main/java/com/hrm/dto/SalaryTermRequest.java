package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import com.hrm.enums.PayBasis;
import jakarta.validation.constraints.*;

/**
 * DTO (Java Record) nhận dữ liệu thiết lập hoặc điều chỉnh kỳ hạn mức lương (Salary Term) theo hợp đồng.
 * Gồm thời gian hiệu lực, mức lương cơ bản, hình thức trả lương, lý do điều chỉnh và lương tham chiếu chính thức.
 */
public record SalaryTermRequest(
    // Ngày bắt đầu áp dụng mức lương mới, bắt buộc
    @NotNull LocalDate effectiveFrom,
    LocalDate effectiveTo,
    // Mức lương cơ bản (>= 0, tối đa 15 chữ số nguyên và 4 chữ số thập phân), bắt buộc
    @NotNull @DecimalMin("0.0000") @Digits(integer=15, fraction=4)
    BigDecimal baseSalary,
    // Cơ sở tính/trả lương (theo tháng, theo giờ...), bắt buộc
    @NotNull PayBasis payBasis,
    // Số hiệu quyết định hoặc văn bản đính kèm (tối đa 500 ký tự)
    @Size(max=500) String documentReference,
    // Lý do thiết lập/điều chỉnh mức lương, bắt buộc nhập để phục vụ lưu vết lịch sử
    @NotBlank @Size(max=500) String reason,
    // Mức lương tham chiếu chính thức (> 0, dùng so sánh với mức lương thử việc hoặc mức quy đổi)
    @DecimalMin("0.0001") @Digits(integer=15, fraction=4) BigDecimal officialReferenceSalary,
    PayBasis officialReferencePayBasis
) {}