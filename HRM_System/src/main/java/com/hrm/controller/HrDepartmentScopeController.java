package com.hrm.controller;

import com.hrm.dto.HrScopeDTOs.*;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.HrDepartmentScopeService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Controller quản trị phạm vi phòng ban phụ trách của các tài khoản HR (đường dẫn gốc: /api/admin/hr-scopes).
 * @RestController đánh dấu REST API; @RequestMapping định tuyến gốc; @PreAuthorize giới hạn chỉ ADMIN có quyền ACCOUNT_MANAGE được gọi.
 */
@RestController
@RequestMapping("/api/admin/hr-scopes")
@PreAuthorize("hasRole('ADMIN') and hasAuthority('ACCOUNT_MANAGE')")
public class HrDepartmentScopeController {
    private final HrDepartmentScopeService service;

    /**
     * Khởi tạo controller với HrDepartmentScopeService xử lý nghiệp vụ phân quyền phạm vi phòng ban cho HR.
     */
    public HrDepartmentScopeController(HrDepartmentScopeService service) {
        this.service = service;
    }

    /**
     * Chức năng: GET /api/admin/hr-scopes - Lấy toàn bộ danh sách phân công phạm vi phòng ban cho HR.
     * Đầu vào: @AuthenticationPrincipal AuthenticatedAccount actor (tài khoản ADMIN đang đăng nhập).
     * Xử lý & Kết quả: Gọi service.all(actor) và trả về danh sách ScopeView.
     */
    @GetMapping
    public List<ScopeView> all(@AuthenticationPrincipal AuthenticatedAccount actor) {
        return service.all(actor);
    }

    /**
     * Chức năng: GET /api/admin/hr-scopes/account/{accountId}/active-departments - Lấy các phòng ban đang có hiệu lực của tài khoản HR.
     * Đầu vào: @AuthenticationPrincipal actor, @PathVariable accountId; @PreAuthorize yêu cầu ADMIN có quyền ACCOUNT_MANAGE.
     * Xử lý & Kết quả: Gọi service.activeDepartments(actor, accountId) và trả về danh sách ActiveDepartment.
     */
    @GetMapping("/account/{accountId}/active-departments")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ACCOUNT_MANAGE')")
    public List<ActiveDepartment> activeDepartments(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long accountId) {
        return service.activeDepartments(actor, accountId);
    }

    /**
     * Chức năng: POST /api/admin/hr-scopes - Cấp mới quyền phụ trách một phòng ban cho tài khoản HR.
     * Đầu vào: @AuthenticationPrincipal actor, @Valid @RequestBody GrantRequest (tài khoản HR, phòng ban, hiệu lực, lý do).
     * Xử lý & Kết quả: Gọi service.grant(actor, request) để kiểm tra chồng lấn, lưu phân công và trả về ScopeView.
     */
    @PostMapping
    public ScopeView grant(@AuthenticationPrincipal AuthenticatedAccount actor,
            @Valid @RequestBody GrantRequest request) {
        return service.grant(actor, request);
    }

    /**
     * Chức năng: GET /api/admin/hr-scopes/account/{accountId}/department-options - Lấy danh sách phòng ban khả dụng để gán cho HR.
     * Đầu vào: @AuthenticationPrincipal actor, @PathVariable accountId; bảo vệ bởi @PreAuthorize.
     * Xử lý & Kết quả: Gọi service.departmentOptions(actor, accountId) và trả về danh sách DepartmentOption.
     */
    @GetMapping("/account/{accountId}/department-options")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ACCOUNT_MANAGE')")
    public List<DepartmentOption> departmentOptions(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long accountId) {
        return service.departmentOptions(actor, accountId);
    }

    /**
     * Chức năng: PUT /api/admin/hr-scopes/account/{accountId}/departments - Thay thế đồng bộ danh sách phòng ban phụ trách của HR.
     * Đầu vào: @AuthenticationPrincipal actor, @PathVariable accountId, @Valid @RequestBody ReplaceDepartmentsRequest.
     * Xử lý & Kết quả: Gọi service.replaceDepartments(actor, accountId, request) và trả về danh sách ActiveDepartment mới.
     */
    @PutMapping("/account/{accountId}/departments")
    @PreAuthorize("hasRole('ADMIN') and hasAuthority('ACCOUNT_MANAGE')")
    public List<ActiveDepartment> replaceDepartments(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long accountId, @Valid @RequestBody ReplaceDepartmentsRequest request) {
        return service.replaceDepartments(actor, accountId, request);
    }

    /**
     * Chức năng: PUT /api/admin/hr-scopes/{id} - Cập nhật khoảng thời gian hiệu lực của một phân công phạm vi HR.
     * Đầu vào: @AuthenticationPrincipal actor, @PathVariable id (mã phân công), @Valid @RequestBody UpdateRequest.
     * Xử lý & Kết quả: Gọi service.update(actor, id, request) và trả về ScopeView đã cập nhật.
     */
    @PutMapping("/{id}")
    public ScopeView update(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id, @Valid @RequestBody UpdateRequest request) {
        return service.update(actor, id, request);
    }

    /**
     * Chức năng: POST /api/admin/hr-scopes/{id}/revoke - Thu hồi phân công phạm vi phòng ban của tài khoản HR.
     * Đầu vào: @AuthenticationPrincipal actor, @PathVariable id (mã phân công), @Valid @RequestBody RevokeRequest (lý do thu hồi).
     * Xử lý & Kết quả: Gọi service.revoke(actor, id, request) và trả về ScopeView sau khi thu hồi.
     */
    @PostMapping("/{id}/revoke")
    public ScopeView revoke(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable long id, @Valid @RequestBody RevokeRequest request) {
        return service.revoke(actor, id, request);
    }
}
