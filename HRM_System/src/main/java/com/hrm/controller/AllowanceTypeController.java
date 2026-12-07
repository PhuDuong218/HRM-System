package com.hrm.controller;

import java.util.List;
import com.hrm.dto.*;
import com.hrm.service.AllowanceTypeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Controller REST quản lý danh mục loại phụ cấp (xem, tạo mới, cập nhật, ngừng áp dụng) trong phân hệ lương thưởng.
 * Đường dẫn API gốc: {@code /allowance-types}. {@code @RestController} trả về JSON, {@code @RequestMapping} định nghĩa URL gốc,
 * và {@code @PreAuthorize} giới hạn quyền truy cập cho vai trò {@code ADMIN} hoặc {@code HR}.
 */
@RestController
@RequestMapping("/allowance-types")
@PreAuthorize("hasAnyRole('ADMIN','HR')")
public class AllowanceTypeController {
    private final AllowanceTypeService service;
    /**
     * Khởi tạo controller với {@code AllowanceTypeService} để quản lý danh mục loại phụ cấp.
     */
    public AllowanceTypeController(AllowanceTypeService service) { this.service=service; }
    /**
     * Chức năng: {@code GET /allowance-types} — Lấy danh sách tất cả loại phụ cấp.
     * Đầu vào / Annotation: Không có tham số đầu vào.
     * Xử lý & Kết quả: Gọi {@code service.list()} trả về {@code List<AllowanceTypeResponse>}.
     */
    @GetMapping public List<AllowanceTypeResponse> list() { return service.list(); }
    /**
     * Chức năng: {@code GET /allowance-types/{id}} — Xem thông tin chi tiết một loại phụ cấp.
     * Đầu vào / Annotation: {@code @PathVariable id} là mã loại phụ cấp.
     * Xử lý & Kết quả: Gọi {@code service.get(id)} trả về {@code AllowanceTypeResponse}.
     */
    @GetMapping("/{id}") public AllowanceTypeResponse get(@PathVariable Long id) { return service.get(id); }
    /**
     * Chức năng: {@code POST /allowance-types} — Tạo mới một loại phụ cấp.
     * Đầu vào / Annotation: {@code @Valid @RequestBody r} kiểm tra hợp lệ dữ liệu loại phụ cấp mới; {@code @ResponseStatus} đặt mã trả về {@code 201 Created}.
     * Xử lý & Kết quả: Gọi {@code service.create(r)} và trả về {@code AllowanceTypeResponse} vừa tạo.
     */
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public AllowanceTypeResponse create(@Valid @RequestBody AllowanceTypeRequest r) { return service.create(r); }
    /**
     * Chức năng: {@code PUT /allowance-types/{id}} — Cập nhật thông tin loại phụ cấp.
     * Đầu vào / Annotation: {@code @PathVariable id} là mã loại phụ cấp; {@code @Valid @RequestBody r} là dữ liệu cập nhật.
     * Xử lý & Kết quả: Gọi {@code service.update(id, r)} trả về {@code AllowanceTypeResponse}.
     */
    @PutMapping("/{id}")
    public AllowanceTypeResponse update(@PathVariable Long id,@Valid @RequestBody AllowanceTypeRequest r) { return service.update(id,r); }
    /**
     * Chức năng: {@code DELETE /allowance-types/{id}} — Ngừng kích hoạt (xóa mềm) một loại phụ cấp kèm lý do.
     * Đầu vào / Annotation: {@code @PathVariable id} là mã loại phụ cấp; {@code @RequestParam reason} là lý do ngừng áp dụng; {@code @ResponseStatus} trả về {@code 204 No Content}.
     * Xử lý & Kết quả: Gọi {@code service.deactivate(id, reason)}.
     */
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable Long id,@RequestParam String reason) { service.deactivate(id,reason); }
}