package com.hrm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO (Java record) nhận dữ liệu đầu vào khi tạo mới hoặc cập nhật loại hợp đồng lao động.
 * Sử dụng Jakarta Bean Validation để kiểm tra định dạng mã, tên, kỳ hạn và lý do thao tác.
 */
public record ContractTypeRequest(
    // Mã loại hợp đồng (bắt buộc, tối đa 50 ký tự, chỉ gồm chữ không dấu, số, _ hoặc -)
    @NotBlank @Size(max = 50)
    @Pattern(regexp = "[A-Za-z0-9_-]+",
             message = "Mã chỉ gồm chữ không dấu, số, _ hoặc -")
    String typeCode,
    // Tên loại hợp đồng hiển thị (bắt buộc, tối đa 200 ký tự)
    @NotBlank @Size(max = 200) String typeName,
    // Trạng thái kích hoạt của loại hợp đồng (true: đang sử dụng, false: ngừng sử dụng)
    Boolean isActive,
    // Phân loại thời hạn hợp đồng (VD: xác định thời hạn, không xác định thời hạn...) - bắt buộc
    @jakarta.validation.constraints.NotNull com.hrm.enums.ContractTermKind termKind,
    // Số tháng tối đa của loại hợp đồng (từ 1 đến 36 tháng đối với hợp đồng có thời hạn)
    @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(36) Integer maxMonths,
    // Lý do tạo mới hoặc điều chỉnh loại hợp đồng phục vụ lưu vết kiểm toán (bắt buộc, tối đa 500 ký tự)
    @NotBlank @Size(max=500) String reason
) {}
