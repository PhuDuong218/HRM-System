
package com.hrm.controller;

import com.hrm.repository.projection.EmployeePayrollLineView;
import com.hrm.repository.projection.EmployeePayslipView;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.PayrollService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Controller REST phục vụ nhân viên tự tra cứu thông tin lương và phiếu lương cá nhân.
 * Đường dẫn gốc: {@code /api/me}. Đánh dấu {@code @RestController} để trả dữ liệu JSON trực tiếp.
 */
@RestController
@RequestMapping("/api/me")
public class PayrollController {

    private final PayrollService payrollService;

    /**
     * Khởi tạo controller và tiêm {@link PayrollService} xử lý nghiệp vụ lương cá nhân.
     */
    public PayrollController(PayrollService payrollService) {
        this.payrollService = payrollService;
    }

    /**
     * Chức năng: Lấy bảng chi tiết các khoản lương cá nhân của nhân viên đang đăng nhập (GET /api/me/salary).
     * Đầu vào & Phân quyền: {@code @PreAuthorize("hasAuthority('payroll.self.view')")} kiểm tra quyền tự xem lương;
     * nhận {@link Authentication} để trích xuất tài khoản hiện tại.
     * Xử lý & Kết quả: Ép kiểu principal sang {@link AuthenticatedAccount} và gọi {@code payrollService.getMySalary(...)}.
     */
    @GetMapping("/salary")
    @PreAuthorize("hasAuthority('payroll.self.view')")
    public List<EmployeePayrollLineView> getMySalary(
            Authentication authentication) {

        return payrollService.getMySalary(
                (AuthenticatedAccount) authentication.getPrincipal());
    }

    /**
     * Chức năng: Lấy danh sách phiếu lương qua các kỳ của nhân viên đang đăng nhập (GET /api/me/payslips).
     * Đầu vào & Phân quyền: {@code @PreAuthorize("hasAuthority('payslip.self.view')")} kiểm tra quyền tự xem phiếu lương;
     * nhận {@link Authentication} để xác định người dùng hiện tại.
     * Xử lý & Kết quả: Trích xuất {@link AuthenticatedAccount} từ principal và gọi {@code payrollService.getMyPayslips(...)}.
     */
    @GetMapping("/payslips")
    @PreAuthorize("hasAuthority('payslip.self.view')")
    public List<EmployeePayslipView> getMyPayslips(
            Authentication authentication) {

        return payrollService.getMyPayslips(
                (AuthenticatedAccount) authentication.getPrincipal());
    }
}
