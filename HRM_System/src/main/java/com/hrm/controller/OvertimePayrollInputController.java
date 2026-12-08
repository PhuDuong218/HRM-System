package com.hrm.controller;

import com.hrm.dto.OvertimeDTOs.PayrollInputs;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OvertimePayrollInputService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Read-only OT payroll input per payroll period. Same gate as the other OT
 * endpoints.
 *
 * Controller cung cấp dữ liệu đầu vào làm thêm giờ (OT) chỉ đọc phục vụ tính lương theo kỳ lương tại đường dẫn gốc {@code /api/overtime/payroll-inputs}.
 * Dùng {@code @RestController}, {@code @RequestMapping("/api/overtime/payroll-inputs")} và {@code @ConditionalOnProperty} để chỉ kích hoạt khi {@code hrm.task.api-enabled=true}.
 */
@RestController
@RequestMapping("/api/overtime/payroll-inputs")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class OvertimePayrollInputController {
    private final OvertimePayrollInputService service;

    /**
     * Khởi tạo controller và tiêm {@code OvertimePayrollInputService}.
     */
    public OvertimePayrollInputController(OvertimePayrollInputService service) {
        this.service = service;
    }

    /**
     * Chức năng: Lấy tổng hợp giờ làm thêm (OT) đầu vào phục vụ tính lương cho một kỳ lương cụ thể (GET {@code /api/overtime/payroll-inputs}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a} và {@code @RequestParam long periodId} (mã kỳ lương).
     * Xử lý & Kết quả: Gọi {@code service.forPeriod(a, periodId)}, trả về {@code PayrollInputs}.
     */
    @GetMapping
    public PayrollInputs forPeriod(@AuthenticationPrincipal AuthenticatedAccount a,
            @RequestParam long periodId) {
        return service.forPeriod(a, periodId);
    }
}
