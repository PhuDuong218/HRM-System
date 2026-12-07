package com.hrm.service;

import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service kiểm tra phân quyền mức nghiệp vụ cho các thao tác chấm công:
 * xác thực tài khoản thao tác, quyền theo vai trò, nguyên tắc tách bạch nhiệm vụ
 * (không tự thao tác công của chính mình) và phạm vi phòng ban của HR tại ngày làm việc.
 *
 * @Service: Đánh dấu bean tầng nghiệp vụ trong Spring.
 */
/**
 * Service-level authorization: caller must provide a trusted actor account id.
 */
@Service
public class AttendancePermissionService {
    /** Mã quyền quản lý, bổ sung và điều chỉnh chấm công. */
    public static final String MANAGE = "ATTENDANCE_MANAGE";
    /** Mã quyền xác nhận chốt công. */
    public static final String CONFIRM = "ATTENDANCE_CONFIRM";
    /** Mã quyền hủy xác nhận công. */
    public static final String UNCONFIRM = "ATTENDANCE_UNCONFIRM";

    /**
     * Record lưu thông tin tài khoản thực hiện thao tác: mã tài khoản, mã nhân viên gắn kèm và mã vai trò.
     */
    public record Actor(long accountId, Long employeeId, String roleCode) {
    }

    private final JdbcTemplate db;
    private static final RowMapper<Actor> ACTOR_MAPPER = (rs, n) -> new Actor(
            rs.getLong("account_id"), rs.getObject("employee_id", Long.class), rs.getString("role_code"));

    /**
     * Chức năng: Khởi tạo service phân quyền chấm công với JdbcTemplate truy vấn CSDL.
     */
    public AttendancePermissionService(JdbcTemplate db) {
        this.db = db;
    }

    /**
     * Chức năng: Xác thực tài khoản thao tác có đang hoạt động, thuộc vai trò ADMIN/HR
     *            và sở hữu đúng mã quyền chấm công yêu cầu hay không.
     * Đầu vào: accountId (ID tài khoản thực hiện), permissionCode (mã quyền cần kiểm tra).
     * Xử lý & Kết quả: Kiểm tra đầu vào (400 nếu sai), truy vấn tài khoản/vai trò/quyền với HOLDLOCK,
     *                  từ chối (403) nếu không đủ điều kiện; trả về thông tin Actor nếu hợp lệ.
     */
    public Actor requirePermission(long accountId, String permissionCode) {
        // Kiểm tra tính hợp lệ của mã tài khoản và mã quyền trước khi truy vấn CSDL
        if (accountId <= 0 || !isKnownPermission(permissionCode))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid actor or permission");
        var matches = db.query("""
                SELECT a.account_id, a.employee_id, r.role_code
                FROM dbo.accounts a WITH (HOLDLOCK)
                JOIN dbo.roles r ON r.role_id=a.role_id
                WHERE a.account_id=? AND a.is_active=1
                """, ACTOR_MAPPER, accountId);
        if (matches.size() != 1)
            deny();
        Actor actor = matches.get(0);
        // Chỉ cho phép vai trò ADMIN hoặc HR thực hiện các thao tác quản trị chấm công
        if (!("ADMIN".equals(actor.roleCode()) || "HR".equals(actor.roleCode())))
            deny();
        // Tài khoản HR bắt buộc phải liên kết với một hồ sơ nhân viên hợp lệ
        if ("HR".equals(actor.roleCode()) && (actor.employeeId() == null || actor.employeeId() <= 0))
            deny();
        Long grants = db.queryForObject("""
                SELECT COUNT_BIG(*)
                FROM dbo.accounts a WITH (HOLDLOCK)
                JOIN dbo.role_permissions rp WITH (HOLDLOCK) ON rp.role_id=a.role_id
                JOIN dbo.permissions p WITH (HOLDLOCK) ON p.permission_id=rp.permission_id
                WHERE a.account_id=? AND a.is_active=1 AND p.permission_code=?
                """, Long.class, accountId, permissionCode);
        // Đảm bảo vai trò của tài khoản thực sự được cấp mã quyền tương ứng
        if (grants == null || grants != 1L)
            deny();
        return actor;
    }

