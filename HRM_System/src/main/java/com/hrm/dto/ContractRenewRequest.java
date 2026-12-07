package com.hrm.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/**
 * DTO (Record) nhận dữ liệu đầu vào khi thực hiện gia hạn hợp đồng lao động cho nhân viên.
 * Bao gồm thông tin hợp đồng mới kế tiếp và lý do gia hạn phục vụ lưu vết nghiệp vụ.
 */
public record ContractRenewRequest(
    // Thông tin hợp đồng mới sau khi gia hạn (@Valid kích hoạt validate lồng các trường bên trong)
    @NotNull @Valid ContractCreateRequest newContract,
    // Lý do gia hạn hợp đồng (bắt buộc nhập, tối đa 500 ký tự)
    @NotBlank @Size(max = 500) String reason
) {}