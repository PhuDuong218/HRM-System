package com.hrm.service;

import com.hrm.security.AuthenticatedAccount;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Verify live DB account and HR's effective department scope; never trust
 * client supplied role/identity.
 */
/**
 * Service kiểm tra phân quyền động cho các thao tác nghiệp vụ tăng ca (OT).
 * Luôn đối chiếu tài khoản hoạt động, quyền RBAC và phạm vi phòng ban HR trực tiếp trong CSDL,
 * không tin tưởng tuyệt đối thông tin vai trò từ client hoặc JWT.
 * Gắn {@link org.springframework.stereotype.Service @Service} để Spring quản lý ở tầng nghiệp vụ.
 */
@Service
public class OvertimePermissionService {
    private final JdbcTemplate db;

    /**
     * Khởi tạo service phân quyền OT với {@code JdbcTemplate} để truy vấn CSDL.
     */
    public OvertimePermissionService(JdbcTemplate db) {
        this.db = db;
    }

    /**
     * SQL predicate for viewing work in the effective department scope of the
     * HR account bound to the single '?'. Mutations have separate checks.
     */
    /**
     * Chức năng: Tạo điều kiện SQL kiểm tra nhân viên có thuộc phòng ban mà HR đang phụ trách hiệu lực tại ngày xét hay không.
     * Đầu vào: biểu thức SQL cột mã nhân viên ({@code employeeIdExpr}) và biểu thức ngày ({@code dateExpr}).
     * Xử lý & Kết quả: Trả về đoạn điều kiện {@code EXISTS (...)} chứa đúng 1 tham số {@code ?} để bind {@code hr_account_id}.
     */
    public static String hrScopeExistsSql(String employeeIdExpr, String dateExpr) {
        return "(EXISTS (SELECT 1 FROM dbo.employee_assignments ea "
                + "JOIN dbo.hr_department_scopes hs ON hs.department_id=ea.department_id "
                + "WHERE ea.employee_id=" + employeeIdExpr + " AND hs.hr_account_id=? "
                + "AND ea.effective_from<=" + dateExpr
                + " AND (ea.effective_to IS NULL OR ea.effective_to>" + dateExpr + ") "
                + "AND hs.revoked_at IS NULL AND hs.effective_from<=SYSUTCDATETIME() AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME())))";
    }

    /**
     * Bản ghi chứa thông tin người thao tác đã được xác minh trực tiếp từ CSDL
     * (mã tài khoản, mã nhân viên gắn kèm và mã vai trò).
     */
    public record VerifiedActor(long accountId, Long employeeId, String roleCode) {
    }

