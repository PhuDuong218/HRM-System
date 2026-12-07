package com.hrm.service;

import com.hrm.dto.ContractStatisticsResponse;
import com.hrm.repository.ContractStatisticsRepository;
import com.hrm.repository.projection.ContractStatisticsRow;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * Service tổng hợp số liệu thống kê hợp đồng theo khoảng thời gian, mốc báo cáo,
 * phòng ban và ngưỡng số ngày sắp hết hạn.
 * {@code @Service}: Đăng ký bean tầng nghiệp vụ trong Spring.
 */
@Service
public class ContractStatisticsService {

    private final ContractStatisticsRepository repository;
    @org.springframework.beans.factory.annotation.Autowired private HrScopedReportService hrReports;

    /**
     * Chức năng: Khởi tạo service thống kê hợp đồng với repository truy vấn dữ liệu tổng hợp.
     */
    public ContractStatisticsService(ContractStatisticsRepository repository) {
        this.repository = repository;
    }

    /**
     * Chức năng: Tổng hợp báo cáo thống kê hợp đồng (tổng số hợp đồng, số đang hiệu lực tại {@code reportDate}
     * và số sắp hết hạn trong {@code expiringWithinDays} ngày).
     * Đầu vào: {@code fromDate}, {@code toDate}, {@code reportDate}, {@code expiringWithinDays} và {@code departmentId} (tùy chọn).
     * Xử lý & Kết quả: Kiểm tra tính hợp lệ của tham số ngày và số ngày không âm; ủy quyền cho {@code hrReports}
     * nếu là tài khoản HR có giới hạn phạm vi, ngược lại truy vấn {@code repository.summarize} và trả về {@code ContractStatisticsResponse}.
     */
    public ContractStatisticsResponse summarize(
            LocalDate fromDate,
            LocalDate toDate,
            LocalDate reportDate,
            int expiringWithinDays,
            Long departmentId) {
        // Kiểm tra bắt buộc các mốc ngày báo cáo và số ngày cảnh báo sắp hết hạn không âm
        if (fromDate == null || toDate == null || reportDate == null) {
            throw new IllegalArgumentException("fromDate, toDate và reportDate là bắt buộc");
        }
        if (fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("fromDate không được sau toDate");
        }
        if (expiringWithinDays < 0) {
            throw new IllegalArgumentException("expiringWithinDays không được âm");
        }

        // Tài khoản HR chỉ được thống kê trên tập nhân sự thuộc phạm vi quản lý
        if (PersonnelScopeService.isHr()) return hrReports.contracts(fromDate, toDate, reportDate, expiringWithinDays, departmentId);

        ContractStatisticsRow row = repository.summarize(
                        fromDate, toDate, reportDate, expiringWithinDays, departmentId)
                .orElseThrow(() -> new IllegalStateException("Không thể tổng hợp thống kê hợp đồng"));

        return new ContractStatisticsResponse(
                fromDate,
                toDate,
                reportDate,
                departmentId,
                expiringWithinDays,
                valueOrZero(row.getContractCount()),
                valueOrZero(row.getEffectiveCount()),
                valueOrZero(row.getExpiringCount()));
    }

    /**
     * Chức năng: Chuẩn hóa giá trị đếm {@code Long} từ kết quả SQL, trả về {@code 0} nếu giá trị là {@code null}.
     */
    private long valueOrZero(Long value) {
        return value == null ? 0 : value;
    }
}
