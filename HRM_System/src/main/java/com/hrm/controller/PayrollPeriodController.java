package com.hrm.controller;

import com.hrm.dto.PayrollPeriodDTO;
import com.hrm.dto.PayrollPeriodRequestDTO;
import com.hrm.service.PayrollPeriodService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller REST quản lý các kỳ lương (chu kỳ tính lương theo tháng/giai đoạn) trong hệ thống HRM.
 * Đường dẫn gốc: {@code /payroll-periods} hoặc {@code /api/payroll-periods}.
 * Mặc định {@code @PreAuthorize} yêu cầu vai trò {@code ADMIN} hoặc {@code HR} và quyền {@code PAYROLL_MANAGE}.
 */
@RestController
@RequestMapping({"/payroll-periods", "/api/payroll-periods"})
@PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAuthority('PAYROLL_MANAGE')")
public class PayrollPeriodController {

    private final PayrollPeriodService service;

    /**
     * Khởi tạo controller và tiêm {@link PayrollPeriodService} xử lý nghiệp vụ kỳ lương.
     */
    public PayrollPeriodController(PayrollPeriodService service) {
        this.service = service;
    }

    /**
     * Chức năng: Lấy danh sách toàn bộ kỳ lương (GET /payroll-periods hoặc /api/payroll-periods).
     * Phân quyền: {@code @PreAuthorize} cho phép {@code ADMIN} hoặc {@code HR} có quyền {@code PAYROLL_VIEW} hoặc {@code PAYROLL_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code service.getAllPeriods()} và trả về danh sách {@link PayrollPeriodDTO} kèm HTTP 200 OK.
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public ResponseEntity<List<PayrollPeriodDTO>> getAll() {
        return ResponseEntity.ok(service.getAllPeriods());
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một kỳ lương theo mã định danh (GET /payroll-periods/{id}).
     * Đầu vào & Phân quyền: {@code @PathVariable Long id} là ID kỳ lương; yêu cầu {@code ADMIN}/{@code HR} có quyền xem hoặc quản lý lương.
     * Xử lý & Kết quả: Gọi {@code service.getPeriodById(id)} và trả về {@link PayrollPeriodDTO}.
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAnyAuthority('PAYROLL_VIEW', 'PAYROLL_MANAGE')")
    public ResponseEntity<PayrollPeriodDTO> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getPeriodById(id));
    }

    /**
     * Chức năng: Tạo mới một kỳ lương (POST /payroll-periods).
     * Đầu vào: {@code @Valid @RequestBody PayrollPeriodRequestDTO request} kiểm tra tính hợp lệ của tên kỳ, ngày bắt đầu và kết thúc.
     * Xử lý & Kết quả: Gọi {@code service.createPeriod(request)} và trả về kỳ lương vừa tạo với HTTP 201 Created.
     */
    @PostMapping
    public ResponseEntity<PayrollPeriodDTO> create(@Valid @RequestBody PayrollPeriodRequestDTO request) {
        PayrollPeriodDTO created = service.createPeriod(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Chức năng: Cập nhật thông tin một kỳ lương đã tồn tại (PUT /payroll-periods/{id}).
     * Đầu vào: {@code @PathVariable Long id} là ID kỳ lương cần sửa; {@code @Valid @RequestBody PayrollPeriodRequestDTO request} là dữ liệu mới.
     * Xử lý & Kết quả: Gọi {@code service.updatePeriod(id, request)} và trả về {@link PayrollPeriodDTO} đã cập nhật.
     */
    @PutMapping("/{id}")
    public ResponseEntity<PayrollPeriodDTO> update(@PathVariable Long id, @Valid @RequestBody PayrollPeriodRequestDTO request) {
        return ResponseEntity.ok(service.updatePeriod(id, request));
    }
}
