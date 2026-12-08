package com.hrm.service;

import com.hrm.dto.DecisionActor;
import com.hrm.exception.BusinessException;
import com.hrm.security.AuthenticatedAccount;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Component triển khai DecisionActorProvider lấy thông tin người ra quyết định nhân sự từ Spring SecurityContext.
 * Đánh dấu @Component để tự động đăng ký bean, đảm bảo chỉ tài khoản ADMIN hoặc HR đã đăng nhập hợp lệ mới được thao tác quyết định.
 */
@Component
public class SecurityDecisionActorProvider
        implements DecisionActorProvider {

    /**
     * Chức năng: Lấy thông tin người quản lý hiện tại đang đăng nhập và xác thực quyền thao tác quyết định (khen thưởng/kỷ luật/điều động...).
     * Đầu vào: Không có tham số (đọc trực tiếp Authentication từ SecurityContextHolder; ghi đè @Override).
     * Xử lý & Kết quả: Kiểm tra trạng thái xác thực (401), ép kiểu principal sang AuthenticatedAccount, kiểm tra quyền ROLE_ADMIN hoặc ROLE_HR (403) và trả về DecisionActor.
     */
    @Override
    public DecisionActor requireManager() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        // Từ chối nếu chưa đăng nhập hoặc là phiên ẩn danh (Anonymous)
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "Cần đăng nhập để thao tác quyết định");
        }

        // Đảm bảo principal thuộc lớp AuthenticatedAccount hợp lệ của hệ thống
        if (!(authentication.getPrincipal()
                instanceof AuthenticatedAccount account)) {
            throw new BusinessException(
                    HttpStatus.UNAUTHORIZED,
                    "Danh tính đăng nhập không hợp lệ");
        }

        boolean manager = authentication.getAuthorities().stream()
                .anyMatch(authority ->
                        "ROLE_ADMIN".equals(authority.getAuthority())
                        || "ROLE_HR".equals(authority.getAuthority()));

        // Chỉ cho phép vai trò ADMIN hoặc HR thực hiện thao tác quản lý quyết định
        if (!manager) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "Chỉ ADMIN hoặc HR được quản lý quyết định");
        }

        return new DecisionActor(
                account.accountId(),
                account.employeeId());
    }
}