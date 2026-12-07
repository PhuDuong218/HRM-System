package com.hrm.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/**
 * DTO (Record) tiếp nhận yêu cầu điều chuyển công tác của nhân viên sang phòng ban hoặc chức vụ mới.
 * Kiểm tra tính hợp lệ của phòng ban đích, chức vụ đích, ngày bắt đầu hiệu lực và lý do điều chuyển.
 */
public record EmployeeTransferRequestDTO(

        // ID phòng ban đích cần điều chuyển tới (@NotNull, @Positive)
        @NotNull(message = "Phòng ban không được để trống")
        @jakarta.validation.constraints.Positive(message = "ID phòng ban phải lớn hơn 0")
        Long departmentId,

        // ID chức vụ mới sau khi điều chuyển (@NotNull, @Positive)
        @NotNull(message = "Chức vụ không được để trống")
        @jakarta.validation.constraints.Positive(message = "ID chức vụ phải lớn hơn 0")
        Long positionId,

        // Ngày quyết định điều chuyển bắt đầu có hiệu lực (@NotNull)
        @NotNull(message = "Ngày điều chuyển không được để trống")
        LocalDate effectiveFrom,
        // Lý do điều chuyển công tác (tối đa 1000 ký tự, phục vụ lưu lịch sử công tác)
        @jakarta.validation.constraints.Size(max=1000) String reason

) {
    /**
     * Constructor rút gọn không kèm lý do điều chuyển (mặc định reason = null).
     */
    public EmployeeTransferRequestDTO(Long departmentId,Long positionId,LocalDate effectiveFrom) { this(departmentId,positionId,effectiveFrom,null); }
}
