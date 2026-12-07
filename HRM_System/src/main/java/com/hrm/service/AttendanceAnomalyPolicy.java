package com.hrm.service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Read-only classification of attendance anomalies. Does not mutate a record,
 * send notifications, close attendance or perform authorization.
 */
/**
 * Lớp quy tắc nghiệp vụ chỉ đọc dùng để phân loại các bất thường chấm công của một ca làm việc.
 * Không làm thay đổi dữ liệu trong DB, không gửi thông báo, không tự đóng công hay kiểm tra phân quyền.
 */
public final class AttendanceAnomalyPolicy {
    /**
     * Hàm khởi tạo private để ngăn việc tạo đối tượng cho lớp tiện ích chỉ chứa phương thức tĩnh.
     */
    private AttendanceAnomalyPolicy() {
    }

    /**
     * Các loại bất thường chấm công theo thứ tự khai báo:
     * - MISSING_CHECK_IN: Thiếu giờ vào (có giờ ra nhưng không có giờ vào).
     * - MISSING_CHECK_OUT_EXPIRED: Thiếu giờ ra và đã quá hạn sau giờ kết thúc ca 2 giờ.
     * - LATE_ARRIVAL: Đi muộn (giờ vào thực tế sau giờ bắt đầu ca dự kiến).
     * - EARLY_DEPARTURE: Về sớm (giờ ra thực tế trước giờ kết thúc ca dự kiến).
     */
    public enum Anomaly {
        MISSING_CHECK_IN, MISSING_CHECK_OUT_EXPIRED, LATE_ARRIVAL, EARLY_DEPARTURE
    }

    /**
     * Chức năng: Phân loại tập hợp các bất thường chấm công của một ca làm việc.
     * Đầu vào: Khung giờ ca dự kiến (plannedStart, plannedEnd), giờ chấm công thực tế (actualStart, actualEnd) và giờ máy chủ hiện tại (serverNow).
     * Xử lý & Kết quả: Kiểm tra tính hợp lệ của khoảng thời gian rồi trả về tập bất biến Set<Anomaly> chứa các cờ bất thường phát hiện được.
     */
    public static Set<Anomaly> classify(LocalDateTime plannedStart,
            LocalDateTime plannedEnd,
            LocalDateTime actualStart,
            LocalDateTime actualEnd,
            LocalDateTime serverNow) {
        Objects.requireNonNull(plannedStart, "plannedStart");
        Objects.requireNonNull(plannedEnd, "plannedEnd");
        Objects.requireNonNull(serverNow, "serverNow");
        // Đảm bảo dữ liệu khung giờ ca và cặp giờ vào/ra thực tế hợp lệ trước khi phân loại.
        if (!plannedEnd.isAfter(plannedStart))
            throw new IllegalArgumentException("Shift end must be after start");
        if (actualStart != null && actualEnd != null && !actualEnd.isAfter(actualStart))
            throw new IllegalArgumentException("Check-out must be strictly after check-in");
        EnumSet<Anomaly> result = EnumSet.noneOf(Anomaly.class);
        if (actualStart == null && actualEnd != null)
            result.add(Anomaly.MISSING_CHECK_IN);
        // Chỉ gắn cờ thiếu check-out khi đã quá giờ tan ca 2 giờ theo đồng hồ máy chủ.
        if (actualStart != null && actualEnd == null && serverNow.isAfter(plannedEnd.plusHours(2)))
            result.add(Anomaly.MISSING_CHECK_OUT_EXPIRED);
        if (actualStart != null && actualStart.isAfter(plannedStart))
            result.add(Anomaly.LATE_ARRIVAL);
        if (actualEnd != null && actualEnd.isBefore(plannedEnd))
            result.add(Anomaly.EARLY_DEPARTURE);
        return Set.copyOf(result);
    }
}
