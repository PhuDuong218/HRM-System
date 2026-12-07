package com.hrm.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure calculation for the approved 12-hour NET work limit per calendar day.
 * Callers must supply exact break intervals, never an estimated allocation.
 * This class does not read/write the database and does not change business
 * records.
 */
/**
 * Chính sách tính toán thuần túy kiểm soát giới hạn tối đa 12 giờ làm việc thực tế (NET) trong một ngày lịch.
 * Lớp này không truy cập cơ sở dữ liệu mà chỉ kiểm tra các khoảng làm việc và khoảng nghỉ thực tế do caller cung cấp.
 */
public final class DailyWorkLimitPolicy {
    // Giới hạn tối đa 12 giờ (720 phút) làm việc thực tế mỗi ngày
    public static final long MAX_NET_MINUTES_PER_DAY = 12L * 60;

    /**
     * Chức năng: Ngăn khởi tạo đối tượng vì lớp chỉ chứa các hằng số và hàm kiểm tra tĩnh.
     */
    private DailyWorkLimitPolicy() {
    }

    /**
     * Bản ghi biểu diễn một khoảng thời gian liên tục từ {@code start} đến {@code end}.
     * Trường {@code start}: thời điểm bắt đầu; trường {@code end}: thời điểm kết thúc (bắt buộc {@code start < end}).
     */
    public record Interval(LocalDateTime start, LocalDateTime end) {
        /**
         * Chức năng: Kiểm tra tính hợp lệ của khoảng thời gian khi khởi tạo record {@code Interval}.
         */
        public Interval {
            Objects.requireNonNull(start, "start");
            Objects.requireNonNull(end, "end");
            // Đảm bảo thời điểm bắt đầu luôn nhỏ hơn thời điểm kết thúc
            if (!start.isBefore(end)) {
                throw new IllegalArgumentException("Interval must have start < end");
            }
        }
    }

    /**
     * Bản ghi biểu diễn một ca/đoạn làm việc gồm khoảng thời gian làm việc tổng ({@code workedSpan}) và danh sách các khoảng nghỉ ({@code breaks}).
     */
    public record WorkSegment(Interval workedSpan, List<Interval> breaks) {
        /**
         * Chức năng: Chuẩn hóa danh sách khoảng nghỉ bất biến và kiểm tra các khoảng nghỉ nằm gọn trong ca làm, không chồng lấn.
         */
        public WorkSegment {
            Objects.requireNonNull(workedSpan, "workedSpan");
            breaks = List.copyOf(Objects.requireNonNull(breaks, "breaks"));
            LocalDateTime previousEnd = null;
            // Duyệt từng khoảng nghỉ để đảm bảo thứ tự tăng dần, không giao nhau và nằm trong workedSpan
            for (Interval pause : breaks) {
                if (pause.start().isBefore(workedSpan.start()) || pause.end().isAfter(workedSpan.end())) {
                    throw new IllegalArgumentException("Break is outside work interval");
                }
                if (previousEnd != null && pause.start().isBefore(previousEnd)) {
                    throw new IllegalArgumentException("Breaks must be sorted and non-overlapping");
                }
                previousEnd = pause.end();
            }
        }
    }

    /**
     * Chức năng: Tính tổng số phút làm việc thực tế (NET = thời gian làm trừ thời gian nghỉ) theo từng ngày lịch.
     * Đầu vào: {@code segments} danh sách các đoạn làm việc.
     * Xử lý & Kết quả: Cộng phút của {@code workedSpan} và trừ phút của từng {@code breaks}, tách qua mốc nửa đêm và trả về map bất biến theo ngày.
     *
     * @param segments danh sách đoạn làm việc trong kỳ
     * @return bản đồ ánh xạ từng ngày sang tổng số phút làm việc thực tế
     */
    public static Map<LocalDate, Long> netMinutesByDay(List<WorkSegment> segments) {
        Objects.requireNonNull(segments, "segments");
        Map<LocalDate, Long> totals = new HashMap<>();
        for (WorkSegment segment : List.copyOf(segments)) {
            Objects.requireNonNull(segment, "segment");
            addMinutes(totals, segment.workedSpan(), 1);
            for (Interval pause : segment.breaks()) {
                addMinutes(totals, pause, -1);
            }
        }
        return Map.copyOf(totals);
    }

    /**
     * Chức năng: Kiểm tra tổng thời gian làm việc thực tế mỗi ngày không vượt quá 12 giờ (720 phút) và không âm.
     * Đầu vào: {@code segments} danh sách các đoạn làm việc cần thẩm định.
     * Xử lý & Kết quả: Gọi {@code netMinutesByDay(segments)} rồi đối chiếu từng ngày với {@code MAX_NET_MINUTES_PER_DAY}.
     *
     * @param segments danh sách đoạn làm việc cần kiểm tra
     */
    public static void requireWithinDailyLimit(List<WorkSegment> segments) {
        Map<LocalDate, Long> totals = netMinutesByDay(segments);
        for (Map.Entry<LocalDate, Long> entry : totals.entrySet()) {
            // Vi phạm giới hạn tối đa 12 giờ/ngày thì ném ngoại lệ chặn đăng ký/chấm công
            if (entry.getValue() > MAX_NET_MINUTES_PER_DAY) {
                throw new IllegalArgumentException(
                        "Daily net work exceeds 12 hours on " + entry.getKey());
            }
            // Không chấp nhận tổng thời gian làm việc âm do dữ liệu nghỉ bất thường
            if (entry.getValue() < 0) {
                throw new IllegalArgumentException("Negative net time on " + entry.getKey());
            }
        }
    }

    /** Split at midnight so overnight work/breaks count on their actual dates. */
    /**
     * Chức năng: Cộng hoặc trừ số phút của một {@code Interval} vào bản đồ tổng theo từng ngày, tự động cắt tại mốc 00:00 nếu vắt qua đêm.
     * Đầu vào: {@code totals} bảng tổng hợp theo ngày, {@code interval} khoảng thời gian, {@code sign} hệ số dấu (+1 cho làm việc, -1 cho nghỉ).
     */
    private static void addMinutes(Map<LocalDate, Long> totals, Interval interval, int sign) {
        LocalDateTime cursor = interval.start();
        // Lặp cắt khoảng thời gian tại mốc 00:00 ngày kế tiếp để tính đúng vào từng ngày lịch
        while (cursor.isBefore(interval.end())) {
            LocalDateTime nextMidnight = cursor.toLocalDate().plusDays(1).atStartOfDay();
            LocalDateTime edge = interval.end().isBefore(nextMidnight) ? interval.end() : nextMidnight;
            long minutes = Duration.between(cursor, edge).toMinutes();
            // Bắt buộc khoảng thời gian phải tròn phút, không chứa phần giây lẻ
            if (Duration.between(cursor, edge).toSeconds() % 60 != 0) {
                throw new IllegalArgumentException("Intervals must use whole minutes");
            }
            totals.merge(cursor.toLocalDate(), sign * minutes, Long::sum);
            cursor = edge;
        }
    }
}
