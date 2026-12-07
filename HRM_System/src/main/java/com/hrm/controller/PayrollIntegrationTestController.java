package com.hrm.controller;

import com.hrm.dto.AttendanceSummaryDTO;
import com.hrm.dto.EmployeeSalaryProfileDTO;
import com.hrm.service.provider.AttendanceDataProvider;
import com.hrm.service.provider.SalaryContractProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * Controller REST phục vụ kiểm thử tích hợp dữ liệu đầu vào cho module tính lương (hợp đồng lương và chấm công).
 * Đường dẫn gốc: {@code /payroll-integration-test}. Chỉ cho phép {@code ADMIN} có quyền {@code PAYROLL_MANAGE} truy cập qua {@code @PreAuthorize}.
 */
@RestController
@RequestMapping("/payroll-integration-test")
@PreAuthorize("hasRole('ADMIN') and hasAuthority('PAYROLL_MANAGE')")
public class PayrollIntegrationTestController {

    private final SalaryContractProvider salaryProvider;
    private final AttendanceDataProvider attendanceProvider;

    /**
     * Khởi tạo controller và tiêm các provider cung cấp dữ liệu lương hợp đồng và chấm công.
     */
    public PayrollIntegrationTestController(SalaryContractProvider salaryProvider, AttendanceDataProvider attendanceProvider) {
        this.salaryProvider = salaryProvider;
        this.attendanceProvider = attendanceProvider;
    }

    /**
     * Chức năng: Kiểm thử cổng lấy hồ sơ lương cơ bản và phụ cấp của một nhân viên (GET /payroll-integration-test/salary-profile/{employeeId}).
     * Đầu vào: {@code @PathVariable Long employeeId} là mã nhân viên cần kiểm tra.
     * Xử lý & Kết quả: Cố định khoảng ngày mẫu tháng 10/2026 và gọi {@code salaryProvider.getSalaryProfile(...)}, trả về {@link EmployeeSalaryProfileDTO}.
     */
    // Test cổng nhận lương & phụ cấp (P-06)
    @GetMapping("/salary-profile/{employeeId}")
    public ResponseEntity<EmployeeSalaryProfileDTO> getSalaryProfile(@PathVariable Long employeeId) {
        LocalDate start = LocalDate.of(2026, 10, 1);
        LocalDate end = LocalDate.of(2026, 10, 31);
        return ResponseEntity.ok(salaryProvider.getSalaryProfile(employeeId, start, end));
    }

    /**
     * Chức năng: Kiểm thử cổng tổng hợp ngày công, giờ làm thêm (OT) và đơn nghỉ phép của nhân viên (GET /payroll-integration-test/attendance/{employeeId}).
     * Đầu vào: {@code @PathVariable Long employeeId} là mã nhân viên cần kiểm tra.
     * Xử lý & Kết quả: Cố định khoảng ngày mẫu tháng 10/2026 và gọi {@code attendanceProvider.getAttendanceSummary(...)}, trả về {@link AttendanceSummaryDTO}.
     */
    // Test cổng nhận công, OT và đơn nghỉ (P-07)
    @GetMapping("/attendance/{employeeId}")
    public ResponseEntity<AttendanceSummaryDTO> getAttendance(@PathVariable Long employeeId) {
        LocalDate start = LocalDate.of(2026, 10, 1);
        LocalDate end = LocalDate.of(2026, 10, 31);
        return ResponseEntity.ok(attendanceProvider.getAttendanceSummary(employeeId, start, end));
    }
}
