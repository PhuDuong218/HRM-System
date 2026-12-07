package com.hrm.controller;

import java.util.List;
import com.hrm.dto.ContractTypeRequest;
import com.hrm.dto.ContractTypeResponse;
import com.hrm.service.ContractTypeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Controller quản lý danh mục loại hợp đồng lao động (thử việc, có thời hạn, không thời hạn...).
 * Đường dẫn API gốc: {@code /contract-types}.
 * {@code @RestController}: xử lý REST API; {@code @RequestMapping}: gắn tiền tố URL;
 * {@code @PreAuthorize}: chỉ cho phép người dùng có vai trò ADMIN hoặc HR truy cập.
 */
@RestController
@RequestMapping("/contract-types")
@PreAuthorize("hasAnyRole('ADMIN','HR')")
public class ContractTypeController {
    private final ContractTypeService service;
    /** Khởi tạo controller với service quản lý loại hợp đồng. */
    public ContractTypeController(ContractTypeService service) { this.service = service; }

    /**
     * Chức năng: Lấy toàn bộ danh sách loại hợp đồng (GET /contract-types).
     * Đầu vào: Không có tham số đầu vào.
     * Xử lý & Kết quả: Gọi {@code ContractTypeService.getAll} và trả về danh sách {@code ContractTypeResponse}.
     */
    @GetMapping
    public List<ContractTypeResponse> getAll() { return service.getAll(); }

    /**
     * Chức năng: Lấy thông tin chi tiết một loại hợp đồng theo mã (GET /contract-types/{id}).
     * Đầu vào: {@code @PathVariable} id là mã loại hợp đồng.
     * Xử lý & Kết quả: Gọi {@code ContractTypeService.getOne} và trả về {@code ContractTypeResponse}.
     */
    @GetMapping("/{id}")
    public ContractTypeResponse getOne(@PathVariable Long id) { return service.getOne(id); }

    /**
     * Chức năng: Tạo mới một loại hợp đồng (POST /contract-types, mã 201 Created).
     * Đầu vào: {@code @Valid @RequestBody} request chứa thông tin loại hợp đồng đã kiểm tra hợp lệ.
     * Xử lý & Kết quả: Gọi {@code ContractTypeService.create} và trả về {@code ContractTypeResponse} vừa tạo.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContractTypeResponse create(@Valid @RequestBody ContractTypeRequest request) {
        return service.create(request);
    }

    /**
     * Chức năng: Cập nhật thông tin loại hợp đồng theo mã (PUT /contract-types/{id}).
     * Đầu vào: {@code @PathVariable} id; {@code @Valid @RequestBody} request chứa dữ liệu cập nhật.
     * Xử lý & Kết quả: Gọi {@code ContractTypeService.update} và trả về {@code ContractTypeResponse} sau khi sửa.
     */
    @PutMapping("/{id}")
    public ContractTypeResponse update(@PathVariable Long id,
            @Valid @RequestBody ContractTypeRequest request) {
        return service.update(id, request);
    }

    /**
     * Chức năng: Ngừng kích hoạt (xóa mềm) loại hợp đồng theo mã (DELETE /contract-types/{id}, mã 204 No Content).
     * Đầu vào: {@code @PathVariable} id là mã loại hợp đồng cần ngừng sử dụng.
     * Xử lý & Kết quả: Gọi {@code ContractTypeService.deactivate} để cập nhật trạng thái, không trả về nội dung.
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable Long id) { service.deactivate(id); }
}