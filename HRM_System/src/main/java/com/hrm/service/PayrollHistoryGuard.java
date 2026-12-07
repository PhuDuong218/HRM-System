package com.hrm.service;

import java.sql.Date;
import java.time.LocalDate;
import com.hrm.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service bảo vệ tính toàn vẹn lịch sử bảng lương (`@Service`).
 * Ngăn thao tác sửa đổi trực tiếp dữ liệu nhân sự/lương/chấm công trong khoảng thời gian đã chốt lương (`DA_CHOT`).
 */
@Service
public class PayrollHistoryGuard {
    /** JdbcTemplate dùng để truy vấn kiểm tra nhanh số đợt lương đã chốt trong cơ sở dữ liệu. */
    private final JdbcTemplate jdbc;

    /**
     * Khởi tạo guard bảo vệ lịch sử lương với `JdbcTemplate`.
     */
    public PayrollHistoryGuard(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /**
     * Chức năng: Kiểm tra khoảng thời gian thay đổi dữ liệu của nhân viên có giao với kỳ lương đã chốt hay không.
     * Đầu vào / Annotation: `@Transactional(propagation = Propagation.MANDATORY)` bắt buộc phải chạy trong một giao dịch đang mở.
     * Xử lý & Kết quả: Gọi `lockedPeriodCount(...)`; nếu có kỳ `DA_CHOT` bị giao cắt sẽ ném `BusinessException` (HTTP 409 CONFLICT).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void assertMutable(Long employeeId, LocalDate from, LocalDate to) {
        LocalDate upper = to == null ? LocalDate.of(9999, 12, 31) : to;
        // Bỏ qua kiểm tra nếu khoảng thời gian truyền vào không hợp lệ (ngày bắt đầu sau ngày kết thúc)
        if (from.isAfter(upper)) return;
        long count = lockedPeriodCount(employeeId,from,to);
        // Chặn cập nhật trực tiếp nếu đã có đợt lương chốt giao với khoảng thời gian này
        if (count > 0) {
            throw new BusinessException(HttpStatus.CONFLICT,
                    "Khoảng thay đổi giao kỳ lương đã chốt; dùng quy trình điều chỉnh");
        }
    }

    /**
     * Chức năng: Đếm số bản ghi lương thuộc đợt đã chốt (`DA_CHOT`) của nhân viên giao với khoảng `[from, to]`.
     * Đầu vào: `employeeId` (ID nhân viên), `from` (từ ngày), `to` (đến ngày, `null` được hiểu là vô thời hạn).
     * Xử lý & Kết quả: Truy vấn SQL đếm qua `payroll_details`, `payroll_batches`, `payroll_periods` và trả về số lượng (0 nếu null hoặc rỗng).
     */
    public long lockedPeriodCount(Long employeeId,LocalDate from,LocalDate to) {
        LocalDate upper=to==null?LocalDate.of(9999,12,31):to;
        if(from.isAfter(upper))return 0;
        // Đếm số dòng lương thuộc đợt DA_CHOT có kỳ lương giao cắt với khoảng [from, upper]
        Long count = jdbc.queryForObject("""
            select count_big(*)
            from dbo.payroll_details d
            join dbo.payroll_batches b on b.batch_id=d.batch_id
            join dbo.payroll_periods p on p.period_id=b.period_id
            where d.employee_id=? and b.status='DA_CHOT'
              and p.period_start<=? and p.period_end>=?
            """, Long.class, employeeId, Date.valueOf(upper), Date.valueOf(from));
        return count==null?0:count;
    }
}
