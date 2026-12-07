package com.hrm.service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service chỉ đọc phục vụ phát hiện nội bộ các bản ghi chấm công đã check-in nhưng quá hạn check-out.
 * Không làm mất hiệu lực bản ghi, không sửa giờ công, không gửi thông báo và yêu cầu nơi gọi
 * tự kiểm tra phân quyền HR/ADMIN theo phạm vi phòng ban trước khi hiển thị dữ liệu.
 *
 * @Service: Đánh dấu bean tầng nghiệp vụ trong Spring.
 */
/**
 * Read-only internal discovery of missing check-outs after the allowed
 * deadline.
 * Does not mark attendance invalid, edit recorded times, send notifications, or
 * expose employee data through a public API. Caller must enforce HR/ADMIN RBAC
 * and historical department scope before presenting any returned records.
 */
@Service
public class AttendanceMissingCheckoutQueryService {
    /**
     * Record đại diện cho một bản ghi chấm công thiếu check-out đã quá hạn:
     * lưu mã chấm công, mã nhân viên, mã ca làm việc, giờ kết thúc dự kiến,
     * giờ check-in đã ghi nhận và mốc hạn chót được phép check-out.
     */
    public record ExpiredCheckout(long attendanceId, long employeeId, long scheduleId,
            LocalDateTime scheduledEnd, LocalDateTime recordedCheckIn,
            LocalDateTime checkoutDeadline) {
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;

    /**
     * Chức năng: Hàm tạo mặc định được Spring tiêm JdbcTemplate và dùng đồng hồ hệ thống.
     * Đầu vào: @Autowired để Spring tự động tiêm JdbcTemplate kết nối CSDL.
     */
    @Autowired
    public AttendanceMissingCheckoutQueryService(JdbcTemplate jdbc) {
        this(jdbc, Clock.systemDefaultZone());
    }

    /**
     * Chức năng: Hàm tạo phạm vi package cho phép truyền Clock giả lập khi kiểm thử đơn vị.
     */
    // Package-visible for test injection of the server clock.
    AttendanceMissingCheckoutQueryService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * Chức năng: Truy vấn danh sách các bản ghi chấm công bị thiếu check-out đã quá hạn 2 giờ.
     * Đầu vào: limit (số lượng bản ghi tối đa cần lấy, hợp lệ trong khoảng 1..1000).
     *          @Transactional(readOnly = true) mở giao dịch chỉ đọc trên scheduleTransactionManager.
     * Xử lý & Kết quả: Nối bảng attendance_records với work_schedules theo cả schedule_id và employee_id,
     *                  lọc bản ghi hợp lệ đã check-in, chưa check-out và planned_end < hiện tại - 2 giờ;
     *                  trả về danh sách ExpiredCheckout sắp xếp theo giờ kết thúc dự kiến.
     */
    @Transactional(value = "scheduleTransactionManager", readOnly = true)
    public List<ExpiredCheckout> findExpiredCheckouts(int limit) {
        // Kiểm tra giới hạn số lượng bản ghi nhằm tránh truy vấn quá lớn
        if (limit < 1 || limit > 1000) {
            throw new IllegalArgumentException("limit must be between 1 and 1000");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        // Mốc giới hạn: ca có planned_end nhỏ hơn (now - 2 giờ) mới bị coi là quá hạn
        LocalDateTime maximumEnd = now.minusHours(2);
        // Strict boundary: at exactly end+2h the employee still may check out.
        // work_schedules.schedule_id/employee_id are joined to the attendance row
        // so an inconsistent orphan cannot be treated as valid evidence.
        return jdbc.query("""
                SELECT TOP (?) ar.attendance_id, ar.employee_id, ws.schedule_id,
                       ws.planned_end, ar.actual_start
                FROM dbo.attendance_records ar
                INNER JOIN dbo.work_schedules ws
                  ON ws.schedule_id = ar.schedule_id AND ws.employee_id = ar.employee_id
                WHERE ar.invalidated_at IS NULL AND ar.actual_start IS NOT NULL
                  AND ar.actual_end IS NULL
                  AND ws.planned_end < ?
                ORDER BY ws.planned_end, ar.attendance_id
                """, (rs, index) -> {
            LocalDateTime end = rs.getTimestamp(4).toLocalDateTime();
            LocalDateTime in = rs.getTimestamp(5).toLocalDateTime();
            return new ExpiredCheckout(rs.getLong(1), rs.getLong(2), rs.getLong(3),
                    end, in, end.plusHours(2));
        }, limit, Timestamp.valueOf(maximumEnd));
    }
}
