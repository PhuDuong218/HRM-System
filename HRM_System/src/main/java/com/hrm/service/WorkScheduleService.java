package com.hrm.service;

import java.time.*;
import java.sql.*;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.hrm.dto.WorkTimeDTOs.ScheduleInput;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.dto.WorkTimeDTOs.ScheduleView;

import static com.hrm.dto.WorkTimeDTOs.*;

/**
 * Check overlap and INSERT/UPDATE share a SQL Server transaction-scoped
 * employee lock.
 * Service quản lý lịch làm việc của nhân viên (tra cứu, tạo và cập nhật lịch theo ca).
 * Sử dụng khóa ứng dụng (sp_getapplock) theo nhân viên trong giao dịch SQL Server để chống xếp lịch trùng khi gọi đồng thời.
 * Annotation @Service đăng ký lớp xử lý nghiệp vụ trong Spring Container.
 */
@Service
public class WorkScheduleService {
    @org.springframework.beans.factory.annotation.Autowired
    private ScheduleStateService scheduleStates;

    private final JdbcTemplate db;
    private final ScheduleWritePermissionService permissions;

    /**
     * Khởi tạo WorkScheduleService với JdbcTemplate và dịch vụ kiểm tra quyền xếp lịch.
     */
    public WorkScheduleService(JdbcTemplate db, ScheduleWritePermissionService permissions) {
        this.db = db;
        this.permissions = permissions;
    }

    // Ánh xạ dữ liệu từng dòng từ bảng work_schedules sang DTO ScheduleView
    private static final RowMapper<ScheduleView> MAPPER = (r, n) -> new ScheduleView(
            r.getLong("schedule_id"),
            r.getLong("employee_id"),
            r.getObject("shift_id", Long.class),
            r.getDate("work_date").toLocalDate(),
            r.getTimestamp("planned_start").toLocalDateTime(),
            r.getTimestamp("planned_end").toLocalDateTime(),
            r.getInt("planned_break_minutes"),
            r.getString("note"));

