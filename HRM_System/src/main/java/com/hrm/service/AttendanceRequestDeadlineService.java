package com.hrm.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Service tính toán hạn xử lý (SLA) cho các yêu cầu giải trình/điều chỉnh chấm công theo ngày làm việc.
 * Lịch nghỉ lễ chính thức của HR cần được truyền vào thông qua WorkingCalendar.
 * @Service: Đăng ký Spring Service bean quản lý logic tính hạn xử lý yêu cầu.
 */
/**
 * Working-day deadline algorithm. Official HR holiday calendar must be supplied
 * by integration.
 */
@Service
public class AttendanceRequestDeadlineService {
    /**
     * Hợp đồng lịch làm việc dùng để phân biệt ngày làm việc chính thức và ngày nghỉ/lễ.
     */
    public interface WorkingCalendar {
        /**
         * Chức năng: Kiểm tra một ngày cụ thể có phải là ngày làm việc hay không.
         * Đầu vào: date (ngày cần kiểm tra).
         * Xử lý & Kết quả: Trả về true nếu là ngày làm việc, false nếu là ngày nghỉ.
         */
        boolean isWorkingDay(LocalDate date);
    }

    /**
     * Chức năng: Tính mốc thời gian hạn chót để HR/quản lý xử lý yêu cầu chấm công (tối đa 2 ngày làm việc).
     * Đầu vào: receivedOn (ngày tiếp nhận yêu cầu), calendar (lịch làm việc dùng để đếm ngày).
     * Xử lý & Kết quả: Bỏ qua ngày tiếp nhận, đếm tiến đủ 2 ngày làm việc hợp lệ và trả về thời điểm cuối ngày (23:59:59.999999999).
     */
    public LocalDateTime processingDeadline(LocalDate receivedOn, WorkingCalendar calendar) {
        Objects.requireNonNull(receivedOn);
        Objects.requireNonNull(calendar);
        LocalDate day = receivedOn;
        int remaining = 2;
        // Cộng từng ngày kể từ sau ngày tiếp nhận, chỉ trừ bộ đếm vào ngày làm việc chính thức
        while (remaining > 0) {
            day = day.plusDays(1); // receipt date excluded
            if (calendar.isWorkingDay(day))
                remaining--;
        }
        return day.atTime(LocalTime.MAX);
    }

    /**
     * Chức năng: Tạo lịch làm việc mẫu chỉ loại trừ Thứ Bảy và Chủ Nhật (dùng minh họa hoặc dự phòng).
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Trả về WorkingCalendar coi các ngày từ Thứ Hai đến Thứ Sáu là ngày làm việc.
     */
    /**
     * Illustrative only; do not use to override a configured official HR calendar.
     */
    public static WorkingCalendar weekendsOnly() {
        return day -> day.getDayOfWeek() != DayOfWeek.SATURDAY
                && day.getDayOfWeek() != DayOfWeek.SUNDAY;
    }
}