    /**
     * Hàm hỗ trợ nội bộ từ chối truy cập với mã lỗi {@code 403 FORBIDDEN}.
     */
    private static void deny() {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "OT permission denied");
    }

    /**
     * Hàm hỗ trợ nội bộ báo dữ liệu người thao tác hoặc nhân viên mục tiêu không hợp lệ ({@code 400 BAD_REQUEST}).
     */
    private static void invalid() {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid OT actor or target");
    }

    /**
     * Chức năng: Xác thực tài khoản đang hoạt động trong CSDL và đối chiếu khớp với phiên đăng nhập.
     * Đầu vào: thông tin tài khoản xác thực ({@code principal}).
     * Xử lý & Kết quả: Truy vấn {@code dbo.accounts} và {@code dbo.roles}; trả về {@link VerifiedActor} nếu khớp,
     * ngược lại ném lỗi {@code 401 UNAUTHORIZED} hoặc {@code 403 FORBIDDEN}.
     */
    public VerifiedActor active(AuthenticatedAccount principal) {
        // Chặn truy cập nếu chưa đăng nhập hoặc thiếu accountId hợp lệ
        if (principal == null || principal.accountId() == null || principal.accountId() <= 0) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        var list = db.query("""
                SELECT a.account_id,a.employee_id,r.role_code FROM dbo.accounts a
                JOIN dbo.roles r ON r.role_id=a.role_id
                WHERE a.account_id=? AND a.is_active=1
                """, (rs, i) -> new VerifiedActor(rs.getLong(1), rs.getObject(2, Long.class), rs.getString(3)),
                principal.accountId());
        if (list.size() != 1) {
            deny();
        }
        VerifiedActor a = list.get(0);
        // Từ chối nếu vai trò hoặc mã nhân viên trong token bị sai lệch so với dữ liệu hiện tại trong CSDL
        if (!a.roleCode().equals(principal.roleCode()) ||
                (a.employeeId() == null ? principal.employeeId() != null
                        : !a.employeeId().equals(principal.employeeId())))
            deny();
        return a;
    }

    /**
     * Enforce live RBAC, not only JWT role claims. ADMIN's global business scope
     * does not eliminate the need for an explicitly granted RBAC permission.
     */
    /**
     * Chức năng: Kiểm tra tài khoản đã xác minh có được cấp mã quyền RBAC cụ thể trong CSDL hay không.
     * Đầu vào: {@code actor} đã xác minh và mã quyền ({@code permissionCode}).
     * Xử lý & Kết quả: Truy vấn {@code dbo.role_permissions} và {@code dbo.permissions}; ném {@code 403} nếu thiếu quyền.
     */
    public void requirePermission(VerifiedActor actor, String permissionCode) {
        Long matches = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.accounts a
                JOIN dbo.role_permissions rp ON rp.role_id=a.role_id
                JOIN dbo.permissions p ON p.permission_id=rp.permission_id
                WHERE a.account_id=? AND a.is_active=1 AND p.permission_code=?
                """, Long.class, actor.accountId(), permissionCode);
        if (matches == null || matches == 0)
            deny();
    }

    /**
     * Chức năng: Kiểm tra quyền đọc dữ liệu OT phục vụ tính lương (chỉ cho phép {@code ADMIN} hoặc {@code HR}).
     * Đầu vào: tài khoản đăng nhập ({@code principal}).
     * Xử lý & Kết quả: Xác minh tài khoản hoạt động qua {@link #active} và kiểm tra vai trò, trả về {@link VerifiedActor}.
     */
    public VerifiedActor requirePayrollRead(AuthenticatedAccount principal) {
        VerifiedActor actor = active(principal);
        // READ has no dedicated permission in supplied schema; role and scope are
        // enforced below.
        if (!("ADMIN".equals(actor.roleCode()) || "HR".equals(actor.roleCode())))
            deny();
        return actor;
    }

    /**
     * Chức năng: Kiểm tra quyền tự đăng ký đơn OT cho bản thân.
     * Đầu vào: tài khoản đăng nhập ({@code principal}).
     * Xử lý & Kết quả: Chỉ cho phép vai trò {@code HR} hoặc {@code EMPLOYEE} gắn với một {@code employeeId} hợp lệ
     * và có quyền {@code OVERTIME_REQUEST_CREATE}; trả về {@link VerifiedActor}.
     */
    public VerifiedActor requireSelfRegistration(AuthenticatedAccount principal) {
        var actor = active(principal);

        // Chỉ nhân viên hoặc HR (có hồ sơ nhân viên) mới được tự nộp đơn OT
        if (!("HR".equals(actor.roleCode())
                || "EMPLOYEE".equals(actor.roleCode()))) {
            deny();
        }

        if (actor.employeeId() == null || actor.employeeId() <= 0) {
            deny();
        }
        requirePermission(actor, "OVERTIME_REQUEST_CREATE");
        return actor;
    }

    /**
     * Chức năng: Kiểm tra quyền phê duyệt/từ chối đơn OT của nhân viên tại ngày OT tương ứng.
     * Đầu vào: {@code principal}, mã nhân viên nộp đơn ({@code targetEmployeeId}), ngày OT ({@code otDate}).
     * Xử lý & Kết quả: Ủy quyền cho {@link #requireAction} với quyền {@code OVERTIME_APPROVE}.
     */
    public VerifiedActor requireApprove(AuthenticatedAccount principal, long targetEmployeeId, LocalDate otDate) {
        return requireAction(principal, targetEmployeeId, otDate, null, false, "OVERTIME_APPROVE");
    }

    /**
     * Record actual time, resolve overflow, cancel an approved request: same actors
     * as approval.
     */
    /**
     * Chức năng: Kiểm tra quyền thao tác nghiệp vụ sau duyệt (ghi nhận giờ thực tế, xử lý vượt khung, hủy đơn đã duyệt).
     * Đầu vào: {@code principal}, {@code targetEmployeeId}, {@code otDate}.
     * Xử lý & Kết quả: Ủy quyền cho {@link #requireAction} với quyền {@code OVERTIME_APPROVE}.
     */
    public VerifiedActor requireOperate(AuthenticatedAccount principal, long targetEmployeeId, LocalDate otDate) {
        return requireAction(principal, targetEmployeeId, otDate, null, false, "OVERTIME_APPROVE");
    }

    /**
     * Chức năng: Kiểm tra quyền hủy một đơn OT đã được duyệt.
     * Đầu vào: {@code principal}, {@code targetEmployeeId}, {@code otDate}.
     * Xử lý & Kết quả: Ủy quyền cho {@link #requireAction} với quyền {@code OVERTIME_APPROVE}.
     */
    public VerifiedActor requireCancelApproved(AuthenticatedAccount principal, long targetEmployeeId,
            LocalDate otDate) {
        return requireAction(principal, targetEmployeeId, otDate, null, false, "OVERTIME_APPROVE");
    }

    /**
     * Chức năng: Kiểm tra quyền xem xét và xử lý phần OT làm vượt khung đăng ký.
     * Đầu vào: {@code principal}, {@code targetEmployeeId}, {@code otDate}.
     * Xử lý & Kết quả: Ủy quyền cho {@link #requireAction} với quyền {@code OVERTIME_APPROVE}.
     */
    public VerifiedActor requireOverflowReview(AuthenticatedAccount principal, long targetEmployeeId,
            LocalDate otDate) {
        return requireAction(principal, targetEmployeeId, otDate, null, false, "OVERTIME_APPROVE");
    }

    /** Owner-only actions (edit/cancel own pending request). */
    /**
     * Chức năng: Kiểm tra quyền chủ sở hữu đối với đơn OT (chỉ chính chủ được sửa/hủy đơn đang chờ duyệt).
     * Đầu vào: {@code principal} và mã nhân viên sở hữu đơn ({@code targetEmployeeId}).
     * Xử lý & Kết quả: Kiểm tra trùng khớp {@code employeeId}, quy tắc {@link OvertimeAuthorizationRules#canRegister}
     * và quyền RBAC {@code OVERTIME_REQUEST_CREATE}; trả về {@link VerifiedActor}.
     */
    public VerifiedActor requireOwner(AuthenticatedAccount principal, long targetEmployeeId) {
        VerifiedActor actor = active(principal);
        if (!OvertimeAuthorizationRules.canRegister(actor.roleCode()) || actor.employeeId() == null
                || actor.employeeId() != targetEmployeeId)
            deny();
        requirePermission(actor, "OVERTIME_REQUEST_CREATE");
        return actor;
    }

    /**
     * Chức năng: Kiểm tra quyền xem thông tin đơn OT (chính chủ, {@code ADMIN}, hoặc {@code HR} đúng phạm vi phòng ban).
     * Đầu vào: {@code principal}, {@code targetEmployeeId}, {@code otDate}.
     * Xử lý & Kết quả: Kiểm tra tự xem, quyền {@code ADMIN} hoặc kiểm tra phạm vi HR qua {@link #inHrScope}
     * và {@link OvertimeAuthorizationRules#canView}; trả về {@link VerifiedActor}.
     */
    public VerifiedActor requireView(AuthenticatedAccount principal, long targetEmployeeId, LocalDate otDate) {
        VerifiedActor actor = active(principal);
        // READ has no dedicated permission in supplied schema; role and scope are
        // enforced below.
        if (actor.employeeId() != null && actor.employeeId() == targetEmployeeId
                && OvertimeAuthorizationRules.canRegister(actor.roleCode()))
            return actor;
        if ("ADMIN".equals(actor.roleCode()))
            return actor;
        String targetRole = roleOfEmployee(targetEmployeeId);
        boolean scoped = "HR".equals(actor.roleCode()) && inHrScope(actor.accountId(), targetEmployeeId, otDate);
        if (!OvertimeAuthorizationRules.canView(actor.roleCode(), targetRole, actor.employeeId(), targetEmployeeId,
                scoped))
            deny();
        return actor;
    }

    /**
     * Chức năng: Kiểm tra quyền xác nhận giờ OT thực tế, đảm bảo tách biệt người duyệt và người xác nhận khi cần.
     * Đầu vào: {@code principal}, {@code targetEmployeeId}, {@code otDate}, mã tài khoản người đã duyệt đơn ({@code approverAccountId}).
     * Xử lý & Kết quả: Ủy quyền cho {@link #requireAction} với {@code confirming = true} và quyền {@code OVERTIME_APPROVE}.
     */
    public VerifiedActor requireConfirm(AuthenticatedAccount principal, long targetEmployeeId, LocalDate otDate,
            long approverAccountId) {
        return requireAction(principal, targetEmployeeId, otDate, approverAccountId, true, "OVERTIME_APPROVE");
    }

    /**
     * Chức năng: Hàm lõi kiểm tra đầy đủ quyền hạn cho các hành động duyệt, xác nhận thực tế, hủy hoặc xử lý vượt khung.
     * Đầu vào: {@code principal}, mã nhân viên mục tiêu ({@code target}), ngày OT ({@code date}),
     * tài khoản đã duyệt ({@code approver}), cờ {@code confirming} và {@code permissionCode}.
     * Xử lý & Kết quả: Xác thực tài khoản, kiểm tra RBAC, chặn tự xử lý đơn của chính mình, xử lý trường hợp {@code ADMIN}
     * hoặc {@code HR} đúng phạm vi phòng ban rồi trả về {@link VerifiedActor}.
     */
    private VerifiedActor requireAction(AuthenticatedAccount principal, long target, LocalDate date, Long approver,
            boolean confirming, String permissionCode) {
        if (target <= 0 || date == null)
            invalid();
        VerifiedActor actor = active(principal);
        requirePermission(actor, permissionCode);
        String targetRole = roleOfEmployee(target);
        if (!OvertimeAuthorizationRules.isEligibleApplicant(targetRole))
            deny();
        // Không cho phép tự duyệt hoặc tự xác nhận đơn OT của chính mình
        if(java.util.Objects.equals(actor.employeeId(),target))deny();
        if ("ADMIN".equals(actor.roleCode())) {
            // Nếu ADMIN xác nhận lại chính đơn mình đã duyệt: chỉ hợp lệ khi hệ thống chỉ có đúng 1 ADMIN đang hoạt động
            if(confirming && java.util.Objects.equals(approver,actor.accountId())){
                Long admins=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.accounts a JOIN dbo.roles r ON r.role_id=a.role_id WHERE a.is_active=1 AND r.role_code='ADMIN'",Long.class);
                if(admins==null||admins!=1L)deny();
                return actor;
            }
            // ADMIN manages other employees' OT; ADMIN never registers or accrues OT.
            boolean ok = confirming
                    ? OvertimeAuthorizationRules.canConfirm("ADMIN", targetRole, actor.employeeId(), target, approver,
                            actor.accountId(), false)
                    : OvertimeAuthorizationRules.canApprove("ADMIN", targetRole, actor.employeeId(), target, false);
            if (!ok)
                deny();
            return actor;
        }
        // Với HR, bắt buộc nhân viên mục tiêu phải thuộc phòng ban HR quản lý tại ngày làm OT
        boolean scoped = "HR".equals(actor.roleCode()) && inHrScope(actor.accountId(), target, date);
        boolean authorized = confirming
                ? OvertimeAuthorizationRules.canConfirm(actor.roleCode(), targetRole, actor.employeeId(), target,
                        approver, actor.accountId(), scoped)
                : OvertimeAuthorizationRules.canApprove(actor.roleCode(), targetRole, actor.employeeId(), target,
                        scoped);
        if (!authorized)
            deny();
        return actor;
    }

    /**
     * Chức năng: Tra cứu mã vai trò ưu tiên cao nhất ({@code ADMIN} > {@code HR} > vai trò khác) của nhân viên đang hoạt động.
     * Đầu vào: mã nhân viên ({@code employeeId}).
     * Xử lý & Kết quả: Truy vấn {@code dbo.accounts} và {@code dbo.roles}, trả về mã vai trò hoặc {@code null}.
     */
    public String roleOfEmployee(long employeeId) {
        return db.query("""
                SELECT r.role_code FROM dbo.accounts a JOIN dbo.roles r ON r.role_id=a.role_id
                WHERE a.employee_id=? AND a.is_active=1 ORDER BY CASE r.role_code WHEN 'ADMIN' THEN 0 WHEN 'HR' THEN 1 ELSE 2 END
                """, rs -> rs.next() ? rs.getString(1) : null, employeeId);
    }

    /**
     * Chức năng: Kiểm tra nhân viên mục tiêu có nằm trong phạm vi phòng ban hiệu lực của tài khoản HR tại ngày {@code date} hay không.
     * Đầu vào: mã tài khoản HR ({@code accountId}), mã nhân viên ({@code targetEmployeeId}) và ngày xét ({@code date}).
     * Xử lý & Kết quả: Đối chiếu {@code dbo.hr_department_scopes} và {@code dbo.employee_assignments}, trả về {@code true} nếu hợp lệ.
     */
    private boolean inHrScope(long accountId, long targetEmployeeId, LocalDate date) {
        Long count = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.hr_department_scopes hs
                JOIN dbo.employee_assignments ta ON ta.department_id=hs.department_id
                WHERE hs.hr_account_id=? AND ta.employee_id=?
                  AND hs.revoked_at IS NULL AND hs.effective_from<=SYSUTCDATETIME() AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME())
                  AND ta.effective_from<=? AND (ta.effective_to IS NULL OR ta.effective_to>?)
                """, Long.class, accountId, targetEmployeeId, date, date);
        return count != null && count > 0;
    }
}
