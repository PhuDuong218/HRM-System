package com.hrm.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * DTO (Record) chứa thông tin đăng nhập do người dùng gửi lên API xác thực.
 * Dùng @NotBlank trên cả hai trường để đảm bảo tên đăng nhập và mật khẩu không bị bỏ trống hoặc chỉ chứa khoảng trắng.
 * @param username Tên đăng nhập tài khoản nhân sự
 * @param password Mật khẩu đăng nhập
 */
public record LoginRequest(
        @NotBlank(message = "Tên đăng nhập không được để trống") String username,
        @NotBlank(message = "Mật khẩu không được để trống") String password) {
}
