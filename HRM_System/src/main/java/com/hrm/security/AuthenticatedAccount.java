package com.hrm.security;

/**
 * Record lưu thông tin định danh tài khoản đã xác thực trong Spring Security Context (Principal).
 * Chứa accountId, employeeId, username và roleCode, được tiêm vào Controller thông qua @AuthenticationPrincipal.
 */
/** Principal#getName must resolve to the login name across every module. */
public record AuthenticatedAccount(Long accountId, Long employeeId, String username, String roleCode)
        implements java.security.Principal {
    /**
     * Chức năng: Trả về tên định danh đăng nhập của Principal theo chuẩn java.security.Principal.
     * Đầu vào / Annotation: @Override ghi đè phương thức getName().
     * Xử lý & Kết quả: Trả về username để các module bảo mật và audit log dùng thống nhất.
     */
    @Override public String getName() { return username; }
}
