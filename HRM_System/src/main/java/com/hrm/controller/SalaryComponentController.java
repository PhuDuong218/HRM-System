package com.hrm.controller;

import com.hrm.dto.SalaryComponentDTO;
import com.hrm.dto.SalaryComponentRequestDTO;
import com.hrm.service.SalaryComponentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller REST quản lý danh mục các thành phần lương (lương cơ bản, phụ cấp, thưởng, khấu trừ...).
 * Đường dẫn gốc: /salary-components hoặc /api/salary-components.
 * Annotation: @RestController (API trả JSON), @RequestMapping (khai báo 2 đường dẫn gốc),
 * @PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAuthority('PAYROLL_MANAGE')") (yêu cầu ADMIN/HR và quyền PAYROLL_MANAGE).
 */
@RestController
@RequestMapping({"/salary-components", "/api/salary-components"}) // Gọi thử: http://localhost:2005/salary-components
@PreAuthorize("hasAnyRole('ADMIN', 'HR') and hasAuthority('PAYROLL_MANAGE')")
public class SalaryComponentController {

    private final SalaryComponentService service;

    /**
     * Khởi tạo controller với service quản lý thành phần lương.
     */
    public SalaryComponentController(SalaryComponentService service) {
        this.service = service;
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách thành phần lương (GET /salary-components).
     * Xử lý & Kết quả: Gọi service.getAllComponents và trả về ResponseEntity<List<SalaryComponentDTO>>.
     */
    @GetMapping
    public ResponseEntity<List<SalaryComponentDTO>> getAll() {
        return ResponseEntity.ok(service.getAllComponents());
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một thành phần lương theo ID (GET /salary-components/{id}).
     * Đầu vào: @PathVariable Long id.
     * Xử lý & Kết quả: Gọi service.getComponentById và trả về ResponseEntity<SalaryComponentDTO>.
     */
    @GetMapping("/{id}")
    public ResponseEntity<SalaryComponentDTO> getById(@PathVariable Long id) {
        return ResponseEntity.ok(service.getComponentById(id));
    }

    /**
     * Chức năng: Tạo mới thành phần lương (POST /salary-components, trả mã 201 CREATED).
     * Đầu vào: @Valid @RequestBody SalaryComponentRequestDTO request (kiểm tra hợp lệ dữ liệu).
     * Xử lý & Kết quả: Gọi service.createComponent và trả về SalaryComponentDTO vừa tạo.
     */
    @PostMapping
    public ResponseEntity<SalaryComponentDTO> create(@Valid @RequestBody SalaryComponentRequestDTO request) {
        SalaryComponentDTO created = service.createComponent(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    /**
     * Chức năng: Cập nhật thông tin thành phần lương (PUT /salary-components/{id}).
     * Đầu vào: @PathVariable Long id, @Valid @RequestBody SalaryComponentRequestDTO request.
     * Xử lý & Kết quả: Gọi service.updateComponent và trả về ResponseEntity<SalaryComponentDTO>.
     */
    @PutMapping("/{id}")
    public ResponseEntity<SalaryComponentDTO> update(@PathVariable Long id, @Valid @RequestBody SalaryComponentRequestDTO request) {
        return ResponseEntity.ok(service.updateComponent(id, request));
    }

    /**
     * Chức năng: Ngừng kích hoạt (xóa mềm) thành phần lương theo ID (DELETE /salary-components/{id}).
     * Đầu vào: @PathVariable Long id.
     * Xử lý & Kết quả: Gọi service.deactivateComponent và trả về thông báo xác nhận dạng chuỗi.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<String> delete(@PathVariable Long id) {
        service.deactivateComponent(id);
        return ResponseEntity.ok("Đã ngừng kích hoạt thành phần lương thành công!");
    }
}