    /**
     * Chức năng: Lấy danh sách lịch làm việc chưa bị hủy của một nhân viên trong khoảng ngày.
     * Đầu vào: employeeId (mã nhân viên), from (ngày bắt đầu), to (ngày kết thúc).
     * Xử lý & Kết quả: Truy vấn dbo.work_schedules qua JdbcTemplate theo khoảng thời gian giao nhau và trả về List<ScheduleView>.
     */
    public List<ScheduleView> list(long employeeId, LocalDate from, LocalDate to) {
        return db.query(
                "SELECT * FROM dbo.work_schedules WHERE cancelled_at IS NULL AND employee_id=? AND planned_start < ? AND planned_end > ? ORDER BY planned_start",
                MAPPER,
                employeeId,
                Timestamp.valueOf(to.plusDays(1).atStartOfDay()),
                Timestamp.valueOf(from.atStartOfDay()));
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một lịch làm việc theo ID.
     * Đầu vào: id (mã lịch làm việc).
     * Xử lý & Kết quả: Truy vấn dbo.work_schedules qua JdbcTemplate; nếu không thấy sẽ ném lỗi 404 NOT_FOUND.
     */
    public ScheduleView get(long id) {
        return db.query("SELECT * FROM dbo.work_schedules WHERE schedule_id=?", MAPPER, id)
                .stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch"));
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ cơ bản của dữ liệu đầu vào khi tạo hoặc sửa lịch.
     * Đầu vào: ScheduleInput v chứa mã nhân viên, thời gian bắt đầu/kết thúc và số phút nghỉ.
     * Xử lý & Kết quả: Ném IllegalArgumentException nếu thiếu thông tin, giờ kết thúc không sau giờ bắt đầu hoặc phút nghỉ vượt quá thời lượng ca.
     */
    private void validate(ScheduleInput v) {
        // Kiểm tra nhân viên và tính hợp lệ của mốc bắt đầu/kết thúc ca
        if (v.employeeId() == null || v.plannedStart() == null || v.plannedEnd() == null
                || !v.plannedEnd().isAfter(v.plannedStart())) {
            throw new IllegalArgumentException("Thời gian lịch không hợp lệ");
        }
        long duration = Duration.between(v.plannedStart(), v.plannedEnd()).toMinutes();
        // Đảm bảo thời gian nghỉ không âm và không vượt quá tổng thời lượng ca
        if (v.plannedBreakMinutes() < 0 || v.plannedBreakMinutes() > duration) {
            throw new IllegalArgumentException("Phút nghỉ không hợp lệ");
        }
    }

    /**
     * Chức năng: Khóa độc quyền trên phạm vi transaction cho từng nhân viên để tuần tự hóa thao tác xếp/sửa lịch.
     * Đầu vào: employeeId (mã nhân viên cần khóa).
     * Xử lý & Kết quả: Xác nhận transaction đang mở (@@TRANCOUNT > 0) và gọi thủ tục sys.sp_getapplock trong SQL Server; ném lỗi nếu khóa thất bại.
     */
    private void lockEmployee(long employeeId) {

        // Thực hiện truy vấn bảng thực để khởi tạo
        // giao dịch SQL Server khi JDBC dùng implicit transaction.
        Long foundEmployee = db.queryForObject(
                """
                        SELECT employee_id
                        FROM dbo.employees
                        WHERE employee_id = ?
                        """,
                Long.class,
                employeeId);

        db.execute((ConnectionCallback<Void>) connection -> {

            try (Statement check = connection.createStatement();
                    ResultSet rs = check.executeQuery(
                            "SELECT @@TRANCOUNT")) {

                // Bắt buộc phải có transaction đang hoạt động vì khóa dùng phạm vi Transaction
                if (!rs.next() || rs.getInt(1) <= 0) {
                    throw new IllegalStateException(
                            "SQL transaction chưa hoạt động trên kết nối JDBC");
                }

                System.out.println(
                        "SQL TRANSACTION COUNT = " + rs.getInt(1));
            }

            // Gọi stored procedure sys.sp_getapplock xin khóa Exclusive theo mã nhân viên với timeout 10 giây
            try (CallableStatement st = connection.prepareCall(
                    "{? = call sys.sp_getapplock(?, ?, ?, ?, ?)}")) {

                st.registerOutParameter(1, Types.INTEGER);
                st.setString(2, "HRM_SCHEDULE_EMPLOYEE_" + employeeId);
                st.setString(3, "Exclusive");
                st.setString(4, "Transaction");
                st.setInt(5, 10000);
                st.setString(6, "public");

                st.execute();

                int result = st.getInt(1);

                System.out.println(
                        "SP_GETAPPLOCK RESULT = " + result);

                // Mã trả về âm nghĩa là xin khóa thất bại hoặc hết thời gian chờ
                if (result < 0) {
                    throw new IllegalStateException(
                            "Không thể khóa lịch nhân viên. Mã: " + result);
                }
            }

            return null;
        });
    }

    /**
     * Shared row lock is held until transaction end; blocks concurrent
     * deactivate/delete.
     * Chức năng: Kiểm tra ca làm việc có tồn tại và đang hoạt động hay không.
     * Đầu vào: shiftId (mã ca mẫu).
     * Xử lý & Kết quả: Truy vấn dbo.work_shifts với WITH (HOLDLOCK) để giữ khóa đọc đến cuối transaction; ném 400 nếu không tồn tại hoặc 409 nếu ca đã ngừng hoạt động.
     */
    private void requireActiveShift(long shiftId) {
        Boolean active = db.query("""
                SELECT is_active FROM dbo.work_shifts WITH (HOLDLOCK)
                WHERE shift_id=?
                """, rs -> rs.next() ? rs.getBoolean(1) : null, shiftId);
        // Từ chối nếu không tìm thấy bản ghi ca làm việc
        if (active == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ca không tồn tại");
        }
        // Chặn xếp lịch vào ca đã bị khóa/ngừng hoạt động
        if (!active) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ca đã ngừng hoạt động");
        }
    }

    /**
     * Chức năng: Kiểm tra nhân viên có đơn nghỉ phép đã duyệt (và chưa bị rút) trùng với khoảng thời gian xếp ca hay không.
     * Đầu vào: employeeId (mã nhân viên), start và end (khung giờ ca dự kiến).
     * Xử lý & Kết quả: Truy vấn các đơn NGHI_PHEP trạng thái DA_DUYET qua JdbcTemplate (ưu tiên cảnh báo nghỉ thai sản trước); ném 409 CONFLICT nếu bị trùng.
     */
    private void assertNoApprovedLeave(long employeeId, LocalDateTime start, LocalDateTime end) {
        // Record nội bộ lưu loại nghỉ phép và thời điểm kết thúc nghỉ bị trùng
        record LeaveConflict(String typeCode, LocalDateTime end) {}
        // Tìm đơn nghỉ phép đã duyệt chưa rút đơn có khoảng thời gian giao với ca làm việc, ưu tiên loại thai sản
        var conflict = db.query("""
                SELECT TOP (1) t.type_code, l.leave_end
                FROM dbo.employee_requests r WITH (HOLDLOCK)
                JOIN dbo.leave_request_details l WITH (HOLDLOCK) ON l.request_id = r.request_id
                JOIN dbo.leave_types t ON t.leave_type_id = l.leave_type_id
                WHERE r.employee_id = ? AND r.request_type = 'NGHI_PHEP' AND r.status = 'DA_DUYET'
                  AND l.leave_start < ? AND l.leave_end > ?
                  AND NOT EXISTS (
                      SELECT 1 FROM dbo.employee_request_withdrawals w WITH (HOLDLOCK)
                      WHERE w.request_id = r.request_id
                  )
                ORDER BY CASE WHEN t.type_code IN ('MATERNITY', 'THAI_SAN') THEN 0 ELSE 1 END,
                         l.leave_end DESC, r.request_id DESC
                """, rs -> rs.next()
                    ? new LeaveConflict(rs.getString("type_code"), rs.getTimestamp("leave_end").toLocalDateTime())
                    : null, employeeId, Timestamp.valueOf(end), Timestamp.valueOf(start));
        if (conflict == null) return;

        var dateFormat = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
        // Trường hợp nghỉ thai sản sẽ thông báo rõ ngày cuối nghỉ và mốc giờ được phép xếp ca lại
        if ("MATERNITY".equals(conflict.typeCode()) || "THAI_SAN".equals(conflict.typeCode())) {
            var dateTimeFormat = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss 'ngày' dd/MM/yyyy");
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Nhân viên đang được nghỉ thai sản. Ngày cuối nghỉ: "
                            + conflict.end().minusNanos(1).format(dateFormat)
                            + ". Vui lòng xếp ca bắt đầu từ " + conflict.end().format(dateTimeFormat) + " trở đi.");
        }

        throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Nhân viên có đơn nghỉ phép đã duyệt trùng với ca ngày " + start.format(dateFormat) + ".");
    }

