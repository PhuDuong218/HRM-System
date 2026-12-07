package com.hrm.service;

import com.hrm.repository.PayrollRepository;
import com.hrm.repository.projection.EmployeePayrollLineView;
import com.hrm.repository.projection.EmployeePayslipView;
import com.hrm.security.AuthenticatedAccount;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Service tra cứu lương và phiếu lương dành cho nhân viên tự xem (`@Service`).
 * Chỉ trả về các dòng lương / phiếu lương từ những đợt bảng lương đã được công bố (`published`).
 */
@Service
public class PayrollService {

    /** Repository truy vấn dữ liệu bảng lương và phiếu lương đã công bố. */
    private final PayrollRepository payrollRepository;

    /**
     * Tiêm tùy chọn (`required = false`) và khởi tạo trễ (`@Lazy`) để tránh vòng lặp phụ thuộc bean
     * khi cần nâng cấp dữ liệu các đợt lương cũ trước khi nhân viên tra cứu.
     */
    @Autowired(required = false)
    @Lazy
    private PayrollExecutionService payrollExecutionService;

    /**
     * Khởi tạo service với `PayrollRepository`.
     */
    public PayrollService(PayrollRepository payrollRepository) {
        this.payrollRepository = payrollRepository;
    }

    /**
     * Chức năng: Lấy danh sách các dòng chi tiết lương đã công bố của nhân viên đang đăng nhập.
     * Đầu vào: `actor` (`AuthenticatedAccount`) — tài khoản đang đăng nhập để xác định `employeeId`.
     * Xử lý & Kết quả: Nâng cấp dữ liệu đợt lương cũ nếu `payrollExecutionService` khả dụng,
     * sau đó gọi `payrollRepository.findPublishedSalaryLines(actor.employeeId())`.
     */
    public List<EmployeePayrollLineView> getMySalary(AuthenticatedAccount actor) {
        // Đồng bộ nâng cấp dữ liệu bảng lương cũ (nếu có) trước khi trả về cho nhân viên
        if (payrollExecutionService != null) {
            payrollExecutionService.upgradeAllLegacyBatchesIfNeeded();
        }
        return payrollRepository.findPublishedSalaryLines(actor.employeeId());
    }

    /**
     * Chức năng: Lấy danh sách phiếu lương đã công bố của nhân viên đang đăng nhập.
     * Đầu vào: `actor` (`AuthenticatedAccount`) — tài khoản đang đăng nhập để xác định `employeeId`.
     * Xử lý & Kết quả: Nâng cấp dữ liệu đợt lương cũ nếu `payrollExecutionService` khả dụng,
     * sau đó gọi `payrollRepository.findPublishedPayslips(actor.employeeId())`.
     */
    public List<EmployeePayslipView> getMyPayslips(AuthenticatedAccount actor) {
        // Đồng bộ nâng cấp dữ liệu bảng lương cũ (nếu có) trước khi xuất danh sách phiếu lương
        if (payrollExecutionService != null) {
            payrollExecutionService.upgradeAllLegacyBatchesIfNeeded();
        }
        return payrollRepository.findPublishedPayslips(actor.employeeId());
    }
}
