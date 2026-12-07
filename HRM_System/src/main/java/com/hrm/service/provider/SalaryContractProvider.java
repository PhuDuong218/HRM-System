package com.hrm.service.provider;

import com.hrm.dto.EmployeeSalaryProfileDTO;
import java.time.LocalDate;
import java.util.List;

/**
 * P-06: Interface cung cấp thông tin lương hợp đồng và phụ cấp.
 * Đóng vai trò lớp trừu tượng cung cấp hồ sơ lương cho engine tính lương, hỗ trợ hoán đổi linh hoạt giữa nguồn dữ liệu DB thật và Mock.
 */
public interface SalaryContractProvider {
    /**
     * Chức năng: Xác định provider hiện tại có sử dụng dữ liệu giả lập hay không.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Mặc định trả về {@code false} cho nguồn dữ liệu thật.
     */
    default boolean isSynthetic() { return false; }

    /**
     * Lấy hồ sơ lương & phụ cấp của một nhân viên trong kỳ.
     * Chức năng: Truy xuất mức lương cơ bản, hình thức trả lương và danh sách phụ cấp hiệu lực của một nhân viên.
     * Đầu vào: Mã nhân viên {@code employeeId}, ngày bắt đầu {@code periodStart} và ngày kết thúc kỳ lương {@code periodEnd}.
     * Xử lý & Kết quả: Trả về đối tượng {@link EmployeeSalaryProfileDTO} của nhân viên trong kỳ.
     */
    EmployeeSalaryProfileDTO getSalaryProfile(Long employeeId, LocalDate periodStart, LocalDate periodEnd);

    /**
     * Lấy danh sách hồ sơ lương của tất cả nhân viên đang làm việc trong kỳ.
     * Chức năng: Phục vụ chạy tính lương hàng loạt cho toàn bộ nhân sự đủ điều kiện trong kỳ lương.
     * Đầu vào: Ngày bắt đầu {@code periodStart} và ngày kết thúc kỳ lương {@code periodEnd}.
     * Xử lý & Kết quả: Trả về danh sách {@link EmployeeSalaryProfileDTO} của tất cả nhân viên đang hoạt động.
     */
    List<EmployeeSalaryProfileDTO> getAllActiveSalaryProfiles(LocalDate periodStart, LocalDate periodEnd);
}