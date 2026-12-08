package com.hrm.service;

import com.hrm.dto.DetailedWorkTimeDTOs.*;
import com.hrm.dto.WorkTimeDTOs.*;
import com.hrm.security.AuthenticatedAccount;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Strict, additive write entry points for the new break-detail schema.
 * All writes occur in the existing scheduleTransactionManager transaction.
 * Historic LEGACY_UNVERIFIED schedules are never modified by these methods.
 */
/**
 * Service xử lý nghiệp vụ quản lý giờ nghỉ chi tiết cho ca làm việc và lịch làm việc.
 * Đảm bảo tính nhất quán dữ liệu theo mô hình transactional ({@code @Service}), không làm ảnh hưởng các lịch cũ dạng LEGACY_UNVERIFIED.
 */
@Service
public class DetailedWorkTimeService {
    private final JdbcTemplate db;
    private final WorkShiftService shifts;
    private final WorkScheduleService schedules;

    /**
     * Khởi tạo service với các thành phần truy xuất CSDL và quản lý ca/lịch làm việc.
     *
     * @param db đối tượng JdbcTemplate thao tác trực tiếp với bảng chi tiết giờ nghỉ
     * @param shifts service xử lý nghiệp vụ ca làm việc mẫu
     * @param schedules service xử lý nghiệp vụ lịch làm việc của nhân viên
     */
    public DetailedWorkTimeService(JdbcTemplate db, WorkShiftService shifts, WorkScheduleService schedules) {
        this.db = db;
        this.shifts = shifts;
        this.schedules = schedules;
    }

    /**
     * Tạo ngoại lệ xung đột dữ liệu nghiệp vụ (HTTP 409 Conflict).
     *
     * @param reason thông báo lý do xung đột
     * @return đối tượng ResponseStatusException với mã trạng thái 409
     */
    private static ResponseStatusException conflict(String reason) {
        return new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }

