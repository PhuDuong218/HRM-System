
package com.hrm.service;

import com.hrm.dto.WorkStatisticsResponse;
import com.hrm.repository.WorkStatisticsRepository;
import com.hrm.repository.projection.OvertimeIntervalRow;
import com.hrm.repository.projection.WorkIntervalRow;
import com.hrm.repository.projection.WorkStatisticsRow;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Service tổng hợp số liệu thống kê công làm việc, nghỉ phép và tăng ca (OT) theo kỳ báo cáo.
 * Tính toán ngày công xác nhận, quy đổi tổng giờ nghỉ phép đã duyệt và giờ tăng ca thuần (đã trừ giờ nghỉ và phân bổ theo phần giao với kỳ thống kê).
 * Annotation @Service đánh dấu bean tầng nghiệp vụ trong Spring Container.
 */
@Service
public class WorkStatisticsService {

    private static final BigDecimal MILLIS_PER_MINUTE = BigDecimal.valueOf(60_000);

    private static final BigDecimal MILLIS_PER_HOUR = BigDecimal.valueOf(3_600_000);

    private static final LocalDate LAST_REPORT_DATE = LocalDate.of(9999, 12, 30);

    private final WorkStatisticsRepository repository;
    @org.springframework.beans.factory.annotation.Autowired private HrScopedReportService hrReports;

    /**
     * Khởi tạo WorkStatisticsService với WorkStatisticsRepository để truy vấn dữ liệu chấm công, nghỉ phép và tăng ca.
     */
    public WorkStatisticsService(WorkStatisticsRepository repository) {
        this.repository = repository;
    }

    /**
     * Chức năng: Tổng hợp báo cáo thống kê công làm việc, nghỉ phép và tăng ca trong khoảng ngày [fromDate, toDate].
     * Đầu vào: @Transactional(readOnly = true) tối ưu giao dịch chỉ đọc; fromDate (từ ngày), toDate (đến ngày).
     * Xử lý & Kết quả: Kiểm tra khoảng ngày hợp lệ, ủy quyền HrScopedReportService nếu là HR, tổng hợp công qua WorkStatisticsRepository, cộng dồn giờ nghỉ phép và giờ OT thuần giao với kỳ rồi trả về WorkStatisticsResponse.
     */
    @Transactional(readOnly = true)
    public WorkStatisticsResponse summarize(
            LocalDate fromDate,
            LocalDate toDate) {

        // 1. Kiem tra tham so
        if (fromDate == null || toDate == null) {
            throw new IllegalArgumentException(
                    "fromDate và toDate là bắt buộc");
        }

        if (fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException(
                    "fromDate không được sau toDate");
        }

        // 2. Gioi han ngay hop le cho SQL Server datetime2
        if (fromDate.getYear() < 1
                || toDate.isAfter(LAST_REPORT_DATE)) {

            throw new IllegalArgumentException(
                    "Kỳ thống kê phải nằm từ 0001-01-01 đến 9999-12-30");
        }

        // Nếu người dùng thuộc phạm vi HR thì chuyển sang service báo cáo theo phạm vi nhân sự do HR quản lý
        if (PersonnelScopeService.isHr())
            return hrReports.work(fromDate, toDate, repository.attendanceInvalidationColumnLength() != null);

        // 3. Xac dinh khoang bao cao [start, end)
        LocalDateTime startInclusive = fromDate.atStartOfDay();
        LocalDateTime endExclusive = toDate.plusDays(1).atStartOfDay();

        // 4. Thong ke cham cong da xac nhan
        // Chọn truy vấn thống kê chấm công tương ứng tùy theo schema DB có cột đánh dấu bản ghi vô hiệu hay chưa
        WorkStatisticsRow row = (repository.attendanceInvalidationColumnLength() == null
                ? repository.summarizeAttendance(fromDate, toDate)
                : repository.summarizeValidAttendance(fromDate, toDate))
                .orElseThrow(() -> new IllegalStateException(
                        "Không thể tổng hợp thống kê công"));

        // 5. Lay cac khoang nghi phep duoc duyet
        List<WorkIntervalRow> leaveIntervals = repository.findApprovedLeaveIntervals(
                startInclusive,
                endExclusive);

        BigDecimal leaveMillis = BigDecimal.ZERO;

        for (WorkIntervalRow interval : leaveIntervals) {
            leaveMillis = leaveMillis.add(
                    overlapMillis(
                            interval.getStartsAt(),
                            interval.getEndsAt(),
                            startInclusive,
                            endExclusive));
        }

        // 6. Lay cac khoang OT da xac nhan
        List<OvertimeIntervalRow> overtimeIntervals = repository.findConfirmedOvertimeIntervals(
                startInclusive,
                endExclusive);

        BigDecimal overtimeMillis = BigDecimal.ZERO;

        for (OvertimeIntervalRow interval : overtimeIntervals) {

            LocalDateTime actualStart = interval.getStartsAt();
            LocalDateTime actualEnd = interval.getEndsAt();

            BigDecimal fullMillis = elapsedMillis(actualStart, actualEnd);

            // Bo qua khoang thoi gian khong hop le
            if (fullMillis.signum() <= 0) {
                continue;
            }

            long breakMinutes = interval.getBreakMinutes() == null
                    ? 0L
                    : interval.getBreakMinutes().longValue();

            BigDecimal breakMillis = MILLIS_PER_MINUTE
                    .multiply(BigDecimal.valueOf(breakMinutes));

            // Gio lam OT thuan
            BigDecimal netMillis = fullMillis
                    .subtract(breakMillis)
                    .max(BigDecimal.ZERO);

            // Thoi gian OT giao voi ky bao cao
            BigDecimal overlap = overlapMillis(
                    actualStart,
                    actualEnd,
                    startInclusive,
                    endExclusive);

            // Phan bo gio thuan theo ty le giao nhau
            BigDecimal allocatedMillis = netMillis
                    .multiply(overlap)
                    .divide(fullMillis, MathContext.DECIMAL128);

            overtimeMillis = overtimeMillis.add(allocatedMillis);
        }

        // 7. Tra ket qua thong ke
        return new WorkStatisticsResponse(
                fromDate,
                toDate,
                valueOrZero(row.getConfirmedWorkDays()),
                valueOrZero(row.getConfirmedAbsentDays()),
                leaveIntervals.size(),
                toHours(leaveMillis),
                overtimeIntervals.size(),
                toHours(overtimeMillis));
    }

