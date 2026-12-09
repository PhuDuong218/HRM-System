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
 * Lớp quy tắc nghiệp vụ chỉ đọc dùng để phân loại các bất thường chấm công của
 * một ca làm việc.
 * Không làm thay đổi dữ liệu trong DB, không gửi thông báo, không tự đóng công
 * hay kiểm tra phân quyền.
 */
public final class AttendanceAnomalyPolicy {
    /**
     * Hàm khởi tạo private để ngăn việc tạo đối tượng cho lớp tiện ích chỉ chứa
     * phương thức tĩnh.
     */
    private AttendanceAnomalyPolicy() {
    }

    /**
     * Các loại bất thường chấm công theo thứ tự khai báo:
     * - MISSING_CHECK_IN: Thiếu giờ vào (có giờ ra nhưng không có giờ vào).
     * - MISSING_CHECK_OUT_EXPIRED: Thiếu giờ ra và đã quá hạn sau giờ kết thúc ca 2
     * giờ.
     * - LATE_ARRIVAL: Đi muộn (giờ vào thực tế sau giờ bắt đầu ca dự kiến).
     * - EARLY_DEPARTURE: Về sớm (giờ ra thực tế trước giờ kết thúc ca dự kiến).
     */
    public enum Anomaly {
        MISSING_CHECK_IN, MISSING_CHECK_OUT_EXPIRED, LATE_ARRIVAL, EARLY_DEPARTURE
    }

    /**
     * Chức năng: Phân loại tập hợp các bất thường chấm công của một ca làm việc.
     * Đầu vào: Khung giờ ca dự kiến (plannedStart, plannedEnd), giờ chấm công thực
     * tế (actualStart, actualEnd) và giờ máy chủ hiện tại (serverNow).
     * Xử lý & Kết quả: Kiểm tra tính hợp lệ của khoảng thời gian rồi trả về tập bất
     * biến Set<Anomaly> chứa các cờ bất thường phát hiện được.
     */
    public static Set<Anomaly> classify(LocalDateTime plannedStart, // Thời điểm bắt đầu ca dự kiến
            LocalDateTime plannedEnd, // Thời điểm kết thúc ca dự kiến
            LocalDateTime actualStart, // Thời điểm check-in thực tế (có thể null nếu chưa vào/không có)
            LocalDateTime actualEnd, // Thời điểm check-out thực tế (có thể null nếu chưa ra/không có)
            LocalDateTime serverNow) { // Thời điểm hiện tại lấy theo đồng hồ máy chủ (server)
        // Kiểm tra plannedStart không được null; nếu null thì ném NullPointerException
        // kèm tên tham số
        Objects.requireNonNull(plannedStart, "plannedStart");
        // Kiểm tra plannedEnd không được null
        Objects.requireNonNull(plannedEnd, "plannedEnd");
        // Kiểm tra serverNow không được null (actualStart và actualEnd được phép null
        // nên không kiểm tra ở đây)
        Objects.requireNonNull(serverNow, "serverNow");
        // Đảm bảo dữ liệu khung giờ ca và cặp giờ vào/ra thực tế hợp lệ trước khi phân
        // loại.
        // Nếu giờ kết thúc ca không nằm sau giờ bắt đầu ca (bằng hoặc trước đó), báo
        // lỗi dữ liệu không hợp lệ
        if (!plannedEnd.isAfter(plannedStart))
            throw new IllegalArgumentException("Shift end must be after start");
        // Nếu có cả giờ check-in và check-out thực tế nhưng giờ ra không strictly sau
        // giờ vào, báo lỗi logic thời gian
        if (actualStart != null && actualEnd != null && !actualEnd.isAfter(actualStart))
            throw new IllegalArgumentException("Check-out must be strictly after check-in");
        // Khởi tạo tập EnumSet rỗng tối ưu cho kiểu enum Anomaly để lưu các bất thường
        // phát hiện được
        EnumSet<Anomaly> result = EnumSet.noneOf(Anomaly.class);
        // Nếu không có giờ check-in thực tế nhưng lại có giờ check-out thực tế -> gắn
        // cờ thiếu check-in
        if (actualStart == null && actualEnd != null)
            result.add(Anomaly.MISSING_CHECK_IN);
        // Chỉ gắn cờ thiếu check-out khi đã quá giờ tan ca 2 giờ theo đồng hồ máy chủ.
        // Có check-in, chưa check-out, và thời điểm hiện tại trên server đã vượt quá
        // plannedEnd + 2 tiếng -> gắn cờ quá hạn thiếu check-out
        if (actualStart != null && actualEnd == null && serverNow.isAfter(plannedEnd.plusHours(2)))
            result.add(Anomaly.MISSING_CHECK_OUT_EXPIRED);
        // Nếu có giờ vào thực tế và thời điểm này muộn hơn giờ bắt đầu ca dự kiến ->
        // gắn cờ đi muộn
        if (actualStart != null && actualStart.isAfter(plannedStart))
            result.add(Anomaly.LATE_ARRIVAL);
        // Nếu có giờ ra thực tế và thời điểm này sớm hơn giờ kết thúc ca dự kiến -> gắn
        // cờ về sớm
        if (actualEnd != null && actualEnd.isBefore(plannedEnd))
            result.add(Anomaly.EARLY_DEPARTURE);
        // Đóng gói EnumSet thành Set bất biến trước khi trả về để tránh caller chỉnh
        // sửa ngoài ý muốn
        return Set.copyOf(result);
    }
}