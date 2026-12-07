package com.hrm.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Pure OT policy: no persistence, no permission assumptions, no database
 * access.
 * A policy guard only; approval and payroll MUST NOT rely on this class alone.
 */
/**
 * Lớp quy tắc nghiệp vụ thuần túy cho tăng ca (OT): không lưu trữ, không kiểm tra quyền, không truy cập CSDL.
 * Cung cấp các hằng số và hàm kiểm tra điều kiện cơ bản như hạn nộp bù, hạn đăng ký trước và trần 12 giờ/ngày.
 */
public final class OvertimePolicy {
    /** Constructor riêng tư để ngăn khởi tạo đối tượng từ lớp tiện ích tĩnh này. */
    private OvertimePolicy() {
    }

    /** Giới hạn tổng số phút làm việc thuần (công chuẩn + OT) tối đa trong một ngày: 12 giờ (720 phút). */
    public static final long DAILY_NET_MINUTES_LIMIT = 12L * 60;

    /** Day counting is calendar-based; no weekend/holiday exclusions. */
    /**
     * Chức năng: Tính ngày hạn chót được phép nộp bù đơn OT (tối đa 3 ngày lịch sau ngày làm OT).
     * Đầu vào: ngày làm việc OT ({@code otWorkDate}).
     * Xử lý & Kết quả: Cộng thêm 3 ngày lịch vào {@code otWorkDate} và trả về {@link LocalDate}.
     */
    public static LocalDate retroactiveLastDate(LocalDate otWorkDate) {
        return Objects.requireNonNull(otWorkDate).plusDays(3);
    }

    /**
     * Chức năng: Kiểm tra ngày nộp đơn có còn nằm trong thời hạn cho phép nộp bù hay không.
     * Đầu vào: ngày làm OT ({@code otWorkDate}) và ngày nộp đơn ({@code submittedOn}).
     * Xử lý & Kết quả: Trả về {@code true} nếu {@code submittedOn} không vượt quá {@link #retroactiveLastDate}.
     */
    public static boolean withinSubmissionWindow(LocalDate otWorkDate, LocalDate submittedOn) {
        Objects.requireNonNull(otWorkDate);
        Objects.requireNonNull(submittedOn);
        return !submittedOn.isAfter(retroactiveLastDate(otWorkDate));
    }

    /**
     * Max days (calendar) an OT may be registered ahead of its work date (answer
     * Q10).
     */
    /** Số ngày lịch tối đa cho phép đăng ký đơn OT trước ngày thực hiện (30 ngày). */
    public static final int MAX_ADVANCE_DAYS = 30;

