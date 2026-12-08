package com.hrm.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Lớp tiện ích truy xuất thông tin tài khoản đang thực hiện thao tác hiện tại để phục vụ ghi nhận Audit Log (ai tạo/ai cập nhật).
 * Lấy thông tin xác thực từ SecurityContextHolder của Spring Security.
 */
public final class AuditActor {

    /**
     * Chức năng: Constructor riêng tư ngăn khởi tạo đối tượng cho lớp tiện ích tĩnh.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Đảm bảo chỉ gọi hàm static trực tiếp qua AuditActor.
     */
    private AuditActor() {
    }

    /**
     * Chức năng: Lấy ID tài khoản (accountId) của người dùng đang đăng nhập trong phiên xử lý hiện tại.
     * Đầu vào: Không có (đọc trực tiếp từ SecurityContextHolder).
     * Xử lý & Kết quả: Kiểm tra trạng thái xác thực và kiểu Principal; trả về accountId nếu hợp lệ, ngược lại trả về null (ví dụ job tự động hoặc request ẩn danh).
     */
    public static Long currentAccountIdOrNull() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        // Bỏ qua nếu chưa xác thực hoặc đang ở trạng thái người dùng ẩn danh (Anonymous)
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }

        // Trích xuất accountId khi Principal đúng là đối tượng AuthenticatedAccount của hệ thống
        if (authentication.getPrincipal()
                instanceof AuthenticatedAccount account) {
            return account.accountId();
        }

        return null;
    }
}