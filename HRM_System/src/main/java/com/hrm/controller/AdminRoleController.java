package com.hrm.controller;

import com.hrm.dto.AdminAccessDTOs.*;
import com.hrm.service.AdminAccessService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Controller REST tra cứu danh sách và thông tin vai trò (Role) trong hệ thống phân quyền.
 * Đường dẫn API gốc: {@code /api/admin/roles}. {@code @RestController} trả về JSON, {@code @RequestMapping} đặt tiền tố URL,
 * và {@code @PreAuthorize} yêu cầu quyền {@code ADMIN} cùng authority {@code ACCOUNT_MANAGE}.
 */
@RestController
@RequestMapping("/api/admin/roles")
@PreAuthorize("hasRole('ADMIN') and hasAuthority('ACCOUNT_MANAGE')")
public class AdminRoleController {
    private final AdminAccessService service;
    /**
     * Khởi tạo controller với {@code AdminAccessService} để truy vấn dữ liệu vai trò.
     */
    public AdminRoleController(AdminAccessService service) { this.service = service; }
    /**
     * Chức năng: {@code GET /api/admin/roles} — Lấy danh sách tất cả vai trò trong hệ thống.
     * Đầu vào / Annotation: Không có tham số đầu vào.
     * Xử lý & Kết quả: Gọi {@code service.roles()} và trả về {@code List<RoleView>}.
     */
    @GetMapping
    public List<RoleView> list() { return service.roles(); }
    /**
     * Chức năng: {@code GET /api/admin/roles/{id}} — Xem thông tin chi tiết của một vai trò.
     * Đầu vào / Annotation: {@code @PathVariable id} là mã định danh vai trò cần tra cứu.
     * Xử lý & Kết quả: Gọi {@code service.role(id)} trả về {@code RoleView}.
     */
    @GetMapping("/{id}")
    public RoleView get(@PathVariable long id) { return service.role(id); }
}
