package com.hrm.service;

import com.hrm.dto.ContractStatisticsResponse;
import com.hrm.dto.EmployeeStatisticsResponse;
import com.hrm.dto.WorkStatisticsResponse;
import com.hrm.security.AuthenticatedAccount;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service cung cấp dữ liệu tổng quan (Dashboard) cho vai trò HR bằng cách tái sử dụng các báo cáo thống kê theo phạm vi HR.
 * Annotation @Service đăng ký bean tầng nghiệp vụ trong Spring.
 */
/** Reuses the HR-scoped aggregate reports shown on the reports page. */
@Service
public class HrOverviewService {
    /**
     * Record gom 3 khối số liệu tổng quan: nhân sự, hợp đồng và chấm công/nghỉ phép/tăng ca.
     */
    public record Overview(EmployeeStatisticsResponse employees, ContractStatisticsResponse contracts,
                           WorkStatisticsResponse work) {}

    private final EmployeeStatisticsService employees;
    private final ContractStatisticsService contracts;
    private final WorkStatisticsService work;

    /**
     * Khởi tạo service tổng quan HR với 3 service thống kê chuyên biệt.
     *
     * @param employees service thống kê nhân sự
     * @param contracts service thống kê hợp đồng lao động
     * @param work service thống kê chấm công, nghỉ phép và tăng ca
     */
    public HrOverviewService(EmployeeStatisticsService employees, ContractStatisticsService contracts,
                             WorkStatisticsService work) {
        this.employees = employees;
        this.contracts = contracts;
        this.work = work;
    }

    /**
     * Chức năng: Lấy toàn bộ số liệu tổng quan tháng hiện tại dành cho HR đang đăng nhập.
     * Đầu vào / Annotation: {@code @Transactional(readOnly = true)} phục vụ giao dịch chỉ đọc; nhận {@code actor} là tài khoản đang xác thực.
     * Xử lý & Kết quả: Kiểm tra quyền {@code HR}, tính khoảng thời gian từ đầu tháng đến hôm nay theo giờ Việt Nam,
     * gọi {@code employees.getEmployeeStatistics()}, {@code contracts.summarize(...)} (ngưỡng sắp hết hạn 30 ngày) và {@code work.summarize(...)}, trả về {@code Overview}.
     */
    @Transactional(readOnly = true)
    public Overview get(AuthenticatedAccount actor) {
        // Chỉ cho phép tài khoản có vai trò HR truy cập dashboard tổng quan của HR
        if (actor == null || actor.accountId() == null || !"HR".equals(actor.roleCode()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        LocalDate fromDate = today.withDayOfMonth(1);
        return new Overview(employees.getEmployeeStatistics(),
                contracts.summarize(fromDate, today, today, 30, null),
                work.summarize(fromDate, today));
    }
}
