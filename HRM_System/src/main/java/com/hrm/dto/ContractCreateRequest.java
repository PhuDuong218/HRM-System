package com.hrm.dto;

import java.time.LocalDate;
import jakarta.validation.constraints.*;

/**
 * DTO (Record) nhận dữ liệu đầu vào khi HR tạo mới hợp đồng lao động cho nhân viên.
 * Sử dụng các annotation Bean Validation (@NotNull, @Positive, @PastOrPresent) để kiểm tra dữ liệu hợp lệ.
 */
public record ContractCreateRequest(
    // ID nhân viên ký hợp đồng (bắt buộc và phải là số dương)
    @NotNull @Positive Long employeeId,
    // ID loại hợp đồng (thử việc, xác định thời hạn, không xác định thời hạn...; bắt buộc, > 0)
    @NotNull @Positive Long contractTypeId,
    // Số hiệu hợp đồng (tối đa 50 ký tự; có thể bỏ trống nếu hệ thống tự sinh mã)
    @Size(max = 50) String contractNumber,
    // Ngày ký hợp đồng (bắt buộc, không được lớn hơn ngày hiện tại theo @PastOrPresent)
    @NotNull @PastOrPresent LocalDate signedDate,
    // Ngày hợp đồng bắt đầu có hiệu lực (bắt buộc)
    @NotNull LocalDate startDate,
    // Ngày hết hạn hợp đồng (có thể null đối với hợp đồng không xác định thời hạn)
    LocalDate endDate,
    // Nhóm thử việc áp dụng (dùng để kiểm soát giới hạn thời gian thử việc theo quy định lao động)
    com.hrm.enums.ProbationGroup probationGroup
) {}