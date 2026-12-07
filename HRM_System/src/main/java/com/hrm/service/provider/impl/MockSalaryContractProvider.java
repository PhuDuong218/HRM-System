package com.hrm.service.provider.impl;

import com.hrm.dto.EmployeeSalaryProfileDTO;
import com.hrm.dto.EmployeeSalaryProfileDTO.AllowanceItemDTO;
import com.hrm.service.provider.SalaryContractProvider;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Lớp cài đặt giả lập (Mock) của {@link SalaryContractProvider}, cung cấp hồ sơ lương và phụ cấp mẫu phục vụ demo/kiểm thử.
 * Annotation {@code @Service} đăng ký class thành Spring Service Bean để sử dụng khi chưa kết nối dữ liệu hợp đồng thật.
 */
@Service
public class MockSalaryContractProvider implements SalaryContractProvider {
    /**
     * Chức năng: Xác nhận đây là provider dữ liệu lương giả lập.
     * Đầu vào: Annotation {@code @Override} ghi đè phương thức từ {@link SalaryContractProvider}.
     * Xử lý & Kết quả: Trả về {@code true}.
     */
    @Override public boolean isSynthetic() { return true; }

    /**
     * Chức năng: Tạo hồ sơ lương và phụ cấp mẫu cho một nhân viên cụ thể.
     * Đầu vào: {@code employeeId}, {@code periodStart}, {@code periodEnd}; gắn {@code @Override} triển khai interface.
     * Xử lý & Kết quả: Khởi tạo {@link EmployeeSalaryProfileDTO} với lương cơ bản 15.000.000đ, phụ cấp ăn trưa 730.000đ và xăng xe 500.000đ rồi trả về.
     */
    @Override
    public EmployeeSalaryProfileDTO getSalaryProfile(Long employeeId, LocalDate periodStart, LocalDate periodEnd) {
        EmployeeSalaryProfileDTO profile = new EmployeeSalaryProfileDTO();
        profile.setEmployeeId(employeeId);
        profile.setEmployeeCode("NV-" + employeeId);
        profile.setFullName("Nhân viên Mẫu " + employeeId);
        profile.setBaseSalary(new BigDecimal("15000000")); // Lương cơ bản mẫu: 15.000.000đ
        profile.setPayBasis("THANG");

        List<AllowanceItemDTO> allowances = new ArrayList<>();
        allowances.add(new AllowanceItemDTO("AN_TRUA", "Phụ cấp ăn trưa", new BigDecimal("730000"), "THEO_KY"));
        allowances.add(new AllowanceItemDTO("XANG_XE", "Phụ cấp đi lại", new BigDecimal("500000"), "THEO_KY"));
        profile.setAllowances(allowances);

        return profile;
    }

    /**
     * Chức năng: Tạo danh sách hồ sơ lương mẫu cho toàn bộ nhân viên giả lập trong kỳ.
     * Đầu vào: {@code periodStart}, {@code periodEnd}; gắn {@code @Override} triển khai interface.
     * Xử lý & Kết quả: Gọi {@code getSalaryProfile} cho 2 nhân viên mẫu (ID 1 và 2) và trả về danh sách {@link EmployeeSalaryProfileDTO}.
     */
    @Override
    public List<EmployeeSalaryProfileDTO> getAllActiveSalaryProfiles(LocalDate periodStart, LocalDate periodEnd) {
        List<EmployeeSalaryProfileDTO> list = new ArrayList<>();
        // Giả lập 2 nhân viên mẫu (A và B)
        list.add(getSalaryProfile(1L, periodStart, periodEnd));
        list.add(getSalaryProfile(2L, periodStart, periodEnd));
        return list;
    }
}