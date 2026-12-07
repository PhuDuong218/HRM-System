package com.hrm.service;

import com.hrm.dto.WorkTimeDTOs.ScheduleInput;
import com.hrm.dto.WorkTimeDTOs.ScheduleView;
import com.hrm.security.AuthenticatedAccount;
import java.sql.Timestamp;
import java.util.Objects;
import java.time.LocalDateTime;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service kiểm tra phân quyền (RBAC) khi tạo hoặc cập nhật lịch làm việc, chạy trong giao dịch scheduleTransactionManager.
 * Đánh dấu @Service để Spring quản lý, thực hiện khóa đọc (HOLDLOCK) trực tiếp trên CSDL nhằm tránh sai lệch quyền do thay đổi đồng thời.
 */
/**
 * RBAC for schedule writes. Called inside scheduleTransactionManager
 * transactions.
 */
@Service
public class ScheduleWritePermissionService {
    @org.springframework.beans.factory.annotation.Autowired(required=false) private DepartmentWorkspaceAccess headAccess;
    private final JdbcTemplate db;

    /**
     * Khởi tạo service phân quyền ghi lịch làm việc với JdbcTemplate.
     */
    public ScheduleWritePermissionService(JdbcTemplate db) {
        this.db = db;
    }

    /**
     * Chức năng: Kiểm tra quyền tạo mới lịch làm việc cho nhân viên tại thời điểm bắt đầu ca.
     * Đầu vào: Tài khoản thao tác, mã nhân viên và thời gian bắt đầu ca dự kiến.
     * Xử lý & Kết quả: Ủy quyền cho hàm requireAt kiểm tra hợp lệ và phạm vi quản lý.
     */
    public void requireCreate(AuthenticatedAccount actor, long employeeId, LocalDateTime start) {
        requireAt(actor, employeeId, start);
    }

    /**
     * Chức năng: Kiểm tra quyền cập nhật lịch làm việc hiện có.
     * Đầu vào: Tài khoản thao tác, thông tin lịch cũ (previous) và dữ liệu lịch mới (next).
     * Xử lý & Kết quả: Ngăn đổi chủ sở hữu lịch (409 CONFLICT) và kiểm tra quyền trên cả mốc thời gian cũ lẫn mốc thời gian mới nếu có thay đổi.
     */
    public void requireUpdate(AuthenticatedAccount actor, ScheduleView previous, ScheduleInput next) {
        // Không cho phép chuyển lịch làm việc của nhân viên này sang nhân viên khác
        if (previous.employeeId() != next.employeeId()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không được đổi chủ lịch");
        }
        requireAt(actor, previous.employeeId(), previous.plannedStart());
        if (!previous.plannedStart().equals(next.plannedStart())) {
            requireAt(actor, next.employeeId(), next.plannedStart());
        }
    }

    /**
     * Chức năng: Xác thực quyền ghi lịch tại một thời điểm cụ thể dựa trên trạng thái tài khoản, nhân viên và phạm vi phòng ban.
     * Đầu vào: Tài khoản thao tác, mã nhân viên và thời điểm bắt đầu ca.
     * Xử lý & Kết quả: Truy vấn khóa HOLDLOCK kiểm tra vai trò ADMIN/HR/Trưởng phòng, trạng thái đang làm việc của nhân viên và phạm vi hr_department_scopes; ném 403 nếu không đạt.
     */
    private void requireAt(AuthenticatedAccount actor, long employeeId, LocalDateTime start) {
        // Từ chối ngay nếu thiếu thông tin xác thực hoặc thời gian bắt đầu ca
        if (actor == null || actor.accountId() == null || actor.roleCode() == null || start == null) {
            deny();
        }
        // Read and retain shared locks until transaction commit. Do not trust a JWT
        // role alone.
        var actual = db.query("""
                SELECT r.role_code, a.employee_id FROM dbo.accounts a WITH (HOLDLOCK)
                JOIN dbo.roles r ON r.role_id=a.role_id
                WHERE a.account_id=? AND a.is_active=1
                """, (rs, row) -> new ActorRole(rs.getString(1), rs.getObject(2, Long.class)), actor.accountId());
        // Đối chiếu tài khoản còn hoạt động và khớp hoàn toàn vai trò/nhân viên với JWT
        if (actual.size() != 1 || !actual.get(0).roleCode().equals(actor.roleCode())
                || !Objects.equals(actual.get(0).employeeId(), actor.employeeId())) {
            deny();
        }
        String role = actual.get(0).roleCode();
        // Nếu là Trưởng phòng (EMPLOYEE có headAccess), ủy quyền kiểm tra phạm vi phòng ban phụ trách
        if(role.equals("EMPLOYEE")&&headAccess!=null){headAccess.employee(actor,employeeId,start.toLocalDate(),true);return;}
        if (!role.equals("ADMIN") && !role.equals("HR"))
            deny();

        // No new/ordinary edited schedules for resigned employees, or before hiring.
        Long eligible = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.employees e WITH (HOLDLOCK)
                WHERE e.employee_id=? AND e.employment_status='DANG_LAM'
                  AND e.termination_date IS NULL AND e.hire_date <= CAST(? AS date)
                """, Long.class, employeeId, Timestamp.valueOf(start));
        // Chỉ cho phép xếp lịch cho nhân viên đang làm việc và ngày ca >= ngày vào làm
        if (eligible == null || eligible != 1L)
            deny();
        if (role.equals("ADMIN"))
            return;

        // HR may only manage employees with an active EMPLOYEE account.
        Long isEmployee = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.accounts a WITH (HOLDLOCK)
                JOIN dbo.roles r ON r.role_id=a.role_id
                WHERE a.employee_id=? AND a.is_active=1 AND r.role_code='EMPLOYEE'
                """, Long.class, employeeId);
        // HR chỉ được phép quản lý lịch của tài khoản mang vai trò EMPLOYEE đang hoạt động
        if (isEmployee == null || isEmployee != 1L)
            deny();

        // effective_to is exclusive; UTC scope validity is evaluated on SQL Server.
        // HOLDLOCK holds read/range locks until the write transaction commits,
        // preventing concurrent scope revocation from invalidating the permission
        // mid-write.
        Long scoped = db.queryForObject("""
                SELECT COUNT_BIG(*)
                FROM dbo.employee_assignments ea WITH (HOLDLOCK)
                JOIN dbo.hr_department_scopes hs WITH (HOLDLOCK)
                  ON hs.department_id=ea.department_id
                WHERE ea.employee_id=?
                  AND ea.effective_from<=CAST(? AS date)
                  AND (ea.effective_to IS NULL OR ea.effective_to>CAST(? AS date))
                  AND hs.hr_account_id=? AND hs.revoked_at IS NULL
                  AND hs.effective_from<=SYSUTCDATETIME()
                  AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME())
                """, Long.class, employeeId, Timestamp.valueOf(start), Timestamp.valueOf(start), actor.accountId());
        // Kiểm tra HR có được phân quyền phụ trách phòng ban của nhân viên tại ngày làm việc hay không
        if (scoped == null || scoped < 1L)
            deny();
    }

    /** Record nội bộ lưu cặp vai trò và mã nhân viên thực tế truy vấn từ CSDL. */
    private record ActorRole(String roleCode, Long employeeId) {
    }

    /**
     * Chức năng: Ném ngoại lệ 403 FORBIDDEN khi không đủ quyền quản lý lịch làm việc.
     */
    private static void deny() {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền quản lý lịch");
    }
}
