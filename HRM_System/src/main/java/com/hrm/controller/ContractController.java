package com.hrm.controller;

import com.hrm.dto.*;
import com.hrm.enums.ContractStatus;
import com.hrm.service.ContractService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import com.hrm.service.ContractLifecycleService;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Controller quản lý hợp đồng lao động (tạo mới, tra cứu, xem lịch sử biến động, gia hạn và chấm dứt hợp đồng).
 * Đường dẫn API gốc: /contracts.
 * {@code @RestController}, {@code @RequestMapping}: khai báo REST API hợp đồng;
 * {@code @PreAuthorize}: giới hạn toàn bộ endpoint trong controller chỉ dành cho vai trò {@code ADMIN} hoặc {@code HR}.
 */
@RestController
@RequestMapping("/contracts")
@PreAuthorize("hasAnyRole('ADMIN','HR')")
public class ContractController {
    private final ContractService service;
    private final ContractLifecycleService lifecycle;

    /**
     * Khởi tạo controller với {@link ContractService} (CRUD/tra cứu) và {@link ContractLifecycleService} (gia hạn/chấm dứt).
     */
    public ContractController(ContractService service, ContractLifecycleService lifecycle) {
        this.service = service;
        this.lifecycle = lifecycle;
    }

    /**
     * Chức năng: Tạo mới hợp đồng lao động cho nhân viên (POST /contracts).
     * Đầu vào: {@code @Valid @RequestBody} kiểm tra dữ liệu hợp đồng {@link ContractCreateRequest}.
     * Xử lý & Kết quả: Gọi {@code service.create} và trả về {@link ContractResponse} với mã trạng thái HTTP 201 CREATED.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContractResponse create(@Valid @RequestBody ContractCreateRequest request) {
        return service.create(request);
    }

    /**
     * Chức năng: Xem thông tin chi tiết của một hợp đồng theo ID (GET /contracts/{id}).
     * Đầu vào: {@code @PathVariable} lấy {@code id} hợp đồng.
     * Xử lý & Kết quả: Gọi {@code service.getOne} và trả về {@link ContractResponse}.
     */
    @GetMapping("/{id}")
    public ContractResponse getOne(@PathVariable Long id) {
        return service.getOne(id);
    }

    /**
     * Chức năng: Xem lịch sử thay đổi/kiểm toán (audit history) của một hợp đồng (GET /contracts/{id}/history).
     * Đầu vào: {@code @PathVariable} lấy {@code id} hợp đồng.
     * Xử lý & Kết quả: Gọi {@code service.history} và trả về danh sách {@link com.hrm.service.ContractAuditService.HistoryEntry}.
     */
    @GetMapping("/{id}/history")
    public java.util.List<com.hrm.service.ContractAuditService.HistoryEntry> history(@PathVariable Long id) {
        return service.history(id);
    }

    /**
     * Chức năng: Tìm kiếm và phân trang danh sách hợp đồng lao động (GET /contracts).
     * Đầu vào: Các {@code @RequestParam} lọc theo {@code employeeId}, {@code status} ({@link ContractStatus}), từ khóa {@code q}, khoảng ngày {@code from}-{@code to} chuẩn ISO Date, và tham số phân trang {@code page}, {@code size}.
     * Xử lý & Kết quả: Gọi {@code service.search} và trả về {@link PageResponse} chứa danh sách {@link ContractResponse}.
     */
    @GetMapping
    public PageResponse<ContractResponse> search(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) ContractStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return service.search(employeeId, status, q, from, to, page, size);
    }

    /**
     * Chức năng: Gia hạn hợp đồng lao động hiện tại bằng cách tạo phụ lục/hợp đồng nối tiếp (POST /contracts/{id}/renew).
     * Đầu vào: {@code @PathVariable} lấy ID hợp đồng gốc; {@code @Valid @RequestBody} nhận thông tin gia hạn {@link ContractRenewRequest}.
     * Xử lý & Kết quả: Gọi {@code lifecycle.renew} và trả về {@link ContractResponse} mới với mã HTTP 201 CREATED.
     */
    @PostMapping("/{id}/renew")
    @ResponseStatus(HttpStatus.CREATED)
    public ContractResponse renew(@PathVariable Long id,
            @Valid @RequestBody ContractRenewRequest request) {
        return lifecycle.renew(id, request);
    }

    /**
     * Chức năng: Chấm dứt hợp đồng lao động trước hoặc đúng hạn (POST /contracts/{id}/terminate).
     * Đầu vào: {@code @PathVariable} lấy ID hợp đồng; {@code @Valid @RequestBody} nhận lý do/ngày chấm dứt {@link ContractTerminateRequest}.
     * Xử lý & Kết quả: Gọi {@code lifecycle.terminate} và trả về {@link ContractResponse} đã cập nhật trạng thái chấm dứt.
     */
    @PostMapping("/{id}/terminate")
    public ContractResponse terminate(@PathVariable Long id,
            @Valid @RequestBody ContractTerminateRequest request) {
        return lifecycle.terminate(id, request);
    }
}