    /**
     * Chức năng: Đảm bảo lịch mới hoặc lịch cập nhật không chồng lấn với các lịch đang hiệu lực khác của cùng nhân viên.
     * Đầu vào: employeeId (mã nhân viên), start/end (khung giờ ca), excluding (ID lịch hiện tại cần loại trừ khi cập nhật, -1 khi tạo mới).
     * Xử lý & Kết quả: Truy vấn bảng work_schedules JOIN work_shifts tìm lịch trùng; ném 409 CONFLICT kèm thông tin ca bị trùng nếu phát hiện.
     */
    private void assertNoOverlap(long employeeId, LocalDateTime start, LocalDateTime end, long excluding) {
        // Record nội bộ lưu chi tiết lịch làm việc đang bị chồng lấn để hiển thị thông báo lỗi
        record ScheduleConflict(long id, String shiftCode, String shiftName, LocalDateTime start, LocalDateTime end) {}
        // Tìm 1 lịch chưa hủy khác của nhân viên có khoảng thời gian giao nhau (planned_start < end AND planned_end > start)
        var conflict = db.query("""
                SELECT TOP (1) s.schedule_id, w.shift_code, w.shift_name, s.planned_start, s.planned_end
                FROM dbo.work_schedules s
                LEFT JOIN dbo.work_shifts w ON w.shift_id = s.shift_id
                WHERE s.cancelled_at IS NULL AND s.employee_id = ? AND s.schedule_id <> ?
                  AND s.planned_start < ? AND s.planned_end > ?
                ORDER BY s.planned_start, s.schedule_id
                """, rs -> rs.next() ? new ScheduleConflict(rs.getLong("schedule_id"),
                        rs.getString("shift_code"), rs.getString("shift_name"),
                        rs.getTimestamp("planned_start").toLocalDateTime(),
                        rs.getTimestamp("planned_end").toLocalDateTime()) : null,
                employeeId, excluding, Timestamp.valueOf(end), Timestamp.valueOf(start));
        if (conflict == null) return;

        var dateTime = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        var time = java.time.format.DateTimeFormatter.ofPattern("HH:mm");
        var endFormat = conflict.start().toLocalDate().equals(conflict.end().toLocalDate()) ? time : dateTime;
        String shift = conflict.shiftName() == null ? "" : conflict.shiftName() + " (" + conflict.shiftCode() + "), ";
        throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Chồng lấn với " + shift + "lịch #" + conflict.id() + " từ "
                        + conflict.start().format(dateTime) + " đến " + conflict.end().format(endFormat) + ".");
    }

    /**
     * Chức năng: Chặn tạo mới hoặc dời lịch về thời điểm hiện tại hoặc quá khứ (theo giờ Việt Nam).
     * Đầu vào: start (thời điểm bắt đầu ca dự kiến).
     * Xử lý & Kết quả: So sánh với giờ hiện tại múi giờ Asia/Ho_Chi_Minh; ném 409 CONFLICT nếu ca đã tới hoặc đã qua giờ bắt đầu.
     */
    private void rejectStarted(LocalDateTime start) {
        // Chỉ cho phép xếp/chuyển lịch tới thời điểm ở tương lai
        if (!LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).isBefore(start)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Không được tạo hoặc chuyển lịch về thời điểm đã bắt đầu");
        }
    }

    /**
     * Chức năng: Ngăn gọi trực tiếp API tạo lịch cũ không đi qua luồng kiểm tra giờ nghỉ chi tiết.
     * Đầu vào: @Transactional("scheduleTransactionManager") quản lý giao dịch xếp lịch; actor (người thực hiện), v (dữ liệu lịch).
     * Xử lý & Kết quả: Luôn ném 409 CONFLICT yêu cầu dùng API work-time chi tiết có xác thực khoảng nghỉ.
     */
    @Transactional("scheduleTransactionManager")
    public ScheduleView create(AuthenticatedAccount actor, ScheduleInput v) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Use detailed break-aware work time API");
    }

    /**
     * Chức năng: Tạo mới lịch làm việc sau khi đã xác thực quy tắc khoảng nghỉ chi tiết.
     * Đầu vào: @Transactional("scheduleTransactionManager") đảm bảo nguyên tử và giữ khóa SQL Server; actor (người thao tác), v (dữ liệu lịch).
     * Xử lý & Kết quả: Kiểm tra dữ liệu, khóa nhân viên, kiểm tra quyền qua ScheduleWritePermissionService, xác thực ca/nghỉ phép/trùng lịch rồi INSERT và trả về ScheduleView.
     */
    @Transactional("scheduleTransactionManager")
    ScheduleView createWithVerifiedBreaks(AuthenticatedAccount actor, ScheduleInput v) {
        validate(v);
        lockEmployee(v.employeeId());
        rejectStarted(v.plannedStart());
        permissions.requireCreate(actor, v.employeeId(), v.plannedStart());
        // Nếu có gắn ca mẫu thì phải đảm bảo ca đó đang ở trạng thái hoạt động
        if (v.shiftId() != null) {
            requireActiveShift(v.shiftId());
        }
        assertNoApprovedLeave(v.employeeId(), v.plannedStart(), v.plannedEnd());
        assertNoOverlap(v.employeeId(), v.plannedStart(), v.plannedEnd(), -1);

        // Chèn bản ghi mới và dùng mệnh đề OUTPUT INSERTED để lấy ngay schedule_id vừa sinh
        Long id = db.queryForObject(
                "DECLARE @created TABLE (schedule_id bigint); INSERT INTO dbo.work_schedules(employee_id,shift_id,work_date,planned_start,planned_end,planned_break_minutes,note) OUTPUT INSERTED.schedule_id INTO @created(schedule_id) VALUES (?,?,?,?,?,?,?); SELECT schedule_id FROM @created;",
                Long.class,
                v.employeeId(),
                v.shiftId(),
                v.plannedStart().toLocalDate(),
                Timestamp.valueOf(v.plannedStart()),
                Timestamp.valueOf(v.plannedEnd()),
                v.plannedBreakMinutes(),
                v.note());
        return get(id);
    }

    /**
     * Chức năng: Ngăn gọi trực tiếp API cập nhật lịch cũ không kiểm tra khoảng nghỉ chi tiết.
     * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thao tác), id (mã lịch), v (dữ liệu mới).
     * Xử lý & Kết quả: Luôn ném 409 CONFLICT yêu cầu dùng API work-time chi tiết.
     */
    @Transactional("scheduleTransactionManager")
    public ScheduleView update(AuthenticatedAccount actor, long id, ScheduleInput v) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Use detailed break-aware work time API");
    }

    /**
     * Chức năng: Cập nhật thông tin lịch làm việc sau khi đã xác thực khoảng nghỉ chi tiết.
     * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thao tác), id (mã lịch cần sửa), v (thông tin cập nhật).
     * Xử lý & Kết quả: Khóa dòng lịch (UPDLOCK, HOLDLOCK), kiểm tra trạng thái sửa được qua ScheduleStateService, khóa nhân viên, kiểm tra quyền/nghỉ phép/chồng lấn rồi UPDATE và trả về ScheduleView.
     */
    @Transactional("scheduleTransactionManager")
    ScheduleView updateWithVerifiedBreaks(AuthenticatedAccount actor, long id, ScheduleInput v) {
        validate(v);
        // Khóa dòng lịch cần sửa bằng UPDLOCK, HOLDLOCK để tránh hai luồng cập nhật đè lên nhau
        db.query("SELECT schedule_id FROM dbo.work_schedules WITH(UPDLOCK,HOLDLOCK) WHERE schedule_id=?",(rs,n)->rs.getLong(1),id);
        ScheduleView previous = get(id);
        // Kiểm tra trạng thái lịch có cho phép chỉnh sửa (chưa chốt/chưa hủy)
        if (scheduleStates != null)
            scheduleStates.requireEditable(id);

        // Immutable ownership: changing the employee means creating a distinct
        // schedule, not silently transferring.
        // Không cho phép chuyển lịch của nhân viên này sang nhân viên khác
        if (previous.employeeId() != v.employeeId()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Không được đổi chủ lịch");
        }

        lockEmployee(v.employeeId());
        previous = get(id);
        permissions.requireUpdate(actor, previous, v);

        // Chặn sửa nếu ca làm việc cũ đã đến giờ bắt đầu
        if (!LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).isBefore(previous.plannedStart())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ca đã bắt đầu, không được sửa lịch");
        }

        rejectStarted(v.plannedStart());
        // Chỉ kiểm tra lại trạng thái hoạt động của ca nếu người dùng đổi sang một shiftId khác
        if (!Objects.equals(previous.shiftId(), v.shiftId()) && v.shiftId() != null) {
            requireActiveShift(v.shiftId());
        }
        // Chỉ kiểm tra trùng đơn nghỉ phép khi khung giờ bắt đầu hoặc kết thúc có sự thay đổi
        if (!previous.plannedStart().equals(v.plannedStart()) || !previous.plannedEnd().equals(v.plannedEnd())) {
            assertNoApprovedLeave(v.employeeId(), v.plannedStart(), v.plannedEnd());
        }
        assertNoOverlap(v.employeeId(), v.plannedStart(), v.plannedEnd(), id);

        db.update(
                "UPDATE dbo.work_schedules SET shift_id=?,work_date=?,planned_start=?,planned_end=?,planned_break_minutes=?,note=? WHERE schedule_id=?",
                v.shiftId(),
                v.plannedStart().toLocalDate(),
                Timestamp.valueOf(v.plannedStart()),
                Timestamp.valueOf(v.plannedEnd()),
                v.plannedBreakMinutes(),
                v.note(),
                id);
        return get(id);
    }
}