    /**
     * Chức năng: Chuyển giá trị Long có thể null về 0L để tránh lỗi NullPointerException khi dựng DTO thống kê.
     * Đầu vào: value (số đếm có thể null).
     * Xử lý & Kết quả: Trả về 0L nếu value là null, ngược lại trả về nguyên giá trị.
     */
    private long valueOrZero(Long value) {
        return value == null ? 0L : value;
    }

    /**
     * Chức năng: Tính số mili-giây giao nhau giữa một khoảng thời gian nghiệp vụ và kỳ báo cáo [startInclusive, endExclusive).
     * Đầu vào: intervalStart/intervalEnd (khoảng gốc), startInclusive/endExclusive (mốc giới hạn kỳ báo cáo).
     * Xử lý & Kết quả: Cắt gọn khoảng thời gian theo hai đầu kỳ và gọi elapsedMillis(); trả về 0 nếu không giao nhau hoặc thiếu mốc.
     */
    // Tinh phan giao nhau giua hai khoang thoi gian
    private BigDecimal overlapMillis(
            LocalDateTime intervalStart,
            LocalDateTime intervalEnd,
            LocalDateTime startInclusive,
            LocalDateTime endExclusive) {

        if (intervalStart == null || intervalEnd == null) {
            return BigDecimal.ZERO;
        }

        LocalDateTime start = intervalStart.isBefore(startInclusive)
                ? startInclusive
                : intervalStart;

        LocalDateTime end = intervalEnd.isAfter(endExclusive)
                ? endExclusive
                : intervalEnd;

        return start.isBefore(end)
                ? elapsedMillis(start, end)
                : BigDecimal.ZERO;
    }

    /**
     * Chức năng: Tính độ dài khoảng thời gian từ start đến end theo đơn vị mili-giây.
     * Đầu vào: start (thời điểm bắt đầu), end (thời điểm kết thúc).
     * Xử lý & Kết quả: Dùng Duration.between(start, end).toMillis() và chuyển sang BigDecimal.
     */
    // Tinh tong mili giay cua khoang thoi gian
    private BigDecimal elapsedMillis(
            LocalDateTime start,
            LocalDateTime end) {

        return BigDecimal.valueOf(
                Duration.between(start, end).toMillis());
    }

    /**
     * Chức năng: Quy đổi tổng thời gian từ mili-giây sang đơn vị giờ phục vụ hiển thị báo cáo.
     * Đầu vào: millis (tổng số mili-giây).
     * Xử lý & Kết quả: Chia cho MILLIS_PER_HOUR (3.600.000), làm tròn HALF_UP tới 4 chữ số thập phân.
     */
    // Doi mili giay sang gio
    private BigDecimal toHours(BigDecimal millis) {
        return millis.divide(
                MILLIS_PER_HOUR,
                4,
                RoundingMode.HALF_UP);
    }
}
