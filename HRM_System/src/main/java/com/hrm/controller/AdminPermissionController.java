package com.hrm.controller;

import com.hrm.dto.AdminAccessDTOs.*;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AdminAccessService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller REST quản lý danh mục quyền hạn (Permission) trong phân hệ phân quyền dành cho quản trị viên.
 * Đường dẫn API gốc: {@code /api/admin/permissions}. {@code @RestController} trả về dữ liệu JSON, {@code @RequestMapping} định nghĩa URL gốc,
 * và {@code @PreAuthorize} yêu cầu quyền {@code ADMIN} cùng authority {@code ACCOUNT_MANAGE} cho mọi thao tác.
 */
@RestController
@RequestMapping("/api/admin/permissions")
@PreAuthorize("hasRole('ADMIN') and hasAuthority('ACCOUNT_MANAGE')")
public class AdminPermissionController {
    private final AdminAccessService service;
    /**
     * Khởi tạo controller với {@code AdminAccessService} để xử lý nghiệp vụ quyền hạn.
     */
    public AdminPermissionController(AdminAccessService service) { this.service = service; }
    /**
     * Chức năng: {@code GET /api/admin/permissions} — Lấy danh sách toàn bộ quyền hạn trong hệ thống.
     * Đầu vào / Annotation: Không có tham số đầu vào.
     * Xử lý & Kết quả: Gọi {@code service.permissions()} và trả về {@code List<PermissionView>}.
     */
    @GetMapping
    public List<PermissionView> list() { return service.permissions(); }
    /**
     * Chức năng: {@code GET /api/admin/permissions/{id}} — Xem thông tin chi tiết một quyền hạn.
     * Đầu vào / Annotation: {@code @PathVariable id} là mã quyền hạn cần xem.
     * Xử lý & Kết quả: Gọi {@code service.permission(id)} trả về {@code PermissionView}.
     */
    @GetMapping("/{id}")
    public PermissionView get(@PathVariable long id) { return service.permission(id); }
    /**
     * Chức năng: {@code PUT /api/admin/permissions/{id}} — Cập nhật cấu hình quyền hạn.
     * Đầu vào / Annotation: {@code @AuthenticationPrincipal actor}, {@code @PathVariable id}, {@code @Valid @RequestBody UpdatePermission}.
     * Xử lý & Kết quả: Gọi {@code service.updatePermission(actor, id, request)} và trả về {@code PermissionView}.
     */
    @PutMapping("/{id}")
    public PermissionView update(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody UpdatePermission request) { return service.updatePermission(actor, id, request); }
    /**
     * Chức năng: {@code PATCH /api/admin/permissions/{id}/details} — Chỉnh sửa thông tin mô tả chi tiết của quyền hạn.
     * Đầu vào / Annotation: {@code @AuthenticationPrincipal actor}, {@code @PathVariable id}, {@code @Valid @RequestBody EditPermissionDetails}.
     * Xử lý & Kết quả: Gọi {@code service.editPermissionDetails(actor, id, request)} và trả về {@code PermissionView}.
     */
    @PatchMapping("/{id}/details")
    public PermissionView details(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody EditPermissionDetails request) { return service.editPermissionDetails(actor, id, request); }
}
