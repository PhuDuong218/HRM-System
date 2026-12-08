package com.hrm.service;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/** Calculates reproducible, confirmed net OT minutes per calendar day. */
/**
 * Service tính toán số phút làm thêm giờ (OT) thực tế thuần theo từng ngày dương lịch
 * cho các đơn OT đã xác nhận, đảm bảo kết quả nhất quán khi đối soát và tính lương.
 * Sử dụng {@link org.springframework.stereotype.Service @Service} để Spring quản lý như một bean tầng nghiệp vụ.
 */
@Service
public class OvertimeDailyLedger {
    /** Bản ghi nội bộ lưu một khoảng thời gian nghỉ thực tế (bắt đầu - kết thúc). */
    private record ActualInterval(LocalDateTime start, LocalDateTime end) {}
    private final JdbcTemplate db;

    /**
     * Khởi tạo service sổ cái OT theo ngày.
     * Đầu vào: {@code JdbcTemplate} để truy vấn dữ liệu khoảng nghỉ từ CSDL.
     */
    public OvertimeDailyLedger(JdbcTemplate db) {
        this.db = db;
    }

    /**
     * Chức năng: Tính tổng số phút OT thực tế thuần (đã trừ giờ nghỉ) phân bổ theo từng ngày dương lịch.
     * Đầu vào: mã đơn OT ({@code otId}), khung giờ thực tế ({@code start}, {@code end}) và tổng phút nghỉ khai báo ({@code totalBreak}).
     * Xử lý & Kết quả: Truy vấn bảng {@code dbo.overtime_breaks}, đối chiếu bằng {@link OvertimeTimeMath}
     * và trả về {@code Map<LocalDate, Long>} ánh xạ từng ngày với số phút OT thuần.
     */
    public Map<LocalDate, Long> netMinutes(long otId, LocalDateTime start, LocalDateTime end, int totalBreak) {
        // Kiểm tra tính hợp lệ của khung giờ OT thực tế và đảm bảo phút nghỉ không âm
        if (start == null || end == null || !end.isAfter(start) || totalBreak < 0)
            throw invalid("Giờ OT thực tế không hợp lệ. Kết thúc phải sau bắt đầu, phút nghỉ không được âm.");
        // Truy vấn danh sách khoảng nghỉ thực tế đang hiệu lực của đơn OT từ CSDL
        var breaks = db.query(
                "SELECT break_start,break_end FROM dbo.overtime_breaks WHERE overtime_id=? AND is_active=1 ORDER BY break_start",
                (rs, n) -> new ActualInterval(rs.getObject(1, LocalDateTime.class),
                        rs.getObject(2, LocalDateTime.class)),
                otId);
        var actual = new OvertimeTimeMath.Span(start,end);
        var rests = breaks.stream().map(b -> new OvertimeTimeMath.Span(b.start(),b.end())).toList();
        Duration exact = OvertimeTimeMath.breaks(actual,rests);
        // Đảm bảo tổng thời gian các khoảng nghỉ chi tiết khớp với tổng phút nghỉ khai báo
        if (!rests.isEmpty() && !OvertimeTimeMath.aggregateMatches(rests,totalBreak,exact))
            throw invalid("OT break details disagree with aggregate minutes");
        // Nếu chỉ khai báo tổng phút nghỉ mà không có khoảng nghỉ chi tiết thì chỉ áp dụng cho OT trong cùng 1 ngày
        if (rests.isEmpty() && totalBreak>0) {
            if (!start.toLocalDate().equals(end.minusNanos(1).toLocalDate()))
                throw invalid("Cross-day OT with breaks requires detailed intervals");
            Duration net = Duration.between(start,end).minusMinutes(totalBreak);
            if(net.isNegative()) throw invalid("OT breaks exceed actual duration");
            return Map.of(start.toLocalDate(),net.toMinutes());
        }
        var answer = OvertimeTimeMath.net(List.of(actual),rests);
        return answer;
    }

    /**
     * Hàm hỗ trợ nội bộ trả về mốc thời gian muộn hơn giữa hai thời điểm.
     */
    private static LocalDateTime max(LocalDateTime a, LocalDateTime b) {
        return a.isAfter(b) ? a : b;
    }

    /**
     * Hàm hỗ trợ nội bộ trả về mốc thời gian sớm hơn giữa hai thời điểm.
     */
    private static LocalDateTime min(LocalDateTime a, LocalDateTime b) {
        return a.isBefore(b) ? a : b;
    }

    /**
     * Hàm hỗ trợ nội bộ tạo ngoại lệ {@code 409 CONFLICT} khi dữ liệu OT hoặc giờ nghỉ mâu thuẫn.
     */
    private static ResponseStatusException invalid(String msg) {
        return new ResponseStatusException(HttpStatus.CONFLICT, msg);
    }
}
