package com.hrm.service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Read-only attendance history for the authenticated employee only. */
/**
 * Service truy vấn lịch sử chấm công chỉ đọc (read-only) dành riêng cho nhân viên đang đăng nhập.
 * Đánh dấu {@code @Service} để Spring quản lý như một bean ở tầng nghiệp vụ, sử dụng JdbcTemplate truy vấn trực tiếp.
 */
@Service
public class AttendanceSelfHistoryQueryService {
    /**
     * Record đại diện cho một dòng lịch sử chấm công trả về cho nhân viên (chứa mã công, ca làm, giờ vào/ra, kết quả và trạng thái duyệt).
     */
    public record HistoryItem(long attendanceId, long scheduleId, LocalDate workDate,
            LocalDateTime actualStart, LocalDateTime actualEnd, int actualBreakMinutes,
            String attendanceResult, String verificationStatus) {
    }

    private final JdbcTemplate db;

    /**
     * Khởi tạo service truy vấn lịch sử chấm công với JdbcTemplate.
     */
    public AttendanceSelfHistoryQueryService(JdbcTemplate db) {
        this.db = db;
    }

    /**
     * Chức năng: Truy vấn danh sách lịch sử chấm công cá nhân của chính nhân viên đang đăng nhập theo khoảng ngày và phân trang.
     * Đầu vào / Annotation: {@code @Transactional(..., readOnly = true)} chạy giao dịch chỉ đọc trên transaction manager lịch làm việc;
     * nhận {@code actorAccountId} (ID tài khoản), khoảng ngày {@code from}-{@code to}, số trang {@code page} và kích thước {@code size}.
     * Xử lý & Kết quả: Kiểm tra tham số hợp lệ, xác thực tài khoản đang hoạt động thuộc vai trò EMPLOYEE, rồi truy vấn bảng
     * {@code dbo.attendance_records} và trả về danh sách {@link HistoryItem}.
     */
    @Transactional(value = "scheduleTransactionManager", readOnly = true)
    public List<HistoryItem> findMine(long actorAccountId, LocalDate from, LocalDate to,
            int page, int size) {
        // Kiểm tra tham số đầu vào hợp lệ: khoảng ngày không âm và tối đa 366 ngày, phân trang hợp lệ (size 1..100)
        if (actorAccountId <= 0 || from == null || to == null || from.isAfter(to)
                || to.isAfter(from.plusDays(366)) || page < 0 || size < 1 || size > 100
                || (long) page * size > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid attendance history query");
        }
        // Đối chiếu tài khoản đang hoạt động, có liên kết nhân viên và mang đúng vai trò EMPLOYEE
        List<Long> employees = db.queryForList("""
                SELECT a.employee_id FROM dbo.accounts a
                JOIN dbo.roles r ON r.role_id = a.role_id
                WHERE a.account_id = ? AND a.is_active = 1
                  AND a.employee_id IS NOT NULL AND r.role_code = 'EMPLOYEE'
                """, Long.class, actorAccountId);
        // Từ chối truy cập nếu không tìm thấy đúng một hồ sơ nhân viên hợp lệ
        if (employees.size() != 1 || employees.get(0) == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Employee attendance access denied");
        }
        // Truy vấn các bản ghi chấm công chưa bị vô hiệu hóa của nhân viên, sắp xếp mới nhất trước và phân trang bằng OFFSET/FETCH
        return db.query("""
                SELECT ar.attendance_id, ar.schedule_id, ar.work_date,
                       ar.actual_start, ar.actual_end, ar.actual_break_minutes,
                       ar.attendance_result, ar.verification_status
                FROM dbo.attendance_records ar
                WHERE ar.invalidated_at IS NULL AND ar.employee_id = ? AND ar.work_date >= ? AND ar.work_date <= ?
                ORDER BY ar.work_date DESC, ar.attendance_id DESC
                OFFSET ? ROWS FETCH NEXT ? ROWS ONLY
                """, (rs, i) -> new HistoryItem(
                rs.getLong("attendance_id"), rs.getLong("schedule_id"),
                rs.getDate("work_date").toLocalDate(),
                toDateTime(rs.getTimestamp("actual_start")),
                toDateTime(rs.getTimestamp("actual_end")),
                rs.getInt("actual_break_minutes"),
                rs.getString("attendance_result"),
                rs.getString("verification_status")),
                employees.get(0), from, to, page * size, size);
    }

    /**
     * Chức năng: Chuyển đổi đối tượng {@link Timestamp} từ SQL Server sang {@link LocalDateTime}.
     * Đầu vào: {@code v} - giá trị thời gian từ cột DB (có thể null).
     * Xử lý & Kết quả: Trả về {@code null} nếu {@code v} rỗng, ngược lại chuyển sang {@code LocalDateTime}.
     */
    private static LocalDateTime toDateTime(Timestamp v) {
        return v == null ? null : v.toLocalDateTime();
    }
}
