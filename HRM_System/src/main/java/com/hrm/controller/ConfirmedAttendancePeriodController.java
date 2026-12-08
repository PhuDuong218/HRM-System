package com.hrm.controller;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.ConfirmedAttendancePeriodService;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller tổng hợp số liệu chấm công đã xác nhận theo kỳ phục vụ đối soát công và tính lương.
 * Đường dẫn API gốc: /api/management/attendance/confirmed-summary.
 * {@code @RestController}, {@code @RequestMapping}: cung cấp endpoint GET trả về bảng tổng hợp công đã chốt.
 */
@RestController
@RequestMapping("/api/management/attendance/confirmed-summary")
public class ConfirmedAttendancePeriodController {
    private final ConfirmedAttendancePeriodService service;

    /**
     * Khởi tạo controller với {@link ConfirmedAttendancePeriodService}.
     */
    public ConfirmedAttendancePeriodController(ConfirmedAttendancePeriodService service) {
        this.service = service;
    }

    /**
     * Chức năng: Lấy báo cáo tổng hợp chấm công đã xác nhận trong khoảng thời gian (GET /api/management/attendance/confirmed-summary).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản quản lý; {@code @RequestParam} nhận {@code from}, {@code to} chuẩn ISO Date ({@code @DateTimeFormat}) và {@code employeeId} tùy chọn.
     * Xử lý & Kết quả: Gọi {@code service.summarize} và trả về {@link ConfirmedAttendancePeriodService.PeriodSummary}.
     */
    @GetMapping
    public ConfirmedAttendancePeriodService.PeriodSummary get(
            @AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long employeeId) {
        return service.summarize(actor, from, to, employeeId);
    }
}
