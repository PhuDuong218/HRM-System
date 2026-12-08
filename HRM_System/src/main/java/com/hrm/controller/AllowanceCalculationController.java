package com.hrm.controller;

import com.hrm.dto.AllowanceCalculationResult;
import com.hrm.service.AllowanceCalculationService;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Controller REST tính toán phụ cấp cho nhân viên theo kỳ lương.
 * Hỗ trợ đường dẫn {@code /employees/{employeeId}/allowance-calculations} và {@code /api/employees/{employeeId}/allowance-calculations}.
 * {@code @RestController} trả về JSON; {@code @PreAuthorize} giới hạn chỉ vai trò {@code ADMIN} hoặc {@code HR} được phép truy cập.
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN','HR')")
public class AllowanceCalculationController {
    private final AllowanceCalculationService service;
    /**
     * Khởi tạo controller và tiêm {@code AllowanceCalculationService} để thực hiện tính toán phụ cấp.
     */
    public AllowanceCalculationController(AllowanceCalculationService service) { this.service=service; }
    /**
     * Chức năng: {@code GET /employees/{employeeId}/allowance-calculations} (hoặc có tiền tố {@code /api}) — Tính toán chi tiết phụ cấp của nhân viên theo kỳ lương.
     * Đầu vào / Annotation: {@code @PathVariable employeeId} là mã nhân viên; {@code @RequestParam periodId} là mã kỳ lương cần tính.
     * Xử lý & Kết quả: Gọi {@code service.calculate(employeeId, periodId)} và trả về kết quả {@code AllowanceCalculationResult}.
     */
    @GetMapping({"/employees/{employeeId}/allowance-calculations", "/api/employees/{employeeId}/allowance-calculations"})
    public AllowanceCalculationResult calculate(@PathVariable Long employeeId,@RequestParam Long periodId) {
        return service.calculate(employeeId,periodId);
    }
}
