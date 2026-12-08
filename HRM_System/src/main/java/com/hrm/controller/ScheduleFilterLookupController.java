package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Read-only helpers for the schedules filter. No writes or schema changes. */
/**
 * Controller cung cấp các API tra cứu chỉ đọc phục vụ bộ lọc lịch làm việc (phòng ban, nhân viên).
 * Chỉ sử dụng JdbcTemplate để đọc dữ liệu, không thực hiện ghi hay thay đổi cấu trúc dữ liệu.
 * Đánh dấu @RestController để tự động tuần tự hóa dữ liệu trả về dạng JSON.
 */
@RestController
public class ScheduleFilterLookupController {
    private final JdbcTemplate db;

    /**
     * Chức năng: Khởi tạo controller tra cứu bộ lọc lịch làm việc.
     * Đầu vào: JdbcTemplate db dùng để thực thi câu truy vấn SQL trực tiếp.
     */
    public ScheduleFilterLookupController(JdbcTemplate db) {
        this.db = db;
    }

    /**
     * Chức năng: Kiểm tra quyền quản lý trước khi cho phép tra cứu bộ lọc lịch.
     * Đầu vào: AuthenticatedAccount actor đại diện cho người dùng đang đăng nhập.
     * Xử lý & Kết quả: Ném lỗi 403 Forbidden nếu tài khoản không có vai trò ADMIN hoặc HR.
     */
    private void requireManagement(AuthenticatedAccount actor) {
        // Chặn truy cập nếu chưa xác thực hoặc không phải vai trò ADMIN / HR
        if (actor == null || actor.accountId() == null || actor.roleCode() == null
                || !("ADMIN".equals(actor.roleCode()) || "HR".equals(actor.roleCode()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền tra cứu lịch quản lý");
        }
    }

    /** DTO dạng record biểu diễn thông tin phòng ban hiển thị trên bộ lọc (ID và tên phòng ban). */
    public record DepartmentOption(long departmentId, String departmentName) {
    }

    /** DTO dạng record trả về mã định danh nhân viên nội bộ (employeeId) sau khi tra cứu theo mã. */
    public record EmployeeResolution(long employeeId) {
    }

    /**
     * Chức năng: GET /api/management/schedules/filter-departments — Lấy danh sách phòng ban dùng cho bộ lọc lịch làm việc.
     * Đầu vào: @AuthenticationPrincipal AuthenticatedAccount actor để xác định vai trò và phạm vi người dùng.
     * Xử lý & Kết quả: ADMIN xem toàn bộ phòng ban; HR chỉ xem các phòng ban được phân quyền phụ trách còn hiệu lực trong bảng hr_department_scopes.
     */
    @GetMapping("/api/management/schedules/filter-departments")
    public List<DepartmentOption> departments(@AuthenticationPrincipal AuthenticatedAccount actor) {
        requireManagement(actor);
        // Tài khoản ADMIN được phép xem danh sách tất cả phòng ban
        if ("ADMIN".equals(actor.roleCode())) {
            return db.query("SELECT department_id,department_name FROM dbo.departments ORDER BY department_name",
                    (rs, i) -> new DepartmentOption(rs.getLong(1), rs.getString(2)));
        }
        // Tài khoản HR chỉ lấy các phòng ban thuộc phạm vi quản lý đang còn hiệu lực
        return db.query("""
                SELECT DISTINCT d.department_id,d.department_name
                FROM dbo.departments d
                JOIN dbo.hr_department_scopes scope ON scope.department_id=d.department_id
                WHERE scope.hr_account_id=? AND scope.revoked_at IS NULL
                  AND scope.effective_from<=SYSUTCDATETIME()
                  AND (scope.effective_to IS NULL OR scope.effective_to>SYSUTCDATETIME())
                ORDER BY d.department_name
                """, (rs, i) -> new DepartmentOption(rs.getLong(1), rs.getString(2)), actor.accountId());
    }

    /**
     * Chức năng: GET /api/management/schedules/resolve-employee — Phân giải mã nhân viên (hoặc ID số) thành employeeId.
     * Đầu vào: @AuthenticationPrincipal actor; @RequestParam String code là mã nhân viên cần tra cứu.
     * Xử lý & Kết quả: Kiểm tra quyền và định dạng mã, truy vấn bảng employees (HR bị giới hạn theo phòng ban phụ trách) và trả về EmployeeResolution.
     */
    @GetMapping("/api/management/schedules/resolve-employee")
    public EmployeeResolution resolveEmployee(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam String code) {
        requireManagement(actor);
        // Kiểm tra mã tra cứu hợp lệ (không rỗng và tối đa 50 ký tự)
        if (code == null || code.isBlank() || code.length() > 50)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã nhân viên không hợp lệ");
        String key = code.trim();
        // Numeric value can represent the internal employee_id, preserving old
        // workflows.
        boolean numeric = key.matches("[0-9]+");
        List<Long> ids;
        if ("ADMIN".equals(actor.roleCode())) {
            ids = db.query(numeric
                    ? "SELECT employee_id FROM dbo.employees WHERE employee_code=? OR employee_id=TRY_CONVERT(bigint,?)"
                    : "SELECT employee_id FROM dbo.employees WHERE employee_code=?",
                    (rs, i) -> rs.getLong(1), numeric ? new Object[] { key, key } : new Object[] { key });
        } else {
            // Với HR, chỉ tìm nhân viên đang có phân công hiệu lực thuộc phòng ban HR quản lý
            String where = numeric ? "(e.employee_code=? OR e.employee_id=TRY_CONVERT(bigint,?))" : "e.employee_code=?";
            String sql = """
                    SELECT DISTINCT e.employee_id FROM dbo.employees e
                    JOIN dbo.employee_assignments a ON a.employee_id=e.employee_id
                    JOIN dbo.hr_department_scopes scope ON scope.department_id=a.department_id
                    WHERE %s AND scope.hr_account_id=? AND scope.revoked_at IS NULL
                      AND scope.effective_from<=SYSUTCDATETIME()
                      AND (scope.effective_to IS NULL OR scope.effective_to>SYSUTCDATETIME())
                      AND a.effective_from<=CAST(SYSUTCDATETIME() AS date)
                      AND (a.effective_to IS NULL OR a.effective_to>CAST(SYSUTCDATETIME() AS date))
                    """.formatted(where);
            ids = db.query(sql, (rs, i) -> rs.getLong(1),
                    numeric ? new Object[] { key, key, actor.accountId() } : new Object[] { key, actor.accountId() });
        }
        // Chỉ hợp lệ khi tìm thấy duy nhất 1 nhân viên trong phạm vi quản lý
        if (ids.size() != 1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy nhân viên trong phạm vi quản lý");
        return new EmployeeResolution(ids.get(0));
    }
}
