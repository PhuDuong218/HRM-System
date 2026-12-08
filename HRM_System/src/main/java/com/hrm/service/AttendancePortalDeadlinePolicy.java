package com.hrm.service;

import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Chính sách tính hạn chót xử lý các yêu cầu chấm công từ cổng nhân viên dựa trên
 * cấu hình lịch làm việc chính thức (ngày lễ và ngày nghỉ cuối tuần);
 * không tự bịa hạn xử lý khi lịch làm việc chưa được cấu hình.
 *
 * @Service: Đánh dấu bean tầng nghiệp vụ trong Spring.
 */
/** No processing deadline is fabricated before the official working calendar is configured. */
@Service
public class AttendancePortalDeadlinePolicy {
    private final boolean configured;
    private final Set<LocalDate> holidays;
    private final Set<DayOfWeek> weekends;
    /**
     * Chức năng: Nạp cấu hình lịch làm việc từ properties và kiểm tra tính hợp lệ của lịch.
     * Đầu vào: @Value lấy cờ bật lịch (configured), danh sách ngày lễ (holidays) và các ngày cuối tuần (weekends).
     * Xử lý & Kết quả: Phân tích chuỗi ngày lễ và ngày nghỉ vào Set; ném IllegalArgumentException nếu
     *                  tất cả 7 ngày trong tuần đều bị đánh dấu là ngày nghỉ.
     */
    public AttendancePortalDeadlinePolicy(@Value("${hrm.attendance.calendar-configured:false}") boolean configured,
            @Value("${hrm.attendance.calendar-holidays:}") String holidays,
            @Value("${hrm.attendance.calendar-weekends:SATURDAY,SUNDAY}") String weekends){
        this.configured=configured;this.holidays=new HashSet<>();this.weekends=new HashSet<>();
        for(String value:holidays.split(","))if(!value.isBlank())this.holidays.add(LocalDate.parse(value.trim()));
        for(String value:weekends.split(","))if(!value.isBlank())this.weekends.add(DayOfWeek.valueOf(value.trim()));
        // Đảm bảo lịch làm việc phải có ít nhất một ngày làm việc hợp lệ trong tuần
        if(this.weekends.size()==7)throw new IllegalArgumentException("Working calendar must have working days");
    }
    /**
     * Chức năng: Trả về thông tin cấu hình lịch làm việc hiện tại để hiển thị hoặc kiểm tra.
     * Xử lý & Kết quả: Trả về Map gồm trạng thái configured và danh sách ngày lễ đã sắp xếp (rỗng nếu chưa cấu hình).
     */
    public Map<String,Object> calendarInfo() {
        return Map.of("configured",configured,"holidays",configured?holidays.stream().sorted().map(LocalDate::toString).toList():List.of());
    }
    /**
     * Chức năng: Tính hạn chót xử lý yêu cầu chấm công dựa trên ngày tiếp nhận và lịch làm việc.
     * Đầu vào: received (ngày tiếp nhận yêu cầu).
     * Xử lý & Kết quả: Trả về null nếu lịch chưa cấu hình; ngược lại gọi AttendanceRequestDeadlineService
     *                  tính hạn chót bỏ qua ngày cuối tuần/ngày lễ và làm tròn nano giây về 999_000_000.
     */
    public LocalDateTime processingDeadline(LocalDate received){
        if(!configured)return null;
        return new AttendanceRequestDeadlineService().processingDeadline(received,date->!weekends.contains(date.getDayOfWeek())&&!holidays.contains(date)).withNano(999_000_000);
    }
}
