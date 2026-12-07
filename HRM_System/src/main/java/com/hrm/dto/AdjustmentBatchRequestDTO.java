package com.hrm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO tiếp nhận yêu cầu từ client khi thực hiện thao tác điều chỉnh dữ liệu theo lô (batch).
 * Dùng để truyền và kiểm tra hợp lệ lý do điều chỉnh trước khi xử lý nghiệp vụ.
 */
public class AdjustmentBatchRequestDTO {

    /** Lý do thực hiện đợt điều chỉnh (@NotBlank bắt buộc nhập, @Size giới hạn tối đa 1000 ký tự). */
    @NotBlank(message = "Lý do điều chỉnh không được để trống!")
    @Size(max = 1000, message = "Lý do điều chỉnh tối đa 1000 ký tự!")
    private String adjustmentReason;

    public String getAdjustmentReason() { return adjustmentReason; }
    public void setAdjustmentReason(String adjustmentReason) { this.adjustmentReason = adjustmentReason; }
}