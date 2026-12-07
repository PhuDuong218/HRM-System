package com.hrm.service;

import com.hrm.dto.PageResponse;
import com.hrm.security.AuthenticatedAccount;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service truy vấn chỉ đọc (read-only) theo dõi danh sách và chi tiết các đơn đổi lịch (DOI_LICH) và sửa công (SUA_CONG).
 * Đánh dấu @Service để Spring quản lý, áp dụng chặt chẽ phạm vi phân quyền theo vai trò ADMIN, HR và EMPLOYEE.
 */
/**
 * Read-only workflow tracking; never bypasses the underlying submit/decide
 * authorization.
 */
@Service
public class WorkflowRequestQueryService {
    /** DTO tóm tắt thông tin một đơn yêu cầu (mã đơn, nhân viên, loại đơn, trạng thái, lý do, người tạo/xử lý). */
    public record RequestSummary(long requestId, long employeeId, String requestCode,
            String requestType, String status, String reason, java.time.LocalDateTime submittedAt,
            Long createdBy, Long processedBy) {
    }

    private final JdbcTemplate db;

    /**
     * Khởi tạo service truy vấn đơn quy trình với JdbcTemplate.
     */
    public WorkflowRequestQueryService(JdbcTemplate db) {
        this.db = db;
    }

    /** Record nội bộ lưu thông tin tài khoản, mã nhân viên và vai trò thực tế từ CSDL. */
    private record Actor(long accountId, Long employeeId, String role) {
    }

