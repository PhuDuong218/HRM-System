package com.hrm.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Pure business-time rules for employee self check-in/out.
 *
 * This class does NOT provide an endpoint, persist attendance, or authenticate
 * employees. A trusted service must supply the server-observed timestamp,
 * a validated owned schedule, and concurrency-safe database operations.
 */
/**
 * Lớp quy tắc nghiệp vụ thuần túy cho thao tác tự check-in và check-out của nhân viên.
 * Không cung cấp API endpoint, không tự lưu DB hay xác thực tài khoản; service gọi phải cung cấp giờ máy chủ đáng tin cậy và lịch ca hợp lệ.
 */
public final class AttendanceClockPolicy {

    /**
     * Hàm khởi tạo private để ngăn việc tạo instance cho lớp tiện ích chỉ chứa hằng số và hàm tĩnh.
     */
    private AttendanceClockPolicy() {
    }

    // Số phút tối đa cho phép nhân viên check-in sớm trước giờ bắt đầu ca.
    public static final int CHECK_IN_WINDOW_MINUTES = 30;
    // Số phút tối đa cho phép nhân viên check-out muộn sau giờ kết thúc ca.
    public static final int CHECK_OUT_AFTER_END_MINUTES = 120;

    /**
     * Record kết quả đánh giá check-in gồm trạng thái được phép hay không (allowed) và số phút đi muộn (lateMinutes).
     */
    public record CheckInDecision(boolean allowed, long lateMinutes) {
    }

    /**
     * Record kết quả đánh giá check-out gồm trạng thái được phép hay không (allowed) và cờ đánh dấu về sớm (earlyDeparture).
     */
    public record CheckOutDecision(boolean allowed, boolean earlyDeparture) {
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của khung giờ ca làm việc (không null và giờ kết thúc phải sau giờ bắt đầu).
     * Đầu vào: plannedStart (giờ vào ca dự kiến), plannedEnd (giờ tan ca dự kiến).
     * Xử lý & Kết quả: Ném IllegalArgumentException nếu thời gian ca không hợp lệ.
     */
    private static void validateShift(LocalDateTime plannedStart, LocalDateTime plannedEnd) {
        Objects.requireNonNull(plannedStart, "plannedStart");
        Objects.requireNonNull(plannedEnd, "plannedEnd");
        if (!plannedEnd.isAfter(plannedStart)) {
            throw new IllegalArgumentException("The absolute shift end must be after start");
        }
    }

    /**
     * Chức năng: Đánh giá nhân viên có được phép check-in tại thời điểm máy chủ hiện tại hay không và tính số phút đi muộn.
     * Đầu vào: Khung giờ ca dự kiến (plannedStart, plannedEnd) và thời gian máy chủ (serverNow).
     * Xử lý & Kết quả: Hợp lệ từ trước giờ vào ca 30 phút đến trước giờ tan ca; mọi độ trễ sau plannedStart đều làm tròn lên 1 phút, trả về CheckInDecision.
     */
    public static CheckInDecision checkIn(
            LocalDateTime plannedStart, LocalDateTime plannedEnd, LocalDateTime serverNow) {
        validateShift(plannedStart, plannedEnd);
        Objects.requireNonNull(serverNow, "serverNow");
        boolean allowed = !serverNow.isBefore(plannedStart.minusMinutes(CHECK_IN_WINDOW_MINUTES))
                && serverNow.isBefore(plannedEnd);
        // For exact subminute lateness, round UP: any arrival after plannedStart is
        // late.
        long lateMinutes = serverNow.isAfter(plannedStart)
                ? (Duration.between(plannedStart, serverNow).toNanos() + 59_999_999_999L) / 60_000_000_000L
                : 0;
        return new CheckInDecision(allowed, allowed ? lateMinutes : 0);
    }

    /**
     * Chức năng: Đánh giá nhân viên có được phép check-out tại thời điểm máy chủ hiện tại hay không và xác định có về sớm không.
     * Đầu vào: Khung giờ ca dự kiến, thời điểm đã check-in (recordedCheckIn) và giờ máy chủ (serverNow).
     * Xử lý & Kết quả: Bắt buộc đã có check-in, serverNow phải sau giờ check-in và không vượt quá 120 phút sau giờ tan ca; trả về CheckOutDecision.
     */
    public static CheckOutDecision checkOut(
            LocalDateTime plannedStart, LocalDateTime plannedEnd,
            LocalDateTime recordedCheckIn, LocalDateTime serverNow) {
        validateShift(plannedStart, plannedEnd);
        Objects.requireNonNull(serverNow, "serverNow");
        // Chưa có giờ check-in thì không thể thực hiện check-out.
        if (recordedCheckIn == null)
            return new CheckOutDecision(false, false);
        boolean allowed = serverNow.isAfter(recordedCheckIn)
                && !serverNow.isAfter(plannedEnd.plusMinutes(CHECK_OUT_AFTER_END_MINUTES));
        return new CheckOutDecision(allowed, allowed && serverNow.isBefore(plannedEnd));
    }

    /** Touching boundaries are allowed, positive-duration overlap is not. */
    /**
     * Chức năng: Kiểm tra hai khoảng thời gian chấm công có giao nhau với thời lượng dương hay không (chạm biên vẫn hợp lệ).
     * Đầu vào: Cặp thời gian bắt đầu và kết thúc của hai khoảng cần kiểm tra.
     * Xử lý & Kết quả: Xác thực cả hai khoảng có độ dài dương rồi trả về true nếu bị chồng chéo thời gian.
     */
    public static boolean overlaps(
            LocalDateTime firstStart, LocalDateTime firstEnd,
            LocalDateTime secondStart, LocalDateTime secondEnd) {
        Objects.requireNonNull(firstStart);
        Objects.requireNonNull(firstEnd);
        Objects.requireNonNull(secondStart);
        Objects.requireNonNull(secondEnd);
        // Yêu cầu mỗi khoảng thời gian chấm công phải có thời lượng dương trước khi kiểm tra chồng chéo.
        if (!firstEnd.isAfter(firstStart) || !secondEnd.isAfter(secondStart)) {
            throw new IllegalArgumentException("Attendance intervals must have positive duration");
        }
        return firstStart.isBefore(secondEnd) && secondStart.isBefore(firstEnd);
    }
}
