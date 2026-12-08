package com.hrm.controller;

import com.hrm.dto.DecisionPayrollResult;
import com.hrm.service.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Controller cung cấp API tra cứu các khoản cộng/trừ từ quyết định khen thưởng, kỷ luật đưa vào kỳ lương.
 * {@code @RestController}: xử lý REST API trả về JSON;
 * {@code @PreAuthorize}: giới hạn quyền truy cập cho vai trò ADMIN hoặc HR.
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN','HR')")
public class DecisionPayrollController {
    private final DecisionPayrollService service;
    private final DecisionActorProvider actors;

    /** Khởi tạo controller với service tính khoản quyết định theo kỳ lương và provider kiểm tra quyền người thao tác. */
    public DecisionPayrollController(DecisionPayrollService service, DecisionActorProvider actors) {
        this.service = service;
        this.actors = actors;
    }

    /**
     * Chức năng: Lấy danh sách khoản thưởng/phạt từ quyết định áp dụng cho nhân viên trong kỳ lương (GET /employees/{employeeId}/decision-payroll-items).
     * Đầu vào: {@code @PathVariable} employeeId (mã nhân viên); {@code @RequestParam} periodId (mã kỳ lương).
     * Xử lý & Kết quả: Kiểm tra quyền quản lý qua {@code DecisionActorProvider}, sau đó gọi {@code DecisionPayrollService.getForPeriod} và trả về {@code DecisionPayrollResult}.
     */
    @GetMapping("/employees/{employeeId}/decision-payroll-items")
    public DecisionPayrollResult get(@PathVariable Long employeeId, @RequestParam Long periodId) {
        // Xác thực lại quyền quản lý thực tế của người đang đăng nhập trước khi trả dữ liệu lương
        actors.requireManager();
        return service.getForPeriod(employeeId, periodId);
    }
}