    /**
     * Chức năng: Kiểm tra ngày làm OT có nằm trong giới hạn đăng ký trước tối đa 30 ngày hay không.
     * Đầu vào: {@code otWorkDate} và {@code submittedOn}.
     * Xử lý & Kết quả: Trả về {@code true} nếu {@code otWorkDate} không sau {@code submittedOn + 30 ngày}.
     */
    public static boolean withinAdvanceWindow(LocalDate otWorkDate, LocalDate submittedOn) {
        Objects.requireNonNull(otWorkDate);
        Objects.requireNonNull(submittedOn);
        return !otWorkDate.isAfter(submittedOn.plusDays(MAX_ADVANCE_DAYS));
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ cơ bản của thông tin đơn đăng ký OT.
     * Đầu vào: thời gian bắt đầu ({@code start}), kết thúc ({@code end}) và lý do ({@code reason}).
     * Xử lý & Kết quả: Ném {@link IllegalArgumentException} nếu kết thúc không sau bắt đầu hoặc lý do bị bỏ trống.
     */
    public static void validateRequest(LocalDateTime start, LocalDateTime end, String reason) {
        Objects.requireNonNull(start, "requested start");
        Objects.requireNonNull(end, "requested end");
        if (!end.isAfter(start))
            throw new IllegalArgumentException("requested_end must be after requested_start");
        if (reason == null || reason.isBlank())
            throw new IllegalArgumentException("OT reason is required");
    }

    /**
     * Chức năng: Kiểm tra hai khoảng thời gian nửa mở {@code [start, end)} có giao nhau hay không.
     * Đầu vào: hai cặp thời điểm {@code (aStart, aEnd)} và {@code (bStart, bEnd)}.
     * Xử lý & Kết quả: Trả về {@code true} nếu hai khoảng có phần trùng (chỉ chạm đầu mút không tính là trùng).
     */
    public static boolean overlaps(LocalDateTime aStart, LocalDateTime aEnd,
            LocalDateTime bStart, LocalDateTime bEnd) {
        if (aStart == null || aEnd == null || bStart == null || bEnd == null ||
                !aEnd.isAfter(aStart) || !bEnd.isAfter(bStart)) {
            throw new IllegalArgumentException("Invalid interval");
        }
        // Half-open [start,end): touching endpoints is not an overlap.
        return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
    }

    /**
     * Chức năng: Tính số phút OT thuần bằng tổng phút khoảng OT trừ đi số phút nghỉ.
     * Đầu vào: {@code start}, {@code end} và {@code breakMinutes}.
     * Xử lý & Kết quả: Kiểm tra giờ nghỉ không vượt quá tổng thời gian và trả về số phút thuần.
     */
    public static long netMinutes(LocalDateTime start, LocalDateTime end, long breakMinutes) {
        if (start == null || end == null || !end.isAfter(start) || breakMinutes < 0)
            throw new IllegalArgumentException("Invalid actual OT interval or break");
        long gross = Duration.between(start, end).toMinutes();
        if (breakMinutes > gross)
            throw new IllegalArgumentException("Break exceeds gross OT duration");
        return gross - breakMinutes;
    }

    /** Caller must provide complete, independently computed daily net totals. */
    /**
     * Chức năng: Kiểm tra tổng thời gian làm việc thuần trong ngày (công chuẩn + OT) không vượt quá 12 giờ.
     * Đầu vào: phút công chuẩn thuần ({@code regularNetMinutes}) và phút OT thuần ({@code overtimeNetMinutes}).
     * Xử lý & Kết quả: Ném {@link IllegalArgumentException} nếu bất kỳ giá trị nào âm hoặc tổng vượt quá 720 phút.
     */
    public static void requireDailyLimit(long regularNetMinutes, long overtimeNetMinutes) {
        if (regularNetMinutes < 0 || overtimeNetMinutes < 0 ||
                regularNetMinutes > DAILY_NET_MINUTES_LIMIT ||
                overtimeNetMinutes > DAILY_NET_MINUTES_LIMIT ||
                regularNetMinutes + overtimeNetMinutes > DAILY_NET_MINUTES_LIMIT) {
            throw new IllegalArgumentException("Daily net work exceeds 12 hours");
        }
    }

    /** Actual net time cannot be assumed to equal approved/requested time. */
    /**
     * Chức năng: Kiểm tra khung giờ OT thực tế có nằm trọn trong khung giờ đã được duyệt hay không.
     * Đầu vào: khung đã duyệt ({@code approvedStart}, {@code approvedEnd}) và khung thực tế ({@code actualStart}, {@code actualEnd}).
     * Xử lý & Kết quả: Xác thực hai khoảng thời gian rồi trả về {@code true} nếu khung thực tế nằm gọn trong khung duyệt.
     */
    public static boolean actualWithinApprovedInterval(LocalDateTime approvedStart,
            LocalDateTime approvedEnd,
            LocalDateTime actualStart,
            LocalDateTime actualEnd) {
        validateRequest(approvedStart, approvedEnd, "approved");
        validateRequest(actualStart, actualEnd, "actual");
        return !actualStart.isBefore(approvedStart) && !actualEnd.isAfter(approvedEnd);
    }
}
