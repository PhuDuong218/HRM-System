
package com.hrm.service;

import com.hrm.dto.EmployeeStatisticsResponse;
import com.hrm.repository.EmployeeStatisticsRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Service thống kê nhân sự phục vụ dashboard và báo cáo tổng hợp HRM.
 * {@code @Service} đánh dấu bean xử lý nghiệp vụ tầng service do Spring quản lý.
 */
@Service
public class EmployeeStatisticsService {

    private final EmployeeStatisticsRepository repository;
    @org.springframework.beans.factory.annotation.Autowired private HrScopedReportService hrReports;

    /**
     * Chức năng: Khởi tạo service với repository truy vấn dữ liệu thống kê nhân viên.
     * Đầu vào: {@code repository} truy xuất số liệu tổng hợp từ cơ sở dữ liệu.
     * Xử lý & Kết quả: Gán dependency cho bean để dùng trong các hàm thống kê.
     */
    public EmployeeStatisticsService(EmployeeStatisticsRepository repository) {
        this.repository = repository;
    }

    /**
     * Chức năng: Lấy số liệu thống kê nhân sự theo phòng ban, chức vụ, trạng thái làm việc và trình độ.
     * Đầu vào / Annotation: Không nhận tham số; {@code @Transactional(readOnly = true)} tối ưu giao dịch chỉ đọc.
     * Xử lý & Kết quả: Lấy ngày hiện tại theo múi giờ Việt Nam; nếu người dùng thuộc phạm vi HR thì ủy quyền cho {@code hrReports}, ngược lại truy vấn trực tiếp {@code EmployeeStatisticsRepository} và trả về {@code EmployeeStatisticsResponse}.
     */
    @Transactional(readOnly = true)
    public EmployeeStatisticsResponse getEmployeeStatistics() {

        LocalDate asOfDate = LocalDate.now(
                ZoneId.of("Asia/Ho_Chi_Minh"));

        // Áp dụng phân quyền phạm vi dữ liệu: vai trò HR lấy báo cáo đã lọc theo quyền quản lý.
        if (PersonnelScopeService.isHr()) return hrReports.employees(asOfDate);

        return new EmployeeStatisticsResponse(
                repository.countByDepartment(asOfDate),
                repository.countByPosition(asOfDate),
                repository.countByEmploymentStatus(),
                repository.countByQualification());
    }
}
