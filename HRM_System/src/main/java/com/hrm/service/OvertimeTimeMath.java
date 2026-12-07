package com.hrm.service;

import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lớp tiện ích tính toán thời lượng tăng ca (OT) theo giờ nghiệp vụ địa phương.
 * Thực hiện trừ khoảng nghỉ chính xác rồi mới làm tròn xuống số phút theo từng ngày lịch.
 */
/** Business-local intervals; floor once per calendar day AFTER exact subtraction. */
public final class OvertimeTimeMath {
    /** Constructor private ngăn khởi tạo đối tượng từ lớp tiện ích tĩnh. */
    private OvertimeTimeMath() {}
    /** Record biểu diễn một khoảng thời gian liên tục từ {@code start} đến {@code end}. */
    public record Span(LocalDateTime start, LocalDateTime end) {}
    /**
     * Chức năng: Kiểm tra điều kiện hợp lệ cho các phép tính khoảng thời gian OT.
     * Đầu vào: {@code condition} điều kiện logic, {@code reason} thông báo lỗi khi vi phạm.
     * Xử lý & Kết quả: Ném {@code ResponseStatusException} mã 409 CONFLICT nếu {@code condition} sai.
     */
    public static void require(boolean condition, String reason) {
        if (!condition) throw new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }
    /**
     * Chức năng: Tính chính xác độ dài của một khoảng thời gian {@code Span}.
     * Đầu vào: {@code span} khoảng thời gian cần đo.
     * Xử lý & Kết quả: Kiểm tra {@code start < end} rồi trả về {@code Duration}.
     */
    public static Duration duration(Span span) {
        require(span != null && span.start() != null && span.end() != null
                && span.end().isAfter(span.start()), "Invalid OT interval");
        return Duration.between(span.start(), span.end());
    }
    /**
     * Chức năng: Kiểm tra hợp lệ và cộng tổng thời gian các khoảng nghỉ trong phiên OT thực tế.
     * Đầu vào: {@code actual} khoảng thời gian OT thực tế, {@code rests} danh sách các khoảng nghỉ.
     * Xử lý & Kết quả: Sắp xếp và kiểm tra các khoảng nghỉ nằm trọn trong {@code actual}, không chồng lấn nhau; trả về tổng {@code Duration} nghỉ.
     */
    public static Duration breaks(Span actual, List<Span> rests) {
        duration(actual);
        List<Span> sorted = new ArrayList<>(rests);
        sorted.forEach(OvertimeTimeMath::duration);
        sorted.sort(Comparator.comparing(Span::start));
        LocalDateTime last = actual.start();
        Duration total = Duration.ZERO;
        for (Span rest : sorted) {
            // Đảm bảo khoảng nghỉ nối tiếp nhau, không chồng lấn và nằm trong giờ OT thực tế
            require(!rest.start().isBefore(last) && !rest.end().isAfter(actual.end()),
                    "Invalid or overlapping detailed OT breaks");
            total = total.plus(duration(rest)); last = rest.end();
        }
        return total;
    }
    /**
     * Chức năng: Đối chiếu tổng phút nghỉ lưu ở bảng chính với danh sách khoảng nghỉ chi tiết.
     * Đầu vào: {@code rests} danh sách khoảng nghỉ, {@code aggregate} tổng phút lưu kèm, {@code exact} tổng thời lượng chính xác.
     * Xử lý & Kết quả: Chấp nhận cả giá trị tổng chính xác hoặc cách cộng làm tròn từng đoạn của dữ liệu cũ; trả về {@code true} nếu khớp.
     */
    public static boolean aggregateMatches(List<Span> rests, int aggregate, Duration exact) {
        // Older rows stored SUM(floor(each break)); tolerate that metadata only.
        // Net payable minutes ALWAYS come from exact persisted intervals.
        long legacy = rests.stream().mapToLong(s -> duration(s).toMinutes()).sum();
        return aggregate >= 0 && (aggregate == exact.toMinutes() || aggregate == legacy);
    }
    /**
     * Chức năng: Tính số phút OT thực nhận theo từng ngày lịch sau khi trừ toàn bộ khoảng nghỉ.
     * Đầu vào: {@code windows} danh sách khung giờ OT được duyệt/ghi nhận, {@code rests} danh sách khoảng nghỉ.
     * Xử lý & Kết quả: Tách từng khung OT qua ranh giới 00:00 mỗi ngày, trừ phần giao với từng khoảng nghỉ, cộng dồn và làm tròn phút theo ngày; trả về {@code Map<LocalDate, Long>}.
     */
    public static Map<LocalDate,Long> net(List<Span> windows, List<Span> rests) {
        Map<LocalDate,Duration> totals = new TreeMap<>();
        LocalDateTime previous = null;
        List<Span> sorted = new ArrayList<>(windows);
        sorted.forEach(OvertimeTimeMath::duration);
        sorted.sort(Comparator.comparing(Span::start));
        for (Span window : sorted) {
            require(previous == null || !window.start().isBefore(previous), "Approved OT windows overlap");
            previous = window.end();
            for (LocalDate day=window.start().toLocalDate(); day.atStartOfDay().isBefore(window.end()); day=day.plusDays(1)) {
                // Cắt khung OT theo ranh giới từng ngày lịch (00:00 đến 24:00)
                LocalDateTime start=max(window.start(),day.atStartOfDay()),end=min(window.end(),day.plusDays(1).atStartOfDay());
                Duration value=Duration.between(start,end);
                for (Span rest : rests) {
                    LocalDateTime a=max(start,rest.start()),b=min(end,rest.end());
                    if (a.isBefore(b)) value=value.minus(Duration.between(a,b));
                }
                // Không cho phép thời gian nghỉ trong ngày lớn hơn thời gian làm OT
                require(!value.isNegative(),"OT breaks exceed working interval");
                totals.merge(day,value,Duration::plus);
            }
        }
        Map<LocalDate,Long> result=new TreeMap<>();
        totals.forEach((day,value)->result.put(day,value.toMinutes()));
        return result;
    }
    /**
     * Chức năng: Trả về mốc thời gian lớn hơn (muộn hơn) giữa hai giá trị {@code LocalDateTime}.
     * Đầu vào: {@code a}, {@code b} hai mốc thời gian cần so sánh.
     * Xử lý & Kết quả: Trả về {@code a} nếu {@code a > b}, ngược lại trả về {@code b}.
     */
    public static LocalDateTime max(LocalDateTime a,LocalDateTime b){return a.isAfter(b)?a:b;}
    /**
     * Chức năng: Trả về mốc thời gian nhỏ hơn (sớm hơn) giữa hai giá trị {@code LocalDateTime}.
     * Đầu vào: {@code a}, {@code b} hai mốc thời gian cần so sánh.
     * Xử lý & Kết quả: Trả về {@code a} nếu {@code a < b}, ngược lại trả về {@code b}.
     */
    public static LocalDateTime min(LocalDateTime a,LocalDateTime b){return a.isBefore(b)?a:b;}
}
