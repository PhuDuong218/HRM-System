package com.hrm.service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service xử lý nghiệp vụ nhân viên và HR tự chấm công (check-in / check-out) theo ca làm việc.
 * Bảo mật nghiêm ngặt: không tin tưởng employeeId hay timestamp từ client mà tự xác định từ tài khoản đăng nhập và đồng hồ server.
 * @Service: Đăng ký Spring Service bean sử dụng giao dịch scheduleTransactionManager gắn với JdbcTemplate.
 */
/**
 * HR/employee-owned clock events. Never accepts employeeId or timestamps from
 * clients.
 * Relies on scheduleTransactionManager being bound to the JdbcTemplate
 * datasource.
 */
@Service
public class AttendanceSelfClockService {
    /**
     * DTO kết quả sự kiện chấm công (gồm ID bản ghi công, giờ ghi nhận và cờ đã chấm trước đó).
     */
    public record ClockEvent(long attendanceId, LocalDateTime recordedAt, boolean alreadyRecorded) {
    }

    /**
     * Record nội bộ lưu thông tin ca làm việc dự kiến để kiểm tra khung giờ check-in/check-out.
     */
    private record Schedule(long employeeId, LocalDateTime plannedStart, LocalDateTime plannedEnd) {
    }

    /**
     * Record nội bộ lưu bản ghi công hiện có của ca làm việc (giờ vào, giờ ra).
     */
    private record Existing(long id, LocalDateTime in, LocalDateTime out) {
    }

    // Service kiểm tra hiệu lực lịch làm việc (tiêm tùy chọn để linh hoạt khi chạy unit test)
    @Autowired(required = false)
    private ScheduleStateService scheduleStates;

    private final JdbcTemplate db;
    private final Clock clock;

