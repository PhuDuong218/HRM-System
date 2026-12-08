package com.hrm.service;

import com.hrm.security.AuthenticatedAccount;
import java.security.Principal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Uses the server-authenticated principal, never an account ID supplied by a client. */
/**
 * Service kiểm tra quyền truy cập dữ liệu nhân sự dành cho Trưởng phòng và cấp quản lý (ADMIN/HR).
 * Đánh dấu @Service để Spring quản lý bean; luôn xác thực dựa trên Principal từ phiên đăng nhập trên server chứ không tin ID từ client gửi lên.
 */
@Service
public class DepartmentHeadAccessService {
    private final JdbcTemplate jdbc;
    /** Khởi tạo service với JdbcTemplate để truy vấn trực tiếp quyền tài khoản từ CSDL. */
    public DepartmentHeadAccessService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @org.springframework.beans.factory.annotation.Autowired private PersonnelScopeService personnelScope;
    /**
     * Chức năng: Kiểm tra người dùng hiện tại có quyền xem thông tin nhân sự hay không (dạng boolean, không ném lỗi).
     * Đầu vào: principal (thông tin người dùng đã xác thực từ Spring Security).
     * Xử lý & Kết quả: Xác nhận khớp tài khoản trong PersonnelScopeService; trả về true nếu là Trưởng phòng đương nhiệm hoặc đạt chuẩn requireManager, ngược lại trả về false.
     */
    public boolean canReadPersonnel(Principal principal) {
        if(principal==null)return false;
        var actor=PersonnelScopeService.current();
        // Đảm bảo thông tin phiên trong thread-local khớp đúng với Principal hiện tại
        if(actor==null||!actor.username().equals(principal.getName()))return false;
        if(personnelScope.isCurrentHead())return true;
        try {requireManager(principal);return true;}catch(ResponseStatusException denied){return false;}
    }
    /**
     * Chức năng: Yêu cầu quyền đọc hồ sơ nhân sự và trả về ID tài khoản hợp lệ.
     * Đầu vào: principal (phiên đăng nhập hiện tại).
     * Xử lý & Kết quả: Trả về accountId ngay nếu là Trưởng phòng đương nhiệm; nếu không thì kiểm tra quyền quản lý qua requireManager().
     */
    public Long requireReader(Principal principal) {
        var actor=PersonnelScopeService.current();
        if(actor!=null&&principal!=null&&actor.username().equals(principal.getName())&&personnelScope.isCurrentHead())return actor.accountId();
        return requireManager(principal);
    }

    /**
     * Chức năng: Xác thực bắt buộc người dùng phải là quản lý nhân sự hợp lệ (ADMIN hoặc HR có quyền EMPLOYEE_MANAGE).
     * Đầu vào: principal (đối tượng Principal hoặc Authentication của Spring Security).
     * Xử lý & Kết quả: Truy vấn bảng accounts, employees, roles và role_permissions bằng JdbcTemplate; trả về account_id nếu hợp lệ, hoặc ném 401/403.
     */
    public Long requireManager(Principal principal) {
        // Từ chối nếu chưa đăng nhập
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Cần đăng nhập để quản lý nhân sự");
        }
        String username;
        // Trích xuất username từ Authentication (bỏ qua tài khoản ẩn danh) hoặc Principal chuẩn
        if (principal instanceof Authentication authentication) {
            if (!authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Cần đăng nhập để quản lý nhân sự");
            }
            username = authentication.getPrincipal() instanceof AuthenticatedAccount account
                    ? account.username()
                    : authentication.getName();
        } else {
            username = principal.getName();
        }
        // Kiểm tra username không rỗng trước khi truy vấn CSDL
        if (username == null || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Cần đăng nhập để quản lý nhân sự");
        }
        // Truy vấn kiểm tra tài khoản đang hoạt động, nhân viên còn làm việc (DANG_LAM), vai trò ADMIN/HR và có quyền EMPLOYEE_MANAGE
        var ids = jdbc.queryForList("""
            SELECT a.account_id FROM dbo.accounts a
            JOIN dbo.employees e ON e.employee_id=a.employee_id
            JOIN dbo.roles r ON r.role_id=a.role_id
            WHERE a.username=? AND a.is_active=1 AND e.employment_status='DANG_LAM'
              AND r.role_code IN ('ADMIN','HR')
              AND EXISTS (SELECT 1 FROM dbo.role_permissions rp
                JOIN dbo.permissions p ON p.permission_id=rp.permission_id
                WHERE rp.role_id=r.role_id AND p.permission_code='EMPLOYEE_MANAGE')
            """, Long.class, username);
        // Ném lỗi 403 Forbidden nếu không tìm thấy đúng 1 tài khoản quản lý đủ điều kiện
        if (ids.size() != 1) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền quản lý nhân sự");
        }
        return ids.get(0);
    }
}
