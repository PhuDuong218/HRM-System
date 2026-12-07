
package com.hrm.controller;

import com.hrm.dto.ResetPasswordRequest;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller REST xử lý nghiệp vụ đặt lại mật khẩu tài khoản dành cho quản trị viên.
 * Đường dẫn API gốc: {@code /api/admin/accounts}. Annotation {@code @RestController} đánh dấu API trả về dữ liệu trực tiếp,
 * {@code @RequestMapping} định nghĩa tiền tố đường dẫn cho toàn bộ endpoint trong class.
 */
@RestController
@RequestMapping("/api/admin/accounts")
public class AdminAccountController {

    private final AuthService authService;

    /**
     * Khởi tạo controller với {@code AuthService} để xử lý nghiệp vụ đặt lại mật khẩu.
     */
    public AdminAccountController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Chức năng: {@code POST /api/admin/accounts/{accountId}/reset-password} — Đặt lại mật khẩu cho một tài khoản nhân viên.
     * Đầu vào / Annotation: {@code @PreAuthorize} chỉ cho phép Admin có quyền {@code ACCOUNT_MANAGE}; {@code @AuthenticationPrincipal} lấy người thao tác;
     * {@code @PathVariable accountId} là mã tài khoản đích; {@code @Valid @RequestBody} kiểm tra dữ liệu mật khẩu mới.
     * Xử lý & Kết quả: Gọi {@code authService.resetPassword(...)} và trả về HTTP {@code 204 No Content}.
     */
    @PostMapping("/{accountId}/reset-password")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ACCOUNT_MANAGE')")
    public ResponseEntity<Void> resetPassword(
            @AuthenticationPrincipal AuthenticatedAccount account,
            @PathVariable Long accountId,
            @Valid @RequestBody ResetPasswordRequest request) {

        authService.resetPassword(account.accountId(), accountId, request);
        return ResponseEntity.noContent().build();
    }
}
