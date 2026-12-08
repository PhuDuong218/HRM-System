package com.hrm.controller;

import com.hrm.service.PasswordRecoveryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Controller xử lý quy trình quên và khôi phục mật khẩu qua mã xác thực 8 chữ số gửi về email nhân viên.
 * Đường dẫn API gốc: /api/auth.
 *
 * @RestController đánh dấu REST controller trả về HTTP response trực tiếp.
 * @RequestMapping("/api/auth") định nghĩa tiền tố URL chung cho nhóm API xác thực.
 */
@RestController
@RequestMapping("/api/auth")
public class PasswordRecoveryController {
    private final PasswordRecoveryService service;
    // Tiêm PasswordRecoveryService để xử lý tạo mã OTP email, kiểm tra mã và cập nhật mật khẩu mới.
    public PasswordRecoveryController(PasswordRecoveryService service) { this.service = service; }
    /**
     * DTO yêu cầu gửi mã khôi phục mật khẩu; trường username bắt buộc nhập (@NotBlank) và tối đa 100 ký tự (@Size).
     */
    public record Request(@NotBlank @Size(max = 100) String username) {}
    /**
     * DTO xác minh mã khôi phục gồm username và mã code đúng 8 chữ số (@Pattern).
     */
    public record Code(@NotBlank @Size(max = 100) String username, @NotBlank @Pattern(regexp = "[0-9]{8}") String code) {}
    /**
     * DTO đặt lại mật khẩu mới gồm username, mã 8 chữ số, mật khẩu mới (8-72 ký tự) và mật khẩu xác nhận.
     */
    public record Reset(@NotBlank @Size(max = 100) String username, @NotBlank @Pattern(regexp = "[0-9]{8}") String code,
                        @NotBlank @Size(min = 8, max = 72) String newPassword, @NotBlank @Size(max = 72) String confirmPassword) {}

    /**
     * Chức năng: POST /api/auth/forgot-password - Tiếp nhận yêu cầu quên mật khẩu và gửi mã xác thực về email nhân viên nếu tài khoản hợp lệ.
     * Đầu vào: @Valid @RequestBody request chứa tên đăng nhập đã được kiểm tra định dạng.
     * Xử lý & Kết quả: Chuẩn hóa username bằng trim(), gọi service.request(...) gửi email và luôn trả về 204 No Content để tránh dò tìm tài khoản tồn tại.
     */
    @PostMapping("/forgot-password")
    public ResponseEntity<Void> request(@Valid @RequestBody Request request) {
        service.request(request.username().trim()); return ResponseEntity.noContent().build();
    }
    /**
     * Chức năng: POST /api/auth/verify-recovery-code - Kiểm tra mã khôi phục mật khẩu 8 chữ số trước khi cho phép đổi mật khẩu.
     * Đầu vào: @Valid @RequestBody request chứa username và mã khôi phục.
     * Xử lý & Kết quả: Gọi service.verify(...) đối chiếu mã còn hạn; trả về 204 No Content nếu hợp lệ hoặc 400 Bad Request nếu sai/hết hạn.
     */
    @PostMapping("/verify-recovery-code")
    public ResponseEntity<Void> verify(@Valid @RequestBody Code request) {
        return service.verify(request.username().trim(), request.code()) ? ResponseEntity.noContent().build() : ResponseEntity.badRequest().build();
    }
    /**
     * Chức năng: POST /api/auth/reset-forgotten-password - Đặt lại mật khẩu mới sau khi xác thực mã khôi phục thành công.
     * Đầu vào: @Valid @RequestBody request chứa username, mã khôi phục, mật khẩu mới và xác nhận mật khẩu.
     * Xử lý & Kết quả: Gọi service.reset(...) để đổi mật khẩu, tăng tokenVersion vô hiệu hóa phiên cũ và ghi audit log; trả về 204 nếu thành công hoặc 400 nếu thất bại.
     */
    @PostMapping("/reset-forgotten-password")
    public ResponseEntity<Void> reset(@Valid @RequestBody Reset request) {
        return service.reset(request.username().trim(), request.code(), request.newPassword(), request.confirmPassword())
                ? ResponseEntity.noContent().build() : ResponseEntity.badRequest().build();
    }
}
