package com.hrm.service;

import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Valid-payroll OT net minutes = originally approved actual intersection +
 * approved overflow, minus breaks.
 */
/**
 * Service tính số phút OT được công nhận hợp lệ để tính lương theo từng ngày dương lịch:
 * gồm phần giao giữa giờ thực tế với khung duyệt ban đầu cộng với các khoảng OT vượt khung ({@code OT_VUOT}) đã duyệt,
 * sau khi trừ đi thời gian nghỉ chi tiết.
 * Gắn {@link org.springframework.stereotype.Service @Service} để Spring quản lý ở tầng nghiệp vụ.
 */
@Service
public class OvertimeRecognizedMinutes {
    /** Bản ghi nội bộ biểu diễn một khoảng thời gian bắt đầu và kết thúc. */
    private record Interval(LocalDateTime start, LocalDateTime end) {
    }

    private final JdbcTemplate db;

    /**
     * Khởi tạo service với {@code JdbcTemplate} để truy vấn khoảng nghỉ và khoảng OT vượt khung đã duyệt.
     */
    public OvertimeRecognizedMinutes(JdbcTemplate db) {
        this.db = db;
    }

    /**
     * Hàm hỗ trợ nội bộ trả về thời điểm muộn hơn giữa hai mốc thời gian.
     */
    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    /**
     * Hàm hỗ trợ nội bộ trả về thời điểm sớm hơn giữa hai mốc thời gian.
     */
    private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }

    /**
     * Hàm hỗ trợ nội bộ kiểm tra điều kiện hợp lệ; ném {@code 409 CONFLICT} nếu vi phạm.
     */
    private static void assertValid(boolean condition, String message) {
        if (!condition)
            throw new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    /**
     * Chức năng: Quy đổi số phút OT được công nhận hợp lệ theo từng ngày để phục vụ tính lương.
     * Đầu vào: mã đơn OT ({@code otId}), khung thực tế ({@code actualStart}, {@code actualEnd}),
     * khung duyệt ban đầu ({@code requestStart}, {@code requestEnd}) và tổng phút nghỉ ({@code breakMinutes}).
     * Xử lý & Kết quả: Đối chiếu giờ nghỉ từ {@code dbo.overtime_breaks}, kết hợp phần giao ban đầu với
     * các khoảng {@code OT_VUOT} đã duyệt từ {@code dbo.overtime_overflow_intervals}, kiểm tra không chồng lấn
     * và dùng {@link OvertimeTimeMath#net} trả về {@code Map<LocalDate, Long>}.
     */
    public Map<LocalDate, Long> recognize(long otId, LocalDateTime actualStart, LocalDateTime actualEnd,
            LocalDateTime requestStart, LocalDateTime requestEnd, int breakMinutes) {
        assertValid(actualStart != null && actualEnd != null && actualStart.isBefore(actualEnd), "Actual OT missing");
        List<Interval> rests = db.query(
                "SELECT break_start,break_end FROM dbo.overtime_breaks WHERE overtime_id=? AND is_active=1 ORDER BY break_start",
                (r, i) -> new Interval(r.getObject(1, LocalDateTime.class), r.getObject(2, LocalDateTime.class)), otId);

        var actual=new OvertimeTimeMath.Span(actualStart,actualEnd);
        var exactRests=rests.stream().map(r->new OvertimeTimeMath.Span(r.start(),r.end())).toList();
        var exact=OvertimeTimeMath.breaks(actual,exactRests);
        // Đảm bảo tổng thời gian các khoảng nghỉ chi tiết khớp với tổng phút nghỉ thực tế
        assertValid(OvertimeTimeMath.aggregateMatches(exactRests,breakMinutes,exact),"OT detailed break totals mismatch");
        List<Interval> windows = new ArrayList<>();
        // Lấy phần giao giữa giờ làm thực tế và khung giờ đăng ký được duyệt ban đầu
        LocalDateTime lo = max(actualStart, requestStart), hi = min(actualEnd, requestEnd);
        if (lo.isBefore(hi))
            windows.add(new Interval(lo, hi));
        // Bổ sung các khoảng OT vượt khung (OT_VUOT) đã được phê duyệt hợp lệ
        windows.addAll(db.query("""
                SELECT i.approved_start,i.approved_end FROM dbo.overtime_overflow_intervals i
                JOIN dbo.overtime_request_details d ON d.request_id=i.request_id
                JOIN dbo.employee_requests r ON r.request_id=d.request_id
                WHERE d.overtime_id=? AND r.request_type='OT_VUOT' AND r.status='DA_DUYET'
                AND i.approved_start IS NOT NULL ORDER BY i.approved_start
                """, (r, i) -> new Interval(r.getObject(1, LocalDateTime.class), r.getObject(2, LocalDateTime.class)),
                otId));
        windows.sort(Comparator.comparing(Interval::start));
        LocalDateTime last = null;

        // Xác thực các khung giờ công nhận phải nằm trong giờ thực tế và không chồng lấn nhau
        for (Interval w : windows) {
            assertValid(w.start() != null && w.end() != null && w.start().isBefore(w.end())
                    && !w.start().isBefore(actualStart) && !w.end().isAfter(actualEnd), "Invalid approved window");
            assertValid(last == null || !w.start().isBefore(last), "Approved OT windows overlap");
            last = w.end();
        }
        return OvertimeTimeMath.net(windows.stream().map(w->new OvertimeTimeMath.Span(w.start(),w.end())).toList(),exactRests);

    }
}
