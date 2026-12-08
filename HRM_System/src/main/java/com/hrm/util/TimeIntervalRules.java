package com.hrm.util;

import java.time.*;
import java.util.*;

/**
 * Pure computations, independently testable. Timestamps are local SQL Server
 * datetime2 values.
 */
/**
 * Lớp tiện ích thuần túy xử lý các quy tắc tính toán khoảng thời gian (chấm công, tăng ca, nghỉ giữa ca).
 * Các hàm đều là static, không phụ thuộc trạng thái ngoài và sử dụng mốc thời gian {@link LocalDateTime} của hệ thống.
 */
public final class TimeIntervalRules {
    /**
     * Ngăn khởi tạo đối tượng từ bên ngoài vì đây là lớp tiện ích chỉ chứa phương thức tĩnh.
     */
    private TimeIntervalRules() {
    }

    /**
     * Bản ghi (record) biểu diễn một khoảng thời gian liên tục từ {@code start} đến {@code end}.
     * Dùng để mô tả ca làm việc, thời gian chấm công thực tế, khung tăng ca được duyệt hoặc giờ nghỉ.
     */
    public record Span(LocalDateTime start, LocalDateTime end) {
        /**
         * Constructor chuẩn hóa của record {@code Span}, kiểm tra tính hợp lệ ngay khi khởi tạo.
         * Đầu vào: thời điểm bắt đầu {@code start} và kết thúc {@code end}.
         * Kết quả: ném {@link IllegalArgumentException} nếu thiếu mốc thời gian hoặc {@code start >= end}.
         */
        public Span {
            // Đảm bảo khoảng thời gian hợp lệ (không rỗng và bắt đầu phải trước kết thúc)
            if (start == null || end == null || !start.isBefore(end))
                throw new IllegalArgumentException("Invalid time range");
        }
    }

    /**
     * Chức năng: Kiểm tra hai khoảng thời gian {@code a} và {@code b} có bị giao nhau (trùng lắp) hay không.
     * Đầu vào: hai đối tượng {@link Span} cần đối chiếu.
     * Kết quả: trả về {@code true} nếu hai khoảng có phần thời gian trùng nhau, ngược lại trả về {@code false}.
     */
    public static boolean overlaps(Span a, Span b) {
        return a.start().isBefore(b.end()) && b.start().isBefore(a.end());
    }

    /**
     * Chức năng: Tìm phần khoảng thời gian giao nhau giữa hai khoảng {@code a} và {@code b}.
     * Đầu vào: hai khoảng thời gian {@link Span} cần lấy giao.
     * Kết quả: trả về {@link Optional} chứa {@code Span} giao nhau nếu tồn tại, hoặc rỗng nếu không trùng.
     */
    public static Optional<Span> intersect(Span a, Span b) {
        LocalDateTime s = a.start().isAfter(b.start()) ? a.start() : b.start();
        LocalDateTime e = a.end().isBefore(b.end()) ? a.end() : b.end();
        return s.isBefore(e) ? Optional.of(new Span(s, e)) : Optional.empty();
    }

    /**
     * Chức năng: Tính tổng thời lượng của một khoảng thời gian theo đơn vị phút.
     * Đầu vào: khoảng thời gian {@code span}.
     * Kết quả: số phút chênh lệch giữa {@code start} và {@code end}.
     */
    public static long minutes(Span span) {
        return Duration.between(span.start(), span.end()).toMinutes();
    }

    /**
     * Chức năng: Tách các phần thời gian làm thực tế nằm ngoài khoảng thời gian đã được phê duyệt (ví dụ check-in sớm hoặc check-out muộn ngoài đơn tăng ca).
     * Đầu vào: {@code actual} (thời gian thực tế) và {@code approved} (khung giờ được duyệt).
     * Kết quả: danh sách bất biến các {@link Span} nằm ngoài phạm vi {@code approved}.
     */
    public static List<Span> portionsOutside(Span actual, Span approved) {
        List<Span> result = new ArrayList<>();
        // Phần thời gian thực tế phát sinh trước thời điểm bắt đầu được duyệt
        if (actual.start().isBefore(approved.start())) {
            LocalDateTime e = actual.end().isBefore(approved.start()) ? actual.end() : approved.start();
            if (actual.start().isBefore(e))
                result.add(new Span(actual.start(), e));
        }
        // Phần thời gian thực tế kéo dài sau thời điểm kết thúc được duyệt
        if (actual.end().isAfter(approved.end())) {
            LocalDateTime s = actual.start().isAfter(approved.end()) ? actual.start() : approved.end();
            if (s.isBefore(actual.end()))
                result.add(new Span(s, actual.end()));
        }
        return List.copyOf(result);
    }

    /**
     * Valid minutes within approved interval, minus actual break intervals and
     * ordinary scheduled work.
     */
    /**
     * Chức năng: Tính số phút làm việc (thường dùng cho tăng ca) hợp lệ được ghi nhận sau khi giao với khung duyệt và trừ giờ nghỉ, giờ làm hành chính.
     * Đầu vào: {@code actual} (giờ thực tế), {@code approved} (giờ duyệt), {@code breaks} (các khoảng nghỉ), {@code normalSchedule} (lịch làm việc thông thường).
     * Kết quả: tổng số phút hợp lệ được công nhận để tính công/tăng ca.
     */
    public static long recognizedMinutes(Span actual, Span approved, List<Span> breaks, List<Span> normalSchedule) {
        Optional<Span> eligible = intersect(actual, approved);
        // Nếu thời gian thực tế không giao với khung giờ được duyệt thì không ghi nhận phút nào
        if (eligible.isEmpty())
            return 0;
        Span base = eligible.get();
        // Gom toàn bộ khoảng nghỉ giữa ca và giờ làm việc bình thường bị trùng vào danh sách loại trừ
        List<Span> blocked = new ArrayList<>();
        for (Span b : breaks)
            intersect(base, b).ifPresent(blocked::add);
        for (Span w : normalSchedule)
            intersect(base, w).ifPresent(blocked::add);
        // Sắp xếp các khoảng bị loại trừ theo thời gian bắt đầu để quét tuyến tính (sweep-line) tránh trừ trùng
        blocked.sort(Comparator.comparing(Span::start));
        LocalDateTime cursor = base.start();
        long recognized = 0;
        for (Span block : blocked) {
            if (block.start().isAfter(cursor))
                recognized += Duration.between(cursor, block.start()).toMinutes();
            if (block.end().isAfter(cursor))
                cursor = block.end();
        }
        // Cộng nốt phần thời gian hợp lệ còn lại sau khoảng loại trừ cuối cùng (nếu có)
        if (base.end().isAfter(cursor))
            recognized += Duration.between(cursor, base.end()).toMinutes();
        return recognized;
    }
}
