package com.hrm.dto;

import jakarta.validation.constraints.*;

/**
 * DTO (Record) nhận dữ liệu đầu vào khi tạo mới hoặc cập nhật loại phụ cấp.
 * Dùng trong các API quản lý danh mục phụ cấp (cấu hình tính thuế TNCN, đóng BHXH).
 */
public record AllowanceTypeRequest(
    // Mã loại phụ cấp: bắt buộc, tối đa 50 ký tự, chỉ cho phép chữ, số, '_' và '-' (@Pattern)
    @NotBlank @Size(max=50) @Pattern(regexp="[A-Za-z0-9_-]+") String typeCode,
    // Tên hiển thị của loại phụ cấp (bắt buộc, tối đa 200 ký tự)
    @NotBlank @Size(max=200) String typeName,
    // Mô tả chi tiết mục đích và điều kiện hưởng phụ cấp (tối đa 1000 ký tự)
    @Size(max=1000) String description,
    // Trạng thái hiệu lực của loại phụ cấp (true: đang áp dụng, false: ngừng sử dụng)
    Boolean isActive,
    // Lý do tạo mới hoặc thay đổi cấu hình phụ cấp (bắt buộc để ghi nhận lịch sử kiểm toán)
    @NotBlank @Size(max=500) String reason,
    // Đánh dấu khoản phụ cấp có chịu thuế thu nhập cá nhân (TNCN) hay không
    Boolean isTaxable,
    // Đánh dấu khoản phụ cấp có tính vào quỹ lương đóng bảo hiểm xã hội (BHXH) hay không
    Boolean countsForSocialInsurance
) {}
