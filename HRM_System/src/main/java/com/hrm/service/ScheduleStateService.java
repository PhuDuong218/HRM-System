package com.hrm.service;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read-only, event-derived state for existing work_schedules (no schema
 * changes).
 */
/**
 * Service chỉ đọc dùng để xác định trạng thái vòng đời hiện tại của lịch làm việc (ACTIVE, EDIT_LOCKED, CANCELLED).
 * @Service đăng ký thành bean Spring; trạng thái được suy xuất từ cột cancelled_at và nhật ký sự kiện trên dbo.audit_logs.
 */
@Service
public class ScheduleStateService {
    /**
     * Các trạng thái nghiệp vụ của một lịch làm việc.
     */
    public enum State {
        // ACTIVE: Đang hiệu lực, cho phép chỉnh sửa; EDIT_LOCKED: Đã khóa chỉnh sửa; CANCELLED: Đã hủy hiệu lực
        ACTIVE, EDIT_LOCKED, CANCELLED
    }

    private final JdbcTemplate db;

    /**
     * Khởi tạo service với JdbcTemplate để truy vấn trạng thái lịch và audit log.
     */
    public ScheduleStateService(JdbcTemplate db) {
        this.db = db;
    }

    /**
     * Chức năng: Xác định trạng thái hiện tại của lịch làm việc dựa trên trạng thái hủy và sự kiện khóa/mở khóa mới nhất.
     * Đầu vào & Kết quả: Nhận scheduleId; kiểm tra bảng work_schedules và audit_logs, trả về State (ném 404 nếu ID không hợp lệ).
     */
    public State current(long scheduleId) {
        if (scheduleId <= 0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy lịch");
        // Ưu tiên kiểm tra cờ cancelled_at trực tiếp trên bảng work_schedules
        Long cancelled=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.work_schedules WHERE schedule_id=? AND cancelled_at IS NOT NULL",Long.class,scheduleId);
        if(cancelled!=null && cancelled>0)return State.CANCELLED;
        // Nếu chưa hủy, đọc sự kiện khóa/mở khóa/hủy gần nhất trong audit_logs để suy ra trạng thái
        var rows = db.query("""
                SELECT TOP (1) action FROM dbo.audit_logs
                WHERE target_table='work_schedules' AND target_record_key=?
                  AND action IN ('WORK_SCHEDULE_EDIT_LOCKED',
                                 'WORK_SCHEDULE_EDIT_UNLOCKED', 'WORK_SCHEDULE_CANCELLED')
                ORDER BY occurred_at DESC, audit_id DESC
                """, (rs, index) -> rs.getString(1), Long.toString(scheduleId));
        if (rows.isEmpty())
            return State.ACTIVE;
        return switch (rows.get(0)) {
            case "WORK_SCHEDULE_EDIT_LOCKED" -> State.EDIT_LOCKED;
            case "WORK_SCHEDULE_CANCELLED" -> State.CANCELLED;
            default -> State.ACTIVE;
        };
    }

    /** Call inside the same scheduleTransactionManager transaction as the write. */
    /**
     * Chức năng: Xác nhận lịch làm việc vẫn còn hiệu lực (chưa bị hủy) trước khi thực hiện nghiệp vụ liên quan như chấm công.
     * Đầu vào & Kết quả: Nhận scheduleId; ném 409 Conflict nếu lịch đang ở trạng thái CANCELLED.
     */
    public void requireEffective(long scheduleId) {
        if (current(scheduleId) == State.CANCELLED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lịch đã hủy hiệu lực");
    }

    /**
     * Chức năng: Xác nhận lịch làm việc đang ở trạng thái ACTIVE (chưa hủy và chưa bị khóa sửa) trước khi cho phép chỉnh sửa.
     * Đầu vào & Kết quả: Nhận scheduleId; ném 409 Conflict kèm thông báo cụ thể nếu lịch đã hủy hoặc đã khóa chỉnh sửa.
     */
    public void requireEditable(long scheduleId) {
        State state = current(scheduleId);
        if (state != State.ACTIVE)
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    state == State.CANCELLED ? "Lịch đã hủy hiệu lực" : "Lịch đã khóa chỉnh sửa");
    }
}
