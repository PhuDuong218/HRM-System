package com.hrm.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * DTO (Java Record) nhận dữ liệu đặt lại mật khẩu mới sau khi người dùng xác thực OTP/token khôi phục.
 * Ràng buộc mật khẩu mới dài 8-72 ký tự và phải có trường xác nhận mật khẩu.
 */
public record ResetPasswordRequest(
        // Mật khẩu mới, bắt buộc và có độ dài từ 8 đến 72 ký tự (phù hợp giới hạn BCrypt)
        @NotBlank(message = "Mật khẩu mới không được để trống")
        @Size(min = 8, max = 72, message = "Mật khẩu mới phải có từ 8 đến 72 ký tự")
        String newPassword,
        // Chuỗi nhập lại để đối chiếu khớp với mật khẩu mới
        @NotBlank(message = "Xác nhận mật khẩu không được để trống")
        String confirmPassword) {
}
