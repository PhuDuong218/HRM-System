package com.hrm.dto;

import java.time.LocalDate;
import com.hrm.enums.TerminationReasonType;
import jakarta.validation.constraints.*;

/**
 * DTO (Record) nhận dữ liệu đầu vào khi chấm dứt hoặc thanh lý hợp đồng lao động.
 * Lưu ngày chấm dứt hiệu lực, lý do chi tiết và phân loại lý do theo quy định HRM.
 */
public record ContractTerminateRequest(
    // Ngày chính thức chấm dứt hợp đồng (bắt buộc)
    @NotNull LocalDate terminationDate,
    // Mô tả chi tiết lý do chấm dứt hợp đồng (bắt buộc nhập, tối đa 500 ký tự)
    @NotBlank @Size(max = 500) String reason,
    // Phân loại lý do chấm dứt (ví dụ: nghỉ việc tự nguyện, sa thải, hết hạn...; bắt buộc)
    @NotNull TerminationReasonType reasonType
) {}
