package com.hrm.dto;

/**
 * DTO (Record) trả về kết quả sau khi đăng nhập thành công qua cơ chế JWT.
 * Cung cấp token truy cập cùng loại token và thời gian hết hạn cho Client lưu trữ và gắn vào header Authorization.
 * @param accessToken Chuỗi JWT access token dùng để xác thực các request tiếp theo
 * @param tokenType Loại token xác thực (thường là "Bearer")
 * @param expiresInSeconds Thời gian sống của token tính bằng giây
 */
public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds) {
}