    /**
     * Chức năng: Kiểm tra toàn diện quyền thao tác chấm công của người thực hiện lên một nhân viên tại ngày làm việc cụ thể.
     * Đầu vào: actorId (ID tài khoản thao tác), targetEmployeeId (ID nhân viên bị tác động),
     *          workDate (ngày làm việc cần đối chiếu lịch sử phòng ban), permissionCode (mã quyền yêu cầu).
     * Xử lý & Kết quả: Gọi requirePermission, chặn tự thao tác công của chính mình, xác minh nhân viên đang làm việc
     *                  (DANG_LAM) và đã nhận việc trước/trong workDate; cho phép ADMIN đi tiếp, còn HR phải có nhân viên
     *                  thuộc tài khoản EMPLOYEE hoạt động và nằm trong phạm vi phòng ban được phân công quản lý tại workDate.
     */
    /** Checks actor at operation time; employee department at workDate. */
    public Actor requireAttendanceAccess(long actorId, long targetEmployeeId, LocalDate workDate,
            String permissionCode) {
        if (targetEmployeeId <= 0 || workDate == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid employee or work date");
        Actor actor = requirePermission(actorId, permissionCode);
        // Separation of duties applies to every management operation,
        // including manual creation and correction, not only confirmation.
        // Compare employee identities, never account_id to employee_id.
        if (actor.employeeId() != null && actor.employeeId() == targetEmployeeId)
            deny();
        // Xác minh nhân viên mục tiêu đang ở trạng thái DANG_LAM và ngày làm việc không trước ngày vào làm
        Long eligible = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.employees e WITH (HOLDLOCK)
                WHERE e.employee_id=? AND e.employment_status='DANG_LAM'
                  AND e.termination_date IS NULL AND e.hire_date<=?
                """, Long.class, targetEmployeeId, workDate);
        if (eligible == null || eligible != 1L)
            deny();
        // ADMIN được quyền thao tác toàn hệ thống; HR phải qua bước kiểm tra tài khoản nhân viên và phạm vi phòng ban
        if ("ADMIN".equals(actor.roleCode()))
            return actor;
        if (!"HR".equals(actor.roleCode()))
            deny();
        Long activeEmployee = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.accounts a WITH (HOLDLOCK)
                JOIN dbo.roles r ON r.role_id=a.role_id
                WHERE a.employee_id=? AND a.is_active=1 AND r.role_code='EMPLOYEE'
                """, Long.class, targetEmployeeId);
        if (activeEmployee == null || activeEmployee != 1L)
            deny();
        // Đối chiếu phòng ban của nhân viên tại workDate với phạm vi phòng ban đang còn hiệu lực của HR
        Long scoped = db.queryForObject("""
                SELECT COUNT_BIG(*)
                FROM dbo.employee_assignments ea WITH (HOLDLOCK)
                JOIN dbo.hr_department_scopes hs WITH (HOLDLOCK) ON hs.department_id=ea.department_id
                WHERE ea.employee_id=? AND ea.effective_from<=?
                  AND (ea.effective_to IS NULL OR ea.effective_to>?)
                  AND hs.hr_account_id=? AND hs.revoked_at IS NULL
                  AND hs.effective_from<=SYSUTCDATETIME()
                  AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME())
                """, Long.class, targetEmployeeId, workDate, workDate, actorId);
        if (scoped == null || scoped < 1L)
            deny();
        return actor;
    }

    /**
     * Chức năng: Kiểm tra mã quyền truyền vào có thuộc danh sách quyền chấm công hợp lệ hay không.
     */
    private static boolean isKnownPermission(String p) {
        return MANAGE.equals(p) || CONFIRM.equals(p) || UNCONFIRM.equals(p);
    }

    /**
     * Chức năng: Hàm hỗ trợ ném lỗi 403 FORBIDDEN khi từ chối quyền thao tác chấm công.
     */
    private static void deny() {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Attendance authorization denied");
    }
}