    /**
     * Chức năng: Khởi tạo service với đồng hồ hệ thống theo múi giờ Việt Nam (Asia/Ho_Chi_Minh).
     * Đầu vào: db (JdbcTemplate truy vấn CSDL).
     * Xử lý & Kết quả: Gọi constructor chính với múi giờ mặc định của hệ thống.
     */
    public AttendanceSelfClockService(JdbcTemplate db) {
        this(db, Clock.system(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
    }

    /**
     * Chức năng: Constructor chính phục vụ Spring DI và unit test với đồng hồ nghiệp vụ tùy chỉnh.
     * Đầu vào: db (JdbcTemplate), clock (bean hrmBusinessClock qua @Qualifier để kiểm soát thời gian server).
     * Xử lý & Kết quả: Lưu trữ JdbcTemplate và Clock để dùng cho mọi thao tác chấm công.
     */
    // Package-visible for deterministic tests.
    @Autowired
    public AttendanceSelfClockService(JdbcTemplate db, @org.springframework.beans.factory.annotation.Qualifier("hrmBusinessClock") Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    /**
     * Chức năng: Xác thực tài khoản đang hoạt động và lấy employee_id được phép tự chấm công.
     * Đầu vào: accountId (ID tài khoản đăng nhập).
     * Xử lý & Kết quả: Truy vấn dbo.accounts và dbo.roles với HOLDLOCK, bắt buộc vai trò EMPLOYEE hoặc HR; ném 401/403 nếu vi phạm, trả về employee_id.
     */
    private long requireEmployee(long accountId) {
        // Từ chối ngay nếu ID tài khoản không hợp lệ
        if (accountId <= 0)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid account");
        List<Long> found = db.query("""
                SELECT a.employee_id FROM dbo.accounts a WITH (HOLDLOCK)
                WHERE a.account_id=? AND a.is_active=1 AND a.employee_id IS NOT NULL
                """, (rs, n) -> rs.getLong(1), accountId);
        if (found.size() != 1 || found.get(0) <= 0)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account has no active employee identity");
        // Chỉ tài khoản có role EMPLOYEE hoặc HR mới được tự chấm công (chặn ADMIN hoặc role khác)
        // Ownership alone is not enough: self-clock requires an HR or EMPLOYEE account.
        // A single person may have several accounts with different roles.
        Long employeeRole = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.accounts a WITH (HOLDLOCK)
                JOIN dbo.roles r ON r.role_id=a.role_id
                WHERE a.account_id=? AND a.is_active=1 AND r.role_code IN ('EMPLOYEE','HR')
                """, Long.class, accountId);
        if (employeeRole == null || employeeRole != 1L)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "HR or EMPLOYEE role required for self-clock");
        return found.get(0);
    }

    /**
     * Chức năng: Lấy thông tin ca làm việc còn hiệu lực thuộc quyền sở hữu của nhân viên và khóa bản ghi.
     * Đầu vào: scheduleId (mã ca làm việc), employeeId (mã nhân viên).
     * Xử lý & Kết quả: Truy vấn dbo.work_schedules với UPDLOCK, HOLDLOCK (loại trừ ca đã hủy); ném 404 nếu không tồn tại, trả về Schedule.
     */
    private Schedule requireSchedule(long scheduleId, long employeeId) {
        var found = db.query("""
                SELECT employee_id, planned_start, planned_end
                FROM dbo.work_schedules WITH (UPDLOCK, HOLDLOCK)
                WHERE schedule_id=? AND employee_id=?
                  AND cancelled_at IS NULL
                """,
                (rs, n) -> new Schedule(rs.getLong(1), rs.getTimestamp(2).toLocalDateTime(),
                        rs.getTimestamp(3).toLocalDateTime()),
                scheduleId, employeeId);
        if (found.size() != 1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No owned schedule");
        return found.get(0);
    }

    /**
     * Chức năng: Tìm bản ghi chấm công đang có hiệu lực của ca làm việc.
     * Đầu vào: scheduleId (mã ca làm việc).
     * Xử lý & Kết quả: Truy vấn dbo.attendance_records với UPDLOCK, HOLDLOCK; ném 409 nếu trùng dữ liệu công, trả về Existing hoặc null.
     */
    private Existing existing(long scheduleId) {
        var matches = db.query("""
                SELECT attendance_id,actual_start,actual_end
                FROM dbo.attendance_records WITH (UPDLOCK,HOLDLOCK)
                WHERE schedule_id=? AND invalidated_at IS NULL
                """,
                (rs, n) -> new Existing(rs.getLong(1), timestamp(rs.getTimestamp(2)), timestamp(rs.getTimestamp(3))),
                scheduleId);
        if (matches.size() > 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Duplicate attendance state");
        return matches.isEmpty() ? null : matches.get(0);
    }

    /**
     * Chức năng: Chuyển đổi Timestamp SQL sang LocalDateTime an toàn với giá trị null.
     * Đầu vào: t (Timestamp cần chuyển).
     * Xử lý & Kết quả: Trả về null nếu t rỗng, ngược lại trả về LocalDateTime.
     */
    private static LocalDateTime timestamp(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }

    /**
     * Chức năng: Lấy thời gian hiện tại phía server từ đồng hồ nghiệp vụ.
     * Đầu vào & Kết quả: Không nhận tham số, trả về LocalDateTime hiện tại.
     */
    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    /**
     * Chức năng: Ghi nhật ký kiểm toán (audit_logs) cho thao tác tự check-in/check-out.
     * Đầu vào: actor (ID tài khoản), id (ID bản ghi công), action (mã hành động), before/after (JSON dữ liệu trước/sau).
     * Xử lý & Kết quả: Chèn một bản ghi vào dbo.audit_logs cho bảng attendance_records.
     */
    private void audit(long actor, long id, String action, String before, String after) {
        db.update(
                """
                        INSERT INTO dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason,before_data_json,after_data_json)
                        VALUES (?,?,'attendance_records',?,NULL,?,?)
                        """,
                actor, action, Long.toString(id), before, after);
    }

    /**
     * Chức năng: Thực hiện chấm công vào (check-in) cho ca làm việc của nhân viên.
     * Đầu vào / Annotation: accountId (tài khoản đang đăng nhập), scheduleId (mã ca); @Transactional("scheduleTransactionManager") bảo toàn khóa và ghi dữ liệu.
     * Xử lý & Kết quả: Khóa nhân viên, kiểm tra lịch và khung giờ hợp lệ qua AttendanceClockPolicy, tạo bản ghi công mới (hoặc trả kết quả cũ nếu đã check-in), ghi audit và trả về ClockEvent.
     */
    @Transactional("scheduleTransactionManager")
    public ClockEvent checkIn(long accountId, long scheduleId) {
        long employee = requireEmployee(accountId);
        // Exclusive per employee; protects sibling schedules against concurrent clock
        // operations.
        lockEmployee(employee);
        Schedule s = requireSchedule(scheduleId, employee);
        if (scheduleStates != null)
            scheduleStates.requireEffective(scheduleId);
        Existing e = existing(scheduleId);
        // Xử lý idempotent nếu đã check-in trước đó; nếu đã có bản ghi nhưng thiếu giờ vào thì yêu cầu HR rà soát
        if (e != null) {
            if (e.in() != null)
                return new ClockEvent(e.id(), e.in(), true);
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Attendance exists without check-in; HR review required");
        }
        LocalDateTime at = now();
        // Kiểm tra thời điểm hiện tại có nằm trong khung giờ cho phép check-in hay không
        if (!AttendanceClockPolicy.checkIn(s.plannedStart(), s.plannedEnd(), at).allowed())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Outside check-in window");
        Long id = db.queryForObject("""
                INSERT INTO dbo.attendance_records(employee_id,schedule_id,work_date,actual_start,actual_end,
                     actual_break_minutes,attendance_result,verification_status,created_by)
                OUTPUT INSERTED.attendance_id
                VALUES (?,?,CAST(? AS date),?,NULL,0,'DI_LAM','CHUA_XAC_NHAN',?)
                """, Long.class, employee, scheduleId, Timestamp.valueOf(s.plannedStart()), Timestamp.valueOf(at),
                accountId);
        if (id == null)
            throw new IllegalStateException("Insert attendance returned no id");
        audit(accountId, id, "ATTENDANCE_SELF_CHECK_IN", null, "{\"actual_start\":\"" + at + "\"}");
        return new ClockEvent(id, at, false);
    }

    /**
     * Chức năng: Thực hiện chấm công ra (check-out) cho ca làm việc đã check-in.
     * Đầu vào / Annotation: accountId (tài khoản đang đăng nhập), scheduleId (mã ca); @Transactional("scheduleTransactionManager") đồng bộ giao dịch.
     * Xử lý & Kết quả: Khóa nhân viên, kiểm tra đã check-in, kiểm tra khung giờ check-out và chồng lấn ca, cập nhật actual_end khi chưa xác nhận, ghi audit và trả về ClockEvent.
     */
    @Transactional("scheduleTransactionManager")
    public ClockEvent checkOut(long accountId, long scheduleId) {
        long employee = requireEmployee(accountId);
        lockEmployee(employee);
        Schedule s = requireSchedule(scheduleId, employee);
        if (scheduleStates != null)
            scheduleStates.requireEffective(scheduleId);
        Existing e = existing(scheduleId);
        // Bắt buộc phải có giờ vào trước khi cho phép check-out
        if (e == null || e.in() == null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Check-in required before checkout");
        // Trả về ngay giờ ra cũ nếu đã check-out trước đó (tránh lỗi khi bấm đúp)
        if (e.out() != null)
            return new ClockEvent(e.id(), e.out(), true);
        LocalDateTime at = now();
        if (!AttendanceClockPolicy.checkOut(s.plannedStart(), s.plannedEnd(), e.in(), at).allowed())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Outside check-out window");
        // Kiểm tra khoảng giờ thực tế không bị chồng lấn với bất kỳ bản ghi công nào khác của nhân viên
        Long collisions = db.queryForObject(
                """
                        SELECT COUNT_BIG(*) FROM dbo.attendance_records WITH (UPDLOCK,HOLDLOCK)
                        WHERE employee_id=? AND invalidated_at IS NULL AND attendance_id<>? AND actual_start IS NOT NULL AND actual_end IS NOT NULL
                          AND actual_start<? AND actual_end>?
                        """,
                Long.class, employee, e.id(), Timestamp.valueOf(at), Timestamp.valueOf(e.in()));
        if (collisions != null && collisions > 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Overlapping confirmed time interval");
        int changed = db.update(
                """
                        UPDATE dbo.attendance_records SET actual_end=?, updated_by=?,updated_at=SYSUTCDATETIME()
                        WHERE attendance_id=? AND invalidated_at IS NULL AND actual_end IS NULL AND verification_status='CHUA_XAC_NHAN'
                        """,
                Timestamp.valueOf(at), accountId, e.id());
        // Chặn trường hợp bản ghi công bị xác nhận hoặc chỉnh sửa đồng thời ngay trước khi cập nhật
        if (changed != 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Attendance changed during checkout");
        audit(accountId, e.id(), "ATTENDANCE_SELF_CHECK_OUT", null, "{\"actual_end\":\"" + at + "\"}");
        return new ClockEvent(e.id(), at, false);
    }

    /**
     * Chức năng: Khóa độc quyền theo nhân viên trong phạm vi giao dịch để tuần tự hóa các thao tác chấm công.
     * Đầu vào: employeeId (mã nhân viên cần khóa).
     * Xử lý & Kết quả: Khóa dòng dbo.employees kết hợp sp_getapplock của SQL Server (timeout 10 giây); ném 409 nếu tài nguyên đang bận.
     */
    private void lockEmployee(long employeeId) {
        db.queryForObject("SELECT employee_id FROM dbo.employees WITH(UPDLOCK,HOLDLOCK) WHERE employee_id=?",Long.class,employeeId);
        // SQL Server transaction-scoped application lock, shared across clock requests.
        Integer status = db.queryForObject("""
                DECLARE @res int;
                EXEC @res = sp_getapplock @Resource=?, @LockMode='Exclusive',
                     @LockOwner='Transaction', @LockTimeout=10000;
                SELECT @res;
                """, Integer.class, "ATTENDANCE_EMPLOYEE_" + employeeId);
        if (status == null || status < 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Employee attendance is busy");
    }
}
