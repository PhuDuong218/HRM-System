package com.hrm.service;

import com.hrm.security.AuthenticatedAccount;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Validate shift managers against the current account row, not solely JWT
 * claims.
 * Service kiểm tra phân quyền xem và quản lý danh mục ca làm việc.
 * Đối chiếu trực tiếp trạng thái tài khoản, vai trò và quyền trong cơ sở dữ liệu thay vì chỉ tin cậy thông tin từ JWT.
 * Annotation @Service đánh dấu bean tầng nghiệp vụ trong Spring.
 */
@Service
public class WorkShiftPermissionService {
    private final JdbcTemplate db;

    /**
     * Khởi tạo WorkShiftPermissionService với JdbcTemplate để truy vấn thông tin tài khoản và quyền hạn.
     */
    public WorkShiftPermissionService(JdbcTemplate db) {
        this.db = db;
    }

    /**
     * Chức năng: Kiểm tra quyền xem danh mục ca làm việc của người dùng hiện tại.
     * Đầu vào: actor (thông tin tài khoản đã xác thực từ phiên đăng nhập).
     * Xử lý & Kết quả: Gọi verifyAccount(actor) để xác minh tài khoản đang hoạt động và thuộc vai trò hợp lệ; ném 403 FORBIDDEN nếu không đạt.
     */
    public void requireView(AuthenticatedAccount actor) {
        verifyAccount(actor);
    }

    /**
     * Chức năng: Kiểm tra quyền quản lý (tạo/sửa/khóa/xóa) danh mục ca làm việc.
     * Đầu vào: actor (thông tin tài khoản đã xác thực).
     * Xử lý & Kết quả: Xác minh tài khoản qua verifyAccount(actor); cho phép ngay nếu là ADMIN, hoặc kiểm tra quyền WORK_SHIFT_MANAGE trong bảng role_permissions nếu là HR; ném 403 FORBIDDEN nếu thiếu quyền.
     */
    public void requireManage(AuthenticatedAccount actor) {
        verifyAccount(actor);
        // Vai trò ADMIN có toàn quyền quản lý danh mục ca mà không cần kiểm tra quyền chi tiết
        if ("ADMIN".equals(actor.roleCode()))
            return;
        // Truy vấn DB kiểm tra tài khoản HR có được gán mã quyền WORK_SHIFT_MANAGE hay không
        Long granted = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.accounts a
                JOIN dbo.role_permissions rp ON rp.role_id=a.role_id
                JOIN dbo.permissions p ON p.permission_id=rp.permission_id
                WHERE a.account_id=? AND a.is_active=1 AND p.permission_code='WORK_SHIFT_MANAGE'
                """, Long.class, actor.accountId());
        if (granted == null || granted == 0)
            deny();
    }

    /**
     * Chức năng: Xác thực chéo tài khoản đăng nhập với dữ liệu thực tế hiện hành trong bảng accounts và roles.
     * Đầu vào: actor (thông tin tài khoản từ token xác thực).
     * Xử lý & Kết quả: Truy vấn DB với HOLDLOCK để kiểm tra tài khoản còn active, khớp roleCode/employeeId và thuộc vai trò ADMIN hoặc HR; từ chối (403) nếu sai lệch.
     */
    private void verifyAccount(AuthenticatedAccount actor) {
        // Từ chối ngay nếu thông tin xác thực đầu vào bị thiếu
        if (actor == null || actor.accountId() == null || actor.roleCode() == null)
            deny();
        List<ActorRole> rows = db.query("""
                SELECT r.role_code, a.employee_id
                FROM dbo.accounts a WITH (HOLDLOCK)
                JOIN dbo.roles r ON r.role_id = a.role_id
                WHERE a.account_id = ? AND a.is_active = 1
                """, (rs, row) -> new ActorRole(rs.getString(1), rs.getObject(2, Long.class)), actor.accountId());
        // Đảm bảo vai trò và mã nhân viên trong token khớp hoàn toàn với bản ghi tài khoản đang hoạt động trong DB
        if (rows.size() != 1 || !rows.get(0).role().equals(actor.roleCode())
                || !Objects.equals(rows.get(0).employeeId(), actor.employeeId()))
            deny();
        // Chỉ cho phép vai trò ADMIN hoặc HR thao tác với danh mục ca làm việc
        if (!rows.get(0).role().equals("ADMIN") && !rows.get(0).role().equals("HR"))
            deny();
    }

    /**
     * Record nội bộ lưu cặp mã vai trò và mã nhân viên đọc từ cơ sở dữ liệu khi xác thực quyền.
     */
    private record ActorRole(String role, Long employeeId) {
    }

    /**
     * Chức năng: Ném ngoại lệ từ chối truy cập khi người dùng không đủ quyền quản lý ca.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Ném ResponseStatusException mã HTTP 403 FORBIDDEN.
     */
    private static void deny() {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền quản lý danh mục ca");
    }
}