    /**
     * Tạo ngoại lệ dữ liệu đầu vào không hợp lệ (HTTP 400 Bad Request).
     *
     * @param reason thông báo lỗi chi tiết
     * @return đối tượng ResponseStatusException với mã trạng thái 400
     */
    private static ResponseStatusException bad(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    /**
     * Kiểm tra tính hợp lệ và sắp xếp danh sách khoảng nghỉ theo phút lệch (offset) của ca làm việc mẫu.
     *
     * @param value danh sách khoảng nghỉ cần kiểm tra
     * @param shift thông tin ca làm việc mẫu chứa giờ bắt đầu, kết thúc và tổng phút nghỉ
     * @return danh sách khoảng nghỉ đã được sắp xếp theo thứ tự thời gian bắt đầu
     */
    private static List<OffsetBreak> offsetBreaks(List<OffsetBreak> value, ShiftInput shift) {
        if (value == null || shift == null || shift.startTime() == null || shift.endTime() == null)
            throw bad("Missing shift/break details");
        long duration = Duration.between(shift.startTime(), shift.endTime()).toMinutes()
                + (long) shift.endDayOffset() * 1440;
        // Tổng thời lượng ca phải dương và không vượt quá 24 giờ (1440 phút).
        if (duration <= 0 || duration > 1440)
            throw bad("Invalid shift duration");
        List<OffsetBreak> sorted = new ArrayList<>(value);
        if (sorted.stream().anyMatch(Objects::isNull))
            throw bad("Null shift break");
        sorted.sort(Comparator.comparingInt(OffsetBreak::startMinute));
        long total = 0;
        int end = 0;
        // Kiểm tra từng khoảng nghỉ không âm, không chồng lấn và nằm gọn trong thời lượng ca.
        for (OffsetBreak b : sorted) {
            if (b.startMinute() < end || b.startMinute() < 0 || b.endMinute() <= b.startMinute()
                    || b.endMinute() > duration)
                throw bad("Invalid/overlapping shift break");
            total += b.endMinute() - b.startMinute();
            end = b.endMinute();
        }
        // Tổng thời gian các khoảng nghỉ chi tiết phải khớp với breakMinutes khai báo trên ca.
        if (total != shift.breakMinutes())
            throw bad("breakMinutes must equal sum of shift breaks");
        return sorted;
    }

    /**
     * Kiểm tra tính hợp lệ và sắp xếp danh sách khoảng nghỉ theo mốc thời gian cụ thể của lịch làm việc.
     *
     * @param value danh sách khoảng nghỉ theo thời gian thực
     * @param schedule thông tin lịch làm việc dự kiến của nhân viên
     * @return danh sách khoảng nghỉ đã được sắp xếp tăng dần theo thời điểm bắt đầu
     */
    private static List<TimedBreak> timedBreaks(List<TimedBreak> value, ScheduleInput schedule) {
        if (value == null || schedule == null || schedule.plannedStart() == null || schedule.plannedEnd() == null)
            throw bad("Missing schedule/break details");
        List<TimedBreak> sorted = new ArrayList<>(value);
        if (sorted.stream().anyMatch(b -> b == null || b.start() == null || b.end() == null))
            throw bad("Null schedule break");
        sorted.sort(Comparator.comparing(TimedBreak::start));
        LocalDateTime end = null;
        long total = 0;
        // Đảm bảo từng khoảng nghỉ nằm trong khung giờ lịch, không chồng chéo và tròn phút.
        for (TimedBreak b : sorted) {
            if (b.start().isBefore(schedule.plannedStart()) || b.end().isAfter(schedule.plannedEnd())
                    || !b.start().isBefore(b.end()) || (end != null && b.start().isBefore(end)))
                throw bad("Invalid/overlapping schedule break");
            long seconds = Duration.between(b.start(), b.end()).getSeconds();
            if (b.start().getSecond() != 0 || b.end().getSecond() != 0 || b.start().getNano() != 0
                    || b.end().getNano() != 0
                    || seconds % 60 != 0)
                throw bad("Break boundaries must be whole minutes");
            total += seconds / 60;
            end = b.end();
        }
        // Tổng thời lượng các khoảng nghỉ phải bằng plannedBreakMinutes của lịch.
        if (total != schedule.plannedBreakMinutes())
            throw bad("plannedBreakMinutes must equal sum of detailed breaks");
        return sorted;
    }

    /**
     * Tạo mới ca làm việc mẫu kèm danh sách khoảng nghỉ chi tiết trong một giao dịch ({@code @Transactional("scheduleTransactionManager")}).
     *
     * @param actor tài khoản quản trị viên đang thực hiện thao tác
     * @param request dữ liệu ca làm việc và các khoảng nghỉ theo phút lệch
     * @return thông tin ca làm việc vừa tạo qua WorkShiftService
     */
    @Transactional("scheduleTransactionManager")
    public ShiftView createShift(AuthenticatedAccount actor, ShiftWithBreaks request) {
        if (request == null)
            throw bad("Missing body");
        List<OffsetBreak> breaks = offsetBreaks(request.breaks(), request.shift());
        shiftBreaks(0); // Check detailed storage before inserting the parent shift.
        ShiftView shift = shifts.createWithVerifiedBreaks(actor, request.shift());
        writeShiftBreaks(shift.shiftId(), breaks);
        return shift;
    }

    /**
     * Cập nhật thông tin ca làm việc mẫu và thay thế bộ khoảng nghỉ chi tiết mới ({@code @Transactional("scheduleTransactionManager")}).
     *
     * @param actor tài khoản thực hiện cập nhật
     * @param id mã định danh ca làm việc cần cập nhật
     * @param request dữ liệu ca làm việc và danh sách khoảng nghỉ mới
     * @return thông tin ca làm việc sau khi cập nhật
     */
    @Transactional("scheduleTransactionManager")
    public ShiftView updateShift(AuthenticatedAccount actor, long id, ShiftWithBreaks request) {
        if (request == null)
            throw bad("Missing body");
        List<OffsetBreak> breaks = offsetBreaks(request.breaks(), request.shift());
        shiftBreaks(id); // Fail clearly if the migration has not been applied.
        // Preserve old schedules as snapshots. The original service also protects
        // changes to used shift time.
        ShiftView result = shifts.updateWithVerifiedBreaks(actor, id, request.shift());
        // Đánh dấu hết hiệu lực các khoảng nghỉ cũ trước khi chèn bộ khoảng nghỉ mới.
        db.update(
                "UPDATE dbo.work_shift_breaks SET superseded_at=SYSUTCDATETIME() WHERE shift_id=? AND superseded_at IS NULL",
                id);
        writeShiftBreaks(id, breaks);
        return result;
    }

    /**
     * Lưu danh sách khoảng nghỉ chi tiết của ca làm việc vào bảng dbo.work_shift_breaks.
     *
     * @param id mã ca làm việc
     * @param breaks danh sách khoảng nghỉ đã kiểm tra hợp lệ
     */
    private void writeShiftBreaks(long id, List<OffsetBreak> breaks) {
        for (OffsetBreak b : breaks) {
            db.update(
                    "INSERT INTO dbo.work_shift_breaks(shift_id,break_start_offset_minutes,break_end_offset_minutes) VALUES(?,?,?)",
                    id, b.startMinute(), b.endMinute());
        }
    }

    /**
     * Tạo mới lịch làm việc cho nhân viên kèm giờ nghỉ chi tiết và kiểm tra giới hạn giờ công ngày ({@code @Transactional("scheduleTransactionManager")}).
     *
     * @param actor tài khoản thực hiện phân ca
     * @param request dữ liệu lịch làm việc và danh sách khoảng nghỉ
     * @return thông tin lịch làm việc vừa tạo qua WorkScheduleService
     */
    @Transactional("scheduleTransactionManager")
    public ScheduleView createSchedule(AuthenticatedAccount actor, ScheduleWithBreaks request) {
        if (request == null)
            throw bad("Missing body");
        ScheduleInput schedule = request.schedule();
        List<TimedBreak> breaks = resolveBreaks(schedule, request.breaks());
        ScheduleView created = schedules.createWithVerifiedBreaks(actor, schedule);
        writeScheduleBreaks(created.scheduleId(), breaks);
        verifyDailyLimit(schedule.employeeId(), schedule.plannedStart(), schedule.plannedEnd());
        return created;
    }

    /**
     * Cập nhật lịch làm việc đã xác thực chi tiết giờ nghỉ và kiểm tra lại giới hạn giờ làm trong ngày ({@code @Transactional("scheduleTransactionManager")}).
     *
     * @param actor tài khoản thực hiện cập nhật
     * @param id mã lịch làm việc cần chỉnh sửa
     * @param request dữ liệu lịch và khoảng nghỉ mới
     * @return thông tin lịch làm việc sau khi cập nhật
     */
    @Transactional("scheduleTransactionManager")
    public ScheduleView updateSchedule(AuthenticatedAccount actor, long id, ScheduleWithBreaks request) {
        if (request == null)
            throw bad("Missing body");
        ScheduleInput schedule = request.schedule();
        List<TimedBreak> breaks = resolveBreaks(schedule, request.breaks());
        // Khóa dòng bản ghi để kiểm tra trạng thái, không cho phép âm thầm chuyển lịch LEGACY sang VERIFIED.
        String status = db.query(
                "SELECT break_detail_status FROM dbo.work_schedules WITH(UPDLOCK,HOLDLOCK) WHERE schedule_id=?",
                rs -> rs.next() ? rs.getString(1) : null, id);
        if (!"VERIFIED".equals(status))
            throw conflict("Legacy schedule cannot be silently converted to VERIFIED");
        ScheduleView previous = schedules.get(id);
        ScheduleView updated = schedules.updateWithVerifiedBreaks(actor, id, schedule);
        // Đánh dấu hết hiệu lực các khoảng nghỉ cũ của lịch trước khi lưu bộ mới.
        db.update(
                "UPDATE dbo.work_schedule_breaks SET superseded_at=SYSUTCDATETIME() WHERE schedule_id=? AND superseded_at IS NULL",
                id);
        writeScheduleBreaks(id, breaks);
        // Kiểm tra lại giới hạn tổng giờ làm trong ngày cho cả khoảng thời gian cũ và mới.
        verifyDailyLimit(schedule.employeeId(), previous.plannedStart(), previous.plannedEnd());
        verifyDailyLimit(schedule.employeeId(), schedule.plannedStart(), schedule.plannedEnd());
        return updated;
    }

    /**
     * Xác định danh sách khoảng nghỉ chuẩn cho lịch làm việc (dựa theo ca mẫu hoặc dữ liệu gửi lên).
     *
     * @param schedule thông tin lịch làm việc
     * @param supplied danh sách khoảng nghỉ do client gửi lên
     * @return danh sách khoảng nghỉ theo mốc thời gian thực đã được kiểm tra hợp lệ
     */
    private List<TimedBreak> resolveBreaks(ScheduleInput schedule, List<TimedBreak> supplied) {
        if (schedule == null)
            throw bad("Missing schedule");
        if (schedule.shiftId() == null)
            return timedBreaks(supplied, schedule);
        ShiftView shift = shifts.get(schedule.shiftId());
        // Không cho phép tạo hoặc cập nhật lịch gắn với ca mẫu đã ngừng hoạt động.
        if (!shift.active())
            throw conflict("Inactive shift");
        // For a schedule tied to a template, enforce the template snapshot instead of
        // accepting arbitrary breaks.
        long templateMinutes = Duration.between(shift.startTime(), shift.endTime()).toMinutes()
                + 1440L * shift.endDayOffset();
        long scheduleMinutes = Duration.between(schedule.plannedStart(), schedule.plannedEnd()).toMinutes();
        // Đối chiếu giờ bắt đầu và tổng thời lượng lịch phải khớp với ca mẫu.
        if (!shift.startTime().equals(schedule.plannedStart().toLocalTime()) || templateMinutes != scheduleMinutes)
            throw bad("Schedule duration/start differs from shift template");
        List<OffsetBreak> source = db.query(
                "SELECT break_start_offset_minutes,break_end_offset_minutes FROM dbo.work_shift_breaks WITH(HOLDLOCK) WHERE shift_id=? AND superseded_at IS NULL ORDER BY break_start_offset_minutes",
                (rs, i) -> new OffsetBreak(rs.getInt(1), rs.getInt(2)), schedule.shiftId());
        if (source.isEmpty() && shift.breakMinutes() > 0)
            throw conflict("Shift template has no verified detailed break data");
        List<TimedBreak> copied = source.stream()
                .map(b -> new TimedBreak(schedule.plannedStart().plusMinutes(b.startMinute()),
                        schedule.plannedStart().plusMinutes(b.endMinute())))
                .toList();
        // Nếu client có truyền khoảng nghỉ thì bắt buộc phải khớp hoàn toàn với khoảng nghỉ sao chép từ ca mẫu.
        if (supplied != null && !supplied.isEmpty() && !supplied.equals(copied))
            throw bad("Schedule breaks must match shift template");
        return timedBreaks(copied, schedule);
    }

    /**
     * Lưu các khoảng nghỉ chi tiết của lịch vào dbo.work_schedule_breaks và đánh dấu trạng thái VERIFIED.
     *
     * @param id mã lịch làm việc
     * @param breaks danh sách khoảng nghỉ đã xác thực
     */
    private void writeScheduleBreaks(long id, List<TimedBreak> breaks) {
        for (TimedBreak b : breaks) {
            db.update("INSERT dbo.work_schedule_breaks(schedule_id,break_start,break_end) VALUES(?,?,?)",
                    id, Timestamp.valueOf(b.start()), Timestamp.valueOf(b.end()));
        }
        db.update("UPDATE dbo.work_schedules SET break_detail_status='VERIFIED' WHERE schedule_id=?", id);
    }

    /**
     * Kiểm tra tổng giờ làm việc thực tế (đã trừ giờ nghỉ) của nhân viên không vượt quá giới hạn ngày theo quy định.
     *
     * @param employeeId mã nhân viên
     * @param start thời điểm bắt đầu khoảng thời gian cần kiểm tra
     * @param end thời điểm kết thúc khoảng thời gian cần kiểm tra
     */
    private void verifyDailyLimit(long employeeId, LocalDateTime start, LocalDateTime end) {
        LocalDateTime from = start.toLocalDate().atStartOfDay();
        LocalDateTime to = end.toLocalDate().plusDays(1).atStartOfDay();
        // Truy vấn tất cả lịch còn hiệu lực của nhân viên có giao với khung ngày cần kiểm tra.
        List<Object[]> rows = db.query("""
                SELECT schedule_id, planned_start, planned_end, break_detail_status
                FROM dbo.work_schedules WITH(HOLDLOCK)
                WHERE cancelled_at IS NULL AND employee_id=? AND planned_start<? AND planned_end>?
                """, (rs, i) -> new Object[] { rs.getLong(1), rs.getTimestamp(2).toLocalDateTime(),
                rs.getTimestamp(3).toLocalDateTime(), rs.getString(4) }, employeeId, Timestamp.valueOf(to),
                Timestamp.valueOf(from));
        List<DailyWorkLimitPolicy.WorkSegment> segments = new ArrayList<>();
        for (Object[] row : rows) {
            long id = (Long) row[0];
            // Từ chối xác thực nếu tồn tại lịch cũ (LEGACY) chưa có dữ liệu giờ nghỉ chi tiết.
            if (!"VERIFIED".equals(row[3]))
                throw conflict("Cannot verify daily hours: legacy schedule " + id + " lacks detailed breaks");
            List<DailyWorkLimitPolicy.Interval> breaks = db.query(
                    "SELECT break_start,break_end FROM dbo.work_schedule_breaks WITH(HOLDLOCK) WHERE schedule_id=? AND superseded_at IS NULL ORDER BY break_start",
                    (rs, i) -> new DailyWorkLimitPolicy.Interval(rs.getTimestamp(1).toLocalDateTime(),
                            rs.getTimestamp(2).toLocalDateTime()),
                    id);
            segments.add(new DailyWorkLimitPolicy.WorkSegment(new DailyWorkLimitPolicy.Interval(
                    (LocalDateTime) row[1], (LocalDateTime) row[2]), breaks));
        }
        try {
            // Áp dụng quy tắc kiểm tra tổng giờ làm tối đa trong ngày thông qua DailyWorkLimitPolicy.
            DailyWorkLimitPolicy.requireWithinDailyLimit(segments);
        } catch (IllegalArgumentException ex) {
            throw bad(ex.getMessage());
        }
    }

    /**
     * Lấy danh sách khoảng nghỉ chi tiết đang có hiệu lực của một lịch làm việc.
     *
     * @param scheduleId mã lịch làm việc
     * @return danh sách khoảng nghỉ theo thời gian thực sắp xếp theo giờ bắt đầu
     */
    public List<TimedBreak> scheduleBreaks(long scheduleId) {
        return db.query(
                "SELECT break_start,break_end FROM dbo.work_schedule_breaks WHERE schedule_id=? AND superseded_at IS NULL ORDER BY break_start",
                (rs, i) -> new TimedBreak(rs.getTimestamp(1).toLocalDateTime(), rs.getTimestamp(2).toLocalDateTime()),
                scheduleId);
    }

    /**
     * Lấy danh sách khoảng nghỉ chi tiết đang có hiệu lực của một ca làm việc mẫu.
     *
     * @param shiftId mã ca làm việc
     * @return danh sách khoảng nghỉ theo phút lệch, hoặc ném lỗi 503 nếu chưa chạy migration bảng
     */
    public List<OffsetBreak> shiftBreaks(long shiftId) {
        try {
            return db.query(
                "SELECT break_start_offset_minutes,break_end_offset_minutes FROM dbo.work_shift_breaks WHERE shift_id=? AND superseded_at IS NULL ORDER BY break_start_offset_minutes",
                (rs, i) -> new OffsetBreak(rs.getInt(1), rs.getInt(2)), shiftId);
        // Báo lỗi SERVICE_UNAVAILABLE nếu schema bảng dbo.work_shift_breaks chưa được khởi tạo.
        } catch (BadSqlGrammarException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Kho lưu khoảng nghỉ chưa sẵn sàng. Kiểm tra migration 004_work_shift_breaks.sql và schema dbo.work_shift_breaks.", ex);
        }
    }
}
