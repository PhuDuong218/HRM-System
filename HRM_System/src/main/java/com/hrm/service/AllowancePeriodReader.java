package com.hrm.service;

import com.hrm.dto.AllowancePeriod;
import com.hrm.exception.BusinessException;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

/**
 * Service đọc thông tin kỳ lương từ bảng payroll_periods phục vụ bài toán tính phụ cấp.
 * Đánh dấu @Service để Spring quản lý như một bean tầng nghiệp vụ dùng JdbcTemplate truy vấn trực tiếp.
 */
@Service
public class AllowancePeriodReader {
    private static final RowMapper<AllowancePeriod> PERIOD_ROW =
            (rs, n) -> new AllowancePeriod(rs.getLong("period_id"),
                    rs.getDate("period_start").toLocalDate(), rs.getDate("period_end").toLocalDate());
    private final JdbcTemplate jdbc;

    /**
     * Chức năng: Khởi tạo AllowancePeriodReader với JdbcTemplate để truy vấn kỳ lương.
     * Đầu vào: jdbc (công cụ thực thi câu lệnh SQL).
     * Xử lý & Kết quả: Gán dependency JdbcTemplate cho service.
     */
    public AllowancePeriodReader(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Chức năng: Lấy thông tin kỳ lương theo ID kỳ lương.
     * Đầu vào: id (mã định danh kỳ lương, bắt buộc phải là số dương).
     * Xử lý & Kết quả: Truy vấn bảng dbo.payroll_periods qua JdbcTemplate; trả về AllowancePeriod hoặc ném BusinessException nếu không hợp lệ/không tìm thấy.
     */
    public AllowancePeriod get(Long id) {
        // Kiểm tra ID hợp lệ trước khi truy vấn DB
        if (id == null || id <= 0)
            throw new BusinessException(HttpStatus.BAD_REQUEST, "periodId phải dương");
        var rows = jdbc.query("select period_id,period_start,period_end from dbo.payroll_periods where period_id=?",
                PERIOD_ROW, id);
        // Báo lỗi 404 nếu kỳ lương không tồn tại
        if (rows.isEmpty())
            throw new BusinessException(HttpStatus.NOT_FOUND, "Không có kỳ lương");
        return rows.getFirst();
    }

    /**
     * Chức năng: Tìm thông tin kỳ lương khớp chính xác ngày bắt đầu và ngày kết thúc.
     * Đầu vào: from (ngày bắt đầu kỳ), to (ngày kết thúc kỳ).
     * Xử lý & Kết quả: Kiểm tra khoảng ngày hợp lệ rồi truy vấn dbo.payroll_periods; trả về AllowancePeriod duy nhất hoặc ném lỗi nếu thiếu/trùng kỳ.
     */
    public AllowancePeriod getByDates(LocalDate from, LocalDate to) {
        // Đảm bảo khoảng ngày hợp lệ (ngày kết thúc không trước ngày bắt đầu)
        if (from == null || to == null || to.isBefore(from))
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Khoảng ngày kỳ lương không hợp lệ");
        var rows = jdbc.query("""
                select period_id,period_start,period_end from dbo.payroll_periods
                where period_start=? and period_end=?
                """, PERIOD_ROW, from, to);
        if (rows.isEmpty())
            throw new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy kỳ lương đúng khoảng ngày");
        // Đảm bảo dữ liệu kỳ lương không bị trùng lặp khoảng ngày
        if (rows.size() > 1)
            throw new BusinessException(HttpStatus.CONFLICT, "Có nhiều kỳ lương cùng ngày bắt đầu và kết thúc");
        return rows.getFirst();
    }
}
