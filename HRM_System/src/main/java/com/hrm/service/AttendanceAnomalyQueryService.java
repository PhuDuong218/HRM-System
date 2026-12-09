package com.hrm.service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read-only, employee-scoped anomaly view. The person being queried must be
 * supplied explicitly; service checks current actor RBAC and historical
 * department authorization separately for each work date returned.
 * No persistent status, notification or correction is created.
 */
/**
 * Service (@Service) truy vấn danh sách bản ghi chấm công có bất thường theo từng nhân viên.
 * Chỉ đọc dữ liệu, kiểm tra quyền MANAGE của người thao tác và xác thực quyền theo từng ngày làm việc lịch sử; không tự ý sửa công hay gửi thông báo.
 */
@Service
public class AttendanceAnomalyQueryService {
    /**
     * Record/DTO đại diện thông tin một bản ghi chấm công bất thường trả về cho tầng giao diện hoặc API quản lý.
     */
    public record AnomalyView(long attendanceId, long employeeId, long scheduleId,
            LocalDate workDate, LocalDateTime plannedStart, LocalDateTime plannedEnd,
            LocalDateTime actualStart, LocalDateTime actualEnd,
            Set<AttendanceAnomalyPolicy.Anomaly> anomalies) {
    }

    /**
     * Record nội bộ dùng để ánh xạ dữ liệu chấm công và lịch ca thô từ câu truy vấn SQL trước khi phân loại bất thường.
     */
    private record Raw(long attendanceId, long employeeId, long scheduleId,
            LocalDate workDate, LocalDateTime plannedStart, LocalDateTime plannedEnd,
            LocalDateTime actualStart, LocalDateTime actualEnd) {
    }

    private final JdbcTemplate db;
    private final AttendancePermissionService permission;
    private final Clock clock;

    /**
     * Chức năng: Hàm khởi tạo mặc định dùng để Spring tiêm JdbcTemplate và AttendancePermissionService với đồng hồ hệ thống.
     */
    @Autowired
    public AttendanceAnomalyQueryService(JdbcTemplate db, AttendancePermissionService permission) {
        this(db, permission, Clock.systemDefaultZone());
    }

    /**
     * Chức năng: Hàm khởi tạo nội bộ (package-private) cho phép truyền Clock tùy chỉnh phục vụ kiểm thử đơn vị.
     */
    AttendanceAnomalyQueryService(JdbcTemplate db, AttendancePermissionService permission, Clock clock) {
        this.db = db;
        this.permission = permission;
        this.clock = clock;
    }

    /**
     * Chức năng: Chuyển đổi Timestamp từ JDBC sang LocalDateTime, trả về null nếu cột trong DB rỗng.
     */
    private static LocalDateTime dt(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }

