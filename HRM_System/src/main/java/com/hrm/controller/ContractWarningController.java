package com.hrm.controller;

import com.hrm.dto.*;
import com.hrm.service.ContractWarningService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Dedicated warning routes; intentionally independent of Viet's ContractStatistics module. */
/**
 * Controller cung cấp các API cảnh báo nghiệp vụ hợp đồng cho bộ phận nhân sự.
 * Bao gồm cảnh báo hợp đồng sắp hết hạn và danh sách nhân viên chưa có hợp đồng đang hiệu lực.
 * {@code @RestController}: trả JSON trực tiếp; {@code @PreAuthorize}: chỉ cho phép vai trò ADMIN hoặc HR.
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN','HR')")
public class ContractWarningController {
    private final ContractWarningService service;

    /** Khởi tạo controller với service tra cứu cảnh báo hợp đồng. */
    public ContractWarningController(ContractWarningService service) {
        this.service = service;
    }

    /**
     * Chức năng: Lấy danh sách phân trang các hợp đồng sắp hết hạn trong số ngày tới (GET /contracts/expiring).
     * Đầu vào: {@code @RequestParam} days (số ngày ngưỡng cảnh báo, mặc định 30), page (mặc định 0), size (mặc định 10).
     * Xử lý & Kết quả: Gọi {@code ContractWarningService.expiring} và trả về {@code PageResponse<ExpiringContractResponse>}.
     */
    @GetMapping("/contracts/expiring")
    public PageResponse<ExpiringContractResponse> expiring(
            @RequestParam(defaultValue = "30") int days,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return service.expiring(days, page, size);
    }

    /**
     * Chức năng: Lấy danh sách phân trang nhân viên hiện chưa có hợp đồng còn hiệu lực (GET /employees/without-active-contract).
     * Đầu vào: {@code @RequestParam} page (trang hiện tại, mặc định 0) và size (kích thước trang, mặc định 10).
     * Xử lý & Kết quả: Gọi {@code ContractWarningService.withoutActive} và trả về {@code PageResponse<EmployeeWithoutActiveContractResponse>}.
     */
    @GetMapping("/employees/without-active-contract")
    public PageResponse<EmployeeWithoutActiveContractResponse> withoutActive(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return service.withoutActive(page, size);
    }
}