    /**
     * Chức năng: Tạo ngoại lệ 403 FORBIDDEN khi người dùng không có quyền truy cập đơn yêu cầu.
     */
    private static ResponseStatusException denied() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Request access denied");
    }

    /**
     * Chức năng: Xác thực tài khoản truy vấn trực tiếp từ bảng accounts/roles để chống giả mạo token.
     * Đầu vào: Thông tin xác thực AuthenticatedAccount.
     * Xử lý & Kết quả: Kiểm tra tài khoản còn hoạt động, khớp employeeId/roleCode và thuộc ADMIN, HR hoặc EMPLOYEE; trả về Actor.
     */
    private Actor actor(AuthenticatedAccount principal) {
        if (principal == null || principal.accountId() == null)
            throw denied();
        var rows = db.query("""
                SELECT a.account_id,a.employee_id,r.role_code FROM dbo.accounts a
                JOIN dbo.roles r ON r.role_id=a.role_id WHERE a.account_id=? AND a.is_active=1
                """, (rs, i) -> new Actor(rs.getLong(1), rs.getObject(2, Long.class), rs.getString(3)),
                principal.accountId());
        if (rows.size() != 1)
            throw denied();
        Actor a = rows.get(0);
        // Đối chiếu thông tin nhân viên và vai trò giữa CSDL với principal hiện tại
        if (!Objects.equals(a.employeeId(), principal.employeeId()) || !a.role().equals(principal.roleCode()))
            throw denied();
        if (!Set.of("ADMIN", "HR", "EMPLOYEE").contains(a.role()))
            throw denied();
        return a;
    }

    /**
     * Chức năng: Kiểm tra loại đơn được phép truy vấn trên service này (chỉ hỗ trợ DOI_LICH hoặc SUA_CONG).
     * Đầu vào: Chuỗi mã loại đơn (type).
     * Xử lý & Kết quả: Ném 400 BAD_REQUEST nếu không hợp lệ, ngược lại trả về type.
     */
    private static String type(String type) {
        if (!"DOI_LICH".equals(type) && !"SUA_CONG".equals(type))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported request type");
        return type;
    }

    private static final String FIELDS = "r.request_id,r.employee_id,r.request_code,r.request_type,r.status,r.reason,r.submitted_at,r.created_by,r.processed_by";
    private static final org.springframework.jdbc.core.RowMapper<RequestSummary> MAPPER = (rs, i) -> new RequestSummary(
            rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5),
            rs.getString(6), rs.getObject(7, java.time.LocalDateTime.class), rs.getObject(8, Long.class),
            rs.getObject(9, Long.class));

    /**
     * Chức năng: Sinh mệnh đề WHERE SQL giới hạn phạm vi xem đơn theo vai trò (ADMIN xem tất cả, EMPLOYEE chỉ xem đơn của mình, HR xem đơn của mình và nhân viên thuộc phòng ban phụ trách).
     * Đầu vào: Thông tin Actor và loại đơn (requestType).
     * Xử lý & Kết quả: Với HR, đối chiếu phòng ban theo ngày làm việc bị tác động (workDate) trong bảng chi tiết đơn để đảm bảo phân quyền đúng cả khi nhân viên chuyển phòng ban; trả về đoạn SQL điều kiện.
     */
    private static String scopeClause(Actor a, String requestType) {
        if ("ADMIN".equals(a.role()))
            return "";
        if ("EMPLOYEE".equals(a.role()))
            return " AND r.employee_id=?";
        // A request can be submitted before or after an employee's transfer. Authorize
        // against the work date being changed, not the date the request was submitted.
        String workDate = "DOI_LICH".equals(requestType)
                ? "(SELECT CAST(d.original_start AS date) FROM dbo.schedule_change_request_details d WHERE d.request_id=r.request_id)"
                : "(SELECT ar.work_date FROM dbo.attendance_correction_request_details d JOIN dbo.attendance_records ar ON ar.attendance_id=d.attendance_id AND ar.employee_id=r.employee_id WHERE d.request_id=r.request_id)";
        return " " + """
                AND (r.employee_id=? OR (
                    EXISTS (SELECT 1 FROM dbo.employee_assignments ea
                        JOIN dbo.hr_department_scopes hs ON hs.department_id=ea.department_id
                        WHERE ea.employee_id=r.employee_id AND ea.effective_from<=%s
                          AND (ea.effective_to IS NULL OR ea.effective_to>%s)
                          AND hs.hr_account_id=? AND hs.revoked_at IS NULL
                          AND hs.effective_from<=SYSUTCDATETIME()
                          AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME()) ) ))
                """.formatted(workDate, workDate);
    }

    /**
     * Chức năng: Bổ sung các tham số ràng buộc (bind arguments) tương ứng với mệnh đề scopeClause.
     * Đầu vào: Thông tin Actor và danh sách tham số args.
     * Xử lý & Kết quả: Thêm employeeId cho EMPLOYEE, hoặc thêm employeeId và accountId cho HR.
     */
    private static void addScopeArgs(Actor a, List<Object> args) {
        if ("EMPLOYEE".equals(a.role()))
            args.add(a.employeeId());
        else if ("HR".equals(a.role())) {
            args.add(a.employeeId());
            args.add(a.accountId());
        }
    }

    /**
     * Chức năng: Truy vấn danh sách đơn đổi lịch hoặc sửa công có lọc trạng thái, nhân viên và phân trang.
     * Đầu vào: Tài khoản truy vấn, loại đơn, trạng thái (tùy chọn), mã nhân viên (tùy chọn), trang và kích thước trang.
     * Xử lý & Kết quả: Kiểm tra tham số hợp lệ, ghép truy vấn với bảng chi tiết đơn tương ứng và phạm vi quyền, thực thi phân trang SQL Server (OFFSET/FETCH) và trả về PageResponse<RequestSummary>.
     */
    public PageResponse<RequestSummary> list(AuthenticatedAccount principal, String requestType, String status,
            Long employeeId, int page, int size) {
        Actor a = actor(principal);
        type(requestType);
        // Kiểm tra giới hạn phân trang và tính hợp lệ của bộ lọc employeeId
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE ||
                (employeeId != null && employeeId <= 0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid paging or filter");
        StringBuilder where = new StringBuilder(" FROM dbo.employee_requests r WHERE r.request_type=?");
        List<Object> args = new ArrayList<>();
        args.add(requestType);
        // Chỉ trả về các đơn có bản ghi chi tiết hợp lệ đúng loại (đổi lịch hoặc sửa công)
        if ("DOI_LICH".equals(requestType))
            where.append(
                    " AND EXISTS(SELECT 1 FROM dbo.schedule_change_request_details d WHERE d.request_id=r.request_id)");
        else
            where.append(
                    " AND EXISTS(SELECT 1 FROM dbo.attendance_correction_request_details d WHERE d.request_id=r.request_id)");
        if (status != null && !status.isBlank()) {
            where.append(" AND r.status=?");
            args.add(status);
        }
        if (employeeId != null) {
            where.append(" AND r.employee_id=?");
            args.add(employeeId);
        }
        where.append(scopeClause(a, requestType));
        addScopeArgs(a, args);
        Long total = db.queryForObject("SELECT COUNT_BIG(*)" + where, Long.class, args.toArray());
        List<Object> paged = new ArrayList<>(args);
        paged.add(size);
        paged.add((long) page * size);
        List<RequestSummary> rows = db.query(
                "SELECT " + FIELDS + where
                        + " ORDER BY r.submitted_at DESC,r.request_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                MAPPER, orderPagination(paged, args.size()).toArray());
        long n = total == null ? 0 : total;
        return new PageResponse<>(rows, page, size, n, (int) Math.min(Integer.MAX_VALUE, (n + size - 1) / size));
    }

    /**
     * Chức năng: Hoán đổi vị trí cặp tham số limit/offset để khớp thứ tự OFFSET ... FETCH NEXT ... của SQL Server.
     * Đầu vào: Danh sách tham số args và vị trí bắt đầu cặp phân trang (position).
     * Xử lý & Kết quả: Đưa offset lên trước limit và trả về chính danh sách args đã điều chỉnh.
     */
    // SQL OFFSET comes before FETCH; reserve two bind parameters accordingly.
    private static List<Object> orderPagination(List<Object> args, int position) {
        Object limit = args.get(position), offset = args.get(position + 1);
        args.set(position, offset);
        args.set(position + 1, limit);
        return args;
    }

    /**
     * Chức năng: Lấy thông tin chi tiết tóm tắt của một đơn đổi lịch hoặc sửa công theo mã đơn.
     * Đầu vào: Tài khoản truy vấn, loại đơn (requestType) và mã đơn (id).
     * Xử lý & Kết quả: Kiểm tra quyền và phạm vi truy cập theo scopeClause; ném 404 NOT_FOUND nếu không tồn tại hoặc không thuộc phạm vi, ngược lại trả về RequestSummary.
     */
    public RequestSummary get(AuthenticatedAccount principal, String requestType, long id) {
        Actor a = actor(principal);
        type(requestType);
        if (id <= 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid request ID");
        StringBuilder where = new StringBuilder(
                " FROM dbo.employee_requests r WHERE r.request_id=? AND r.request_type=?");
        List<Object> args = new ArrayList<>();
        args.add(id);
        args.add(requestType);
        where.append(scopeClause(a, requestType));
        addScopeArgs(a, args);
        List<RequestSummary> rows = db.query("SELECT " + FIELDS + where, MAPPER, args.toArray());
        if (rows.size() != 1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found");
        return rows.get(0);
    }
}