    /**
     * Chức năng: Tìm các bản ghi chấm công có bất thường của một nhân viên trong khoảng ngày (tối đa 31 ngày).
     * Đầu vào / Annotation: @Transactional(..., readOnly = true) chạy giao dịch chỉ đọc trên scheduleTransactionManager; nhận actorAccountId, employeeId, khoảng from-to và limit (1..100).
     * Xử lý & Kết quả: Kiểm tra quyền MANAGE tổng quát, truy vấn bảng attendance_records nối work_schedules qua JdbcTemplate, xác thực quyền theo từng work_date rồi dùng AttendanceAnomalyPolicy.classify lọc trả về List<AnomalyView>.
     */
    // Đánh dấu phương thức chạy trong transaction chỉ đọc (read-only) do scheduleTransactionManager quản lý
@Transactional(value = "scheduleTransactionManager", readOnly = true)
    // Truy vấn danh sách bất thường chấm công của một nhân viên trong khoảng ngày [from, to] với giới hạn limit bản ghi
    public List<AnomalyView> findForEmployee(long actorAccountId, long employeeId,
            LocalDate from, LocalDate to, int limit) {
        // Kiểm tra tham số hợp lệ và giới hạn phạm vi tìm kiếm tối đa 31 ngày, tối đa 100 bản ghi.
        // Nếu ID nhân viên không dương, thiếu ngày, from > to, khoảng cách vượt quá 31 ngày, hoặc limit ngoài [1..100] -> trả lỗi 400 Bad Request
        if (employeeId <= 0 || from == null || to == null || from.isAfter(to)
                || from.plusDays(31).isBefore(to) || limit < 1 || limit > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid employee, range, or limit");
        }
        // Check actor can manage before reading anything; no direct calls bypass RBAC.
        // Kiểm tra quyền quản lý (MANAGE) của tài khoản gọi trước khi truy vấn dữ liệu chấm công
        permission.requirePermission(actorAccountId, AttendancePermissionService.MANAGE);
        // Thực thi câu lệnh SQL lấy tối đa `limit` bản ghi chấm công còn hiệu lực (chưa bị vô hiệu hóa) của nhân viên trong khoảng ngày
        List<Raw> rows = db.query("""
                SELECT TOP (?) a.attendance_id, a.employee_id, a.schedule_id, a.work_date,
                       w.planned_start, w.planned_end, a.actual_start, a.actual_end
                FROM dbo.attendance_records a
                // Ghép bảng lịch làm việc theo cả schedule_id và employee_id để đảm bảo đúng lịch của nhân viên đó
                JOIN dbo.work_schedules w ON w.schedule_id=a.schedule_id
                                     AND w.employee_id=a.employee_id
                // Lọc theo nhân viên, bản ghi chưa bị hủy/vô hiệu (invalidated_at IS NULL) và nằm trong khoảng [from, to]
                WHERE a.employee_id=? AND a.invalidated_at IS NULL AND a.work_date>=? AND a.work_date<=?
                // Ưu tiên ngày làm việc mới nhất và ID bản ghi lớn nhất trước khi cắt TOP (?)
                ORDER BY a.work_date DESC, a.attendance_id DESC
                // Ánh xạ từng dòng kết quả (ResultSet) sang đối tượng record/DTO nội bộ Raw và truyền tham số truy vấn theo thứ tự
                """, (rs, n) -> new Raw(rs.getLong(1), rs.getLong(2), rs.getLong(3),
                rs.getDate(4).toLocalDate(), dt(rs.getTimestamp(5)), dt(rs.getTimestamp(6)),
                dt(rs.getTimestamp(7)), dt(rs.getTimestamp(8))),
                limit, employeeId, java.sql.Date.valueOf(from), java.sql.Date.valueOf(to));
        // Khởi tạo danh sách kết quả chứa các bản ghi có bất thường
        List<AnomalyView> result = new ArrayList<>();
        // Lấy thời điểm hiện tại theo đối tượng clock được tiêm (dễ kiểm thử/đồng bộ múi giờ máy chủ)
        LocalDateTime now = LocalDateTime.now(clock);
        // Duyệt từng bản ghi thô truy vấn được từ CSDL
        for (Raw r : rows) {
            // Fail closed: missing assignment history/role is a denial, not an excuse
            // to fall back to the current department.
            // Kiểm tra quyền truy cập dữ liệu chấm công theo từng nhân viên và từng ngày làm việc r.workDate() (từ chối nếu thiếu phân công/phạm vi)
            permission.requireAttendanceAccess(actorAccountId, r.employeeId(),
                    r.workDate(), AttendancePermissionService.MANAGE);
            // Phân loại các cờ bất thường (đi muộn, về sớm, thiếu check-in, quá hạn thiếu check-out) cho bản ghi hiện tại
            var flags = AttendanceAnomalyPolicy.classify(
                    r.plannedStart(), r.plannedEnd(), r.actualStart(), r.actualEnd(), now);
            // Chỉ giữ lại các bản ghi phát sinh ít nhất một cờ bất thường.
            if (!flags.isEmpty())
                // Đóng gói thông tin bản ghi kèm tập cờ bất thường vào AnomalyView và thêm vào danh sách kết quả
                result.add(new AnomalyView(r.attendanceId(), r.employeeId(),
                        r.scheduleId(), r.workDate(), r.plannedStart(), r.plannedEnd(),
                        r.actualStart(), r.actualEnd(), flags));
        }
        // Trả về danh sách bất biến (immutable list) để bảo vệ dữ liệu trả về khỏi bị chỉnh sửa bên ngoài
        return List.copyOf(result);
    }
}