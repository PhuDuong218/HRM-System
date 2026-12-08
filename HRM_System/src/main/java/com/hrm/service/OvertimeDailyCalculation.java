package com.hrm.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Deterministic minute-level OT preview. Read-only: does NOT mark OT confirmed,
 * change request statuses, or create payroll entries.
 * Every interval uses [start,end); times must have minute precision.
 * Approved minutes = actual minutes inside approved interval, excluding
 * detailed breaks and regular-work intervals. Daily cap is 720 net minutes.
 * Unapproved/excess minutes remain visible in overflow, never erased.
 */
/**
 * Lớp tính toán xem trước (preview) giờ tăng ca chi tiết từng phút theo ngày lịch (chỉ đọc, không chốt xác nhận hay ghi bảng lương).
 * Áp dụng trần 720 phút làm việc thuần mỗi ngày; phần vượt trần hoặc ngoài khung duyệt vẫn giữ lại ở overflowMinutes để đối soát.
 */
public final class OvertimeDailyCalculation {
    /**
     * Constructor private ngăn khởi tạo đối tượng từ lớp tiện ích tĩnh.
     */
    private OvertimeDailyCalculation() {
    }

    /**
     * Record biểu diễn khoảng thời gian nửa mở [start, end) làm tròn chính xác đến từng phút (giây và nano giây phải bằng 0).
     */
    public record Interval(LocalDateTime start, LocalDateTime end) {
        public Interval {
            Objects.requireNonNull(start);
            Objects.requireNonNull(end);
            // Bắt buộc khoảng thời gian dương và căn chỉnh tròn phút (không chứa giây/nanosecond)
            if (!end.isAfter(start) || start.getSecond() != 0 || start.getNano() != 0
                    || end.getSecond() != 0 || end.getNano() != 0)
                throw new IllegalArgumentException("Intervals must be positive, minute aligned");
        }

        /**
         * Chức năng: Kiểm tra thời điểm t có nằm trong khoảng [start, end) hay không.
         */
        public boolean contains(LocalDateTime t) {
            return !t.isBefore(start) && t.isBefore(end);
        }
    }

    /**
     * Record chứa ngữ cảnh công đã xác nhận trong ngày (phút công thường thuần và phút OT đã xác nhận khác).
     */
    public record DayContext(long confirmedRegularNet, long otherConfirmedOtNet) {
        public DayContext {
            if (confirmedRegularNet < 0 || otherConfirmedOtNet < 0)
                throw new IllegalArgumentException("Negative working time");
        }
    }

    /**
     * Record kết quả tính toán OT theo từng ngày: tổng phút thực tế thuần, phút trong khung duyệt, phút hợp lệ, phút vượt trần và quỹ phút còn lại.
     */
    public record DayResult(LocalDate workDate, long actualNet, long withinApproval,
            long validMinutes, long overflowMinutes, long remainingDailyCapacity) {
    }

    /**
     * Chức năng: Tính toán chi tiết từng phút OT thực tế theo từng ngày lịch.
     * Đầu vào: actual (khoảng OT thực tế), approved (khung giờ duyệt), detailedBreaks (các khoảng nghỉ), regularWork (ca làm thường) và confirmedDayContext (công đã chốt theo ngày).
     * Xử lý & Kết quả: Kiểm tra tính hợp lệ của khoảng nghỉ, quét từng phút loại trừ giờ nghỉ và ca thường, áp trần 720 phút/ngày rồi trả về danh sách DayResult.
     */
    public static List<DayResult> calculate(Interval actual, Interval approved,
            List<Interval> detailedBreaks, List<Interval> regularWork,
            Function<LocalDate, DayContext> confirmedDayContext) {
        Objects.requireNonNull(actual);
        Objects.requireNonNull(approved);
        Objects.requireNonNull(confirmedDayContext);
        List<Interval> breaks = detailedBreaks == null ? List.of() : List.copyOf(detailedBreaks);
        List<Interval> regular = regularWork == null ? List.of() : List.copyOf(regularWork);
        // Chặn ca OT kéo dài quá 7 ngày và yêu cầu mọi khoảng nghỉ phải nằm trọn trong giờ OT thực tế
        if (Duration.between(actual.start(), actual.end()).toDays() > 7)
            throw new IllegalArgumentException("OT longer than seven days requires review");
        for (Interval b : breaks) {
            if (b.start().isBefore(actual.start()) || b.end().isAfter(actual.end()))
                throw new IllegalArgumentException("Break outside actual OT");
        }
        // Break overlap means duplicate subtraction, reject rather than silently
        // normalize.
        // Từ chối nếu các khoảng nghỉ chồng lấn nhau để tránh trừ trùng thời gian nghỉ
        for (int i = 0; i < breaks.size(); i++)
            for (int j = i + 1; j < breaks.size(); j++)
                if (overlaps(breaks.get(i), breaks.get(j)))
                    throw new IllegalArgumentException("Overlapping OT breaks");
        Map<LocalDate, long[]> counters = new LinkedHashMap<>();
        // Quét từng phút trong khoảng thực tế: counters[0] là phút OT thuần, counters[1] là phút nằm trong khung được duyệt
        for (LocalDateTime t = actual.start(); t.isBefore(actual.end()); t = t.plusMinutes(1)) {
            boolean isBreak = contains(breaks, t);
            boolean isRegular = contains(regular, t);
            long[] counts = counters.computeIfAbsent(t.toLocalDate(), k -> new long[2]);
            // A minute covered by regular work is never also eligible as overtime.
            if (!isBreak && !isRegular) {
                counts[0]++;
                if (approved.contains(t))
                    counts[1]++;
            }
        }
        List<DayResult> result = new ArrayList<>();
        // Đối chiếu từng ngày với quỹ tối đa 720 phút/ngày để tính số phút hợp lệ và phần vượt trần (overflow)
        for (var entry : counters.entrySet()) {
            DayContext ctx = Objects.requireNonNull(confirmedDayContext.apply(entry.getKey()),
                    "Confirmed daily attendance data is required");
            long capacity = Math.max(0, 720L - ctx.confirmedRegularNet() - ctx.otherConfirmedOtNet());
            long actualNet = entry.getValue()[0];
            long inApproved = entry.getValue()[1];
            long valid = Math.min(inApproved, capacity);
            result.add(new DayResult(entry.getKey(), actualNet, inApproved, valid,
                    actualNet - valid, capacity));
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Chức năng: Kiểm tra thời điểm t có thuộc ít nhất một khoảng thời gian trong danh sách hay không.
     */
    private static boolean contains(List<Interval> intervals, LocalDateTime t) {
        for (Interval span : intervals)
            if (span.contains(t))
                return true;
        return false;
    }

    /**
     * Chức năng: Kiểm tra hai khoảng thời gian nửa mở [a.start, a.end) và [b.start, b.end) có giao nhau hay không.
     */
    private static boolean overlaps(Interval a, Interval b) {
        return a.start().isBefore(b.end()) && b.start().isBefore(a.end());
    }
}
