package com.hrm.service;

import java.security.Principal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Identity comes exclusively from the authenticated Principal installed by the login module.
 * Service xác thực danh tính và kiểm tra quyền nghiệp vụ nhân sự dựa trên {@link Principal} từ phiên đăng nhập.
 * {@code @Service}: đánh dấu bean tầng dịch vụ bảo mật/phân quyền nhân sự.
 */
@Service
public class PersonnelAccessService {
    /** Bản ghi bất biến chứa thông tin người thao tác hiện tại: mã tài khoản, mã nhân viên và mã vai trò. */
    public record Actor(long accountId,long employeeId,String role) {}
    private final JdbcTemplate jdbc;
    private final DepartmentHeadAccessService managers;
    /** Khởi tạo service với {@link JdbcTemplate} và dịch vụ kiểm tra quyền trưởng bộ phận/quản lý. */
    public PersonnelAccessService(JdbcTemplate jdbc,DepartmentHeadAccessService managers) { this.jdbc=jdbc;this.managers=managers; }
    /**
     * Chức năng: Xác định thông tin {@link Actor} hợp lệ từ người dùng đang đăng nhập.
     * Đầu vào: {@code principal} phiên xác thực hiện tại.
     * Xử lý & Kết quả: Kiểm tra tài khoản đang kích hoạt ({@code is_active = 1}) và nhân viên đang làm việc ({@code DANG_LAM}); ném 401/403 nếu không hợp lệ.
     */
    public Actor actor(Principal principal) {
        // Từ chối truy cập nếu chưa đăng nhập hoặc tài khoản/nhân viên không còn hiệu lực
        if(principal==null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Cần đăng nhập");
        var actors=jdbc.query("""
            SELECT a.account_id,a.employee_id,r.role_code FROM dbo.accounts a
            JOIN dbo.roles r ON r.role_id=a.role_id JOIN dbo.employees e ON e.employee_id=a.employee_id
            WHERE a.username=? AND a.is_active=1 AND e.employment_status='DANG_LAM'
            """,(r,n)->new Actor(r.getLong(1),r.getLong(2),r.getString(3)),principal.getName());
        if(actors.size()!=1) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Tài khoản không còn quyền truy cập");
        return actors.get(0);
    }
    /**
     * Chức năng: Yêu cầu người gọi phải có tư cách quản lý hợp lệ trước khi trả về {@link Actor}.
     * Đầu vào: {@code principal} phiên đăng nhập.
     * Xử lý & Kết quả: Gọi {@link DepartmentHeadAccessService#requireManager} để kiểm tra quyền quản lý và trả về thông tin {@link Actor}.
     */
    public Actor manager(Principal principal) { managers.requireManager(principal);return actor(principal); }
    /**
     * Chức năng: Kiểm tra người dùng vừa là quản lý vừa sở hữu quyền phê duyệt đơn từ ({@code REQUEST_APPROVE}).
     * Đầu vào: {@code principal} phiên đăng nhập.
     * Xử lý & Kết quả: Truy vấn bảng phân quyền theo vai trò tài khoản; ném 403 {@code FORBIDDEN} nếu thiếu quyền duyệt đơn.
     */
    public Actor approver(Principal principal) {
        Actor a=manager(principal);
        Integer count=jdbc.queryForObject("""
            SELECT COUNT(*) FROM dbo.accounts a JOIN dbo.role_permissions rp ON rp.role_id=a.role_id
            JOIN dbo.permissions p ON p.permission_id=rp.permission_id
            WHERE a.account_id=? AND p.permission_code='REQUEST_APPROVE'
            """,Integer.class,a.accountId());
        // Chặn thao tác phê duyệt nếu vai trò của quản lý không được gán quyền REQUEST_APPROVE
        if(count==null||count==0) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Thiếu quyền REQUEST_APPROVE");
        return a;
    }
    /**
     * Chức năng: Xác nhận người thao tác là quản lý có vai trò {@code ADMIN} (dành cho các cấu hình chính sách hệ thống).
     * Đầu vào: {@code principal} phiên đăng nhập.
     * Xử lý & Kết quả: Kiểm tra vai trò {@code ADMIN}, ném 403 {@code FORBIDDEN} nếu không phải quản trị viên.
     */
    public Actor admin(Principal principal) {
        Actor a=manager(principal);
        // Chỉ tài khoản vai trò ADMIN mới được phép cấu hình chính sách nhân sự
        if(!"ADMIN".equals(a.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Chỉ ADMIN được cấu hình chính sách");
        return a;
    }
    /**
     * Chức năng: Kiểm tra người dùng có phải chính chủ nhân viên hoặc là cấp quản lý được phép xem/xử lý hồ sơ.
     * Đầu vào: {@code principal} phiên đăng nhập và {@code employeeId} mục tiêu.
     * Xử lý & Kết quả: Nếu người gọi không trùng {@code employeeId} thì bắt buộc phải vượt qua kiểm tra quyền quản lý; trả về {@link Actor}.
     */
    public Actor ownerOrManager(Principal principal,long employeeId) {
        // Nếu truy cập hồ sơ của người khác thì yêu cầu phải có quyền quản lý
        Actor a=actor(principal); if(a.employeeId()!=employeeId) manager(principal);return a;
    }
}
