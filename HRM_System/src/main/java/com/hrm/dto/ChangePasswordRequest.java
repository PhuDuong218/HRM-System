package com.hrm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO (Record) nhận dữ liệu yêu cầu đổi mật khẩu từ tài khoản người dùng đang đăng nhập.
 * Áp dụng Bean Validation để kiểm tra ràng buộc mật khẩu trước khi vào tầng Service.
 */
public record ChangePasswordRequest(
        // Mật khẩu hiện tại dùng để xác thực chủ tài khoản (bắt buộc nhập)
        @NotBlank(message = "Mật khẩu hiện tại không được để trống")
        String currentPassword,
        // Mật khẩu mới (bắt buộc nhập, độ dài từ 8 đến 72 ký tự theo chuẩn giới hạn BCrypt)
        @NotBlank(message = "Mật khẩu mới không được để trống")
        @Size(min = 8, max = 72, message = "Mật khẩu mới phải có từ 8 đến 72 ký tự")
        String newPassword,
        // Mật khẩu nhập lại để đối chiếu trùng khớp với mật khẩu mới
        @NotBlank(message = "Xác nhận mật khẩu không được để trống")
        String confirmPassword) {
}
