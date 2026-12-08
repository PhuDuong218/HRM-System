package com.hrm.service;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Lớp quy tắc nghiệp vụ thuần túy phân loại tình trạng quá hạn check-out chấm công;
 * không thực hiện ghi CSDL, gửi thông báo hay chuyển trạng thái bản ghi.
 */
/**
 * Pure deadline classification; no writes, notifications or status transitions.
 */
public final class AttendanceMissingCheckoutPolicy {
    /**
     * Hàm tạo private ngăn khởi tạo đối tượng cho lớp tiện ích tĩnh.
     */
    private AttendanceMissingCheckoutPolicy() {
    }

    /**
     * Chức năng: Kiểm tra một ca làm việc đã quá hạn check-out hay chưa theo quy tắc nghiệp vụ.
     * Đầu vào: plannedEnd (giờ kết thúc dự kiến), actualStart (giờ check-in thực tế),
     *          actualEnd (giờ check-out thực tế), serverNow (thời gian hiện tại của máy chủ).
     * Xử lý & Kết quả: Trả về true nếu nhân viên đã check-in, chưa check-out và thời điểm hiện tại
     *                  đã vượt quá plannedEnd + 2 giờ; ngược lại trả về false.
     */
    public static boolean overdue(LocalDateTime plannedEnd,
            LocalDateTime actualStart,
            LocalDateTime actualEnd,
            LocalDateTime serverNow) {
        Objects.requireNonNull(plannedEnd, "plannedEnd");
        Objects.requireNonNull(serverNow, "serverNow");
        return actualStart != null && actualEnd == null
                && serverNow.isAfter(plannedEnd.plusHours(2));
    }
}
