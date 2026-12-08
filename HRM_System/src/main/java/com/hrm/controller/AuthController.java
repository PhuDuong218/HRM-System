package com.hrm.controller;

import com.hrm.dto.ChangePasswordRequest;
import com.hrm.dto.CurrentUserResponse;
import com.hrm.dto.LoginRequest;
import com.hrm.dto.LoginResponse;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller quản lý xác thực và tài khoản đăng nhập (đăng nhập, làm mới token web, xem thông tin cá nhân, đăng xuất và đổi mật khẩu).
 * Đường dẫn API gốc: /api/auth.
 * {@code @RestController}, {@code @RequestMapping}: khai báo các endpoint xác thực người dùng bằng JWT/phiên web.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    /**
     * Khởi tạo controller với {@link AuthService}.
     */
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Chức năng: Đăng nhập hệ thống chuẩn (POST /api/auth/login).
     * Đầu vào: {@code @Valid @RequestBody} nhận thông tin đăng nhập {@link LoginRequest}.
     * Xử lý & Kết quả: Gọi {@code authService.login} và trả về {@link LoginResponse} chứa token và thông tin người dùng (HTTP 200).
     */
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /**
     * Chức năng: Đăng nhập dành riêng cho giao diện web (POST /api/auth/web/login).
     * Đầu vào: {@code @Valid @RequestBody} nhận thông tin đăng nhập {@link LoginRequest}.
     * Xử lý & Kết quả: Gọi {@code authService.loginWeb} và trả về {@link LoginResponse} (HTTP 200).
     */
    @PostMapping("/web/login")
    public ResponseEntity<LoginResponse> loginWeb(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.loginWeb(request));
    }

    /**
     * Chức năng: Gia hạn/làm mới token xác thực cho phiên đăng nhập web (POST /api/auth/web/refresh).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản hiện tại; {@code @RequestHeader} lấy chuỗi {@code Authorization}.
     * Xử lý & Kết quả: Kiểm tra header Bearer token hợp lệ, tách lấy token và gọi {@code authService.refreshWeb} trả về {@link LoginResponse} mới.
     */
    @PostMapping("/web/refresh")
    public ResponseEntity<LoginResponse> refreshWeb(@AuthenticationPrincipal AuthenticatedAccount account,
                                                    @RequestHeader(value = "Authorization", required = false) String authorization) {
        // Kiểm tra header Authorization phải đúng định dạng Bearer token và không rỗng
        if (authorization == null || !authorization.startsWith("Bearer ") || authorization.length() <= 7) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED, "Thiếu token xác thực hợp lệ.");
        }
        return ResponseEntity.ok(authService.refreshWeb(account, authorization.substring(7)));
    }

    /**
     * Chức năng: Lấy thông tin hồ sơ và quyền hạn của tài khoản đang đăng nhập (GET /api/auth/me).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản đang xác thực.
     * Xử lý & Kết quả: Gọi {@code authService.currentUser} và trả về {@link CurrentUserResponse}.
     */
    @GetMapping("/me")
    public CurrentUserResponse currentUser(@AuthenticationPrincipal AuthenticatedAccount account) {
        return authService.currentUser(account);
    }

    /**
     * Chức năng: Đăng xuất tài khoản khỏi hệ thống và thu hồi phiên hiện tại (POST /api/auth/logout).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản đang đăng nhập.
     * Xử lý & Kết quả: Gọi {@code authService.logout} theo {@code accountId} và trả về HTTP 204 No Content.
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal AuthenticatedAccount account) {
        authService.logout(account.accountId());
        return ResponseEntity.noContent().build();
    }

    /**
     * Chức năng: Đổi mật khẩu của người dùng đang đăng nhập (POST /api/auth/change-password).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản; {@code @Valid @RequestBody} nhận mật khẩu cũ/mới {@link ChangePasswordRequest}.
     * Xử lý & Kết quả: Gọi {@code authService.changePassword} và trả về HTTP 204 No Content khi thành công.
     */
    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal AuthenticatedAccount account,
            @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(account.accountId(), request);
        return ResponseEntity.noContent().build();
    }

}
