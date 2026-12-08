package com.hrm.controller;

import com.hrm.dto.AdminAccessDTOs.*;
import com.hrm.dto.PageResponse;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AdminAccessService;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller REST quản lý tài khoản người dùng dành cho quản trị viên (tra cứu, cấp mới, cập nhật, đổi trạng thái, sửa định danh, xóa).
 * Đường dẫn API gốc: {@code /api/admin/accounts}. {@code @RestController} trả về JSON, {@code @RequestMapping} đặt URL gốc,
 * và {@code @PreAuthorize} ở mức class yêu cầu người gọi phải có vai trò {@code ADMIN} cùng quyền {@code ACCOUNT_MANAGE}.
 */
@RestController
@RequestMapping("/api/admin/accounts")
@PreAuthorize("hasRole('ADMIN') and hasAuthority('ACCOUNT_MANAGE')")
public class AdminAccountManagementController {
    private final AdminAccessService service;
    /**
     * Khởi tạo controller và tiêm {@code AdminAccessService} để thực thi nghiệp vụ quản lý tài khoản.
     */
    public AdminAccountManagementController(AdminAccessService service) { this.service = service; }

    /**
     * Chức năng: {@code GET /api/admin/accounts} — Lấy danh sách tài khoản có phân trang và lọc dữ liệu.
     * Đầu vào / Annotation: Các {@code @RequestParam} gồm {@code page}, {@code size}, từ khóa {@code keyword}, trạng thái {@code active}, mã vai trò {@code roleId}, lọc trưởng phòng {@code departmentHead}.
     * Xử lý & Kết quả: Gọi {@code service.accounts(...)} và trả về trang dữ liệu {@code PageResponse<AccountView>}.
     */
    @GetMapping
    public PageResponse<AccountView> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean active, @RequestParam(required = false) Long roleId, @RequestParam(defaultValue="false") boolean departmentHead) {
        return service.accounts(page, size, keyword, active, roleId,departmentHead);
    }
    /**
     * Chức năng: {@code GET /api/admin/accounts/eligible-employees} — Lấy danh sách nhân viên đủ điều kiện được cấp tài khoản.
     * Đầu vào / Annotation: {@code @RequestParam} nhận từ khóa tìm kiếm {@code keyword} và tham số phân trang {@code page}, {@code size}.
     * Xử lý & Kết quả: Gọi {@code service.eligibleEmployees(...)} trả về {@code PageResponse<EligibleEmployee>}.
     */
    @GetMapping("/eligible-employees")
    public PageResponse<EligibleEmployee> eligibleEmployees(@RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.eligibleEmployees(keyword, page, size);
    }
    /**
     * Chức năng: {@code GET /api/admin/accounts/{id}} — Xem thông tin chi tiết của một tài khoản.
     * Đầu vào / Annotation: {@code @PathVariable id} là mã định danh tài khoản cần tra cứu.
     * Xử lý & Kết quả: Gọi {@code service.account(id)} và trả về {@code AccountView}.
     */
    @GetMapping("/{id}")
    public AccountView get(@PathVariable long id) { return service.account(id); }

    /**
     * Chức năng: {@code GET /api/admin/accounts/{id}/contact} — Lấy thông tin liên hệ của tài khoản (không lưu cache trình duyệt/proxy).
     * Đầu vào / Annotation: {@code @PathVariable id} là mã tài khoản.
     * Xử lý & Kết quả: Gọi {@code service.accountContact(id)} và trả về {@code ResponseEntity<AccountContact>} với header {@code Cache-Control: no-store}.
     */
    @GetMapping("/{id}/contact")
    public ResponseEntity<AccountContact> contact(@PathVariable long id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.accountContact(id));
    }

    /**
     * Chức năng: {@code POST /api/admin/accounts} — Tạo mới tài khoản đăng nhập cho nhân viên.
     * Đầu vào / Annotation: {@code @AuthenticationPrincipal actor} lấy thông tin quản trị viên thao tác; {@code @Valid @RequestBody request} kiểm tra hợp lệ dữ liệu tạo tài khoản.
     * Xử lý & Kết quả: Gọi {@code service.createAccount(actor, request)}, trả về {@code 201 Created} kèm header {@code Location} và dữ liệu {@code AccountView}.
     */
    @PostMapping
    public ResponseEntity<AccountView> create(@AuthenticationPrincipal AuthenticatedAccount actor,
            @Valid @RequestBody CreateAccount request) {
        var result = service.createAccount(actor, request);
        return ResponseEntity.created(URI.create("/api/admin/accounts/" + result.accountId())).body(result);
    }
    /**
     * Chức năng: {@code PUT /api/admin/accounts/{id}} — Cập nhật thông tin và vai trò của tài khoản.
     * Đầu vào / Annotation: {@code @AuthenticationPrincipal actor}, {@code @PathVariable id}, {@code @Valid @RequestBody UpdateAccount}.
     * Xử lý & Kết quả: Gọi {@code service.updateAccount(actor, id, request)} và trả về {@code AccountView} sau cập nhật.
     */
    @PutMapping("/{id}")
    public AccountView update(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody UpdateAccount request) { return service.updateAccount(actor, id, request); }

    /**
     * Chức năng: {@code PATCH /api/admin/accounts/{id}/status} — Bật hoặc khóa trạng thái hoạt động của tài khoản.
     * Đầu vào / Annotation: {@code @AuthenticationPrincipal actor}, {@code @PathVariable id}, {@code @Valid @RequestBody ChangeAccountStatus}.
     * Xử lý & Kết quả: Gọi {@code service.changeAccountStatus(actor, id, request)} và trả về {@code AccountView}.
     */
    @PatchMapping("/{id}/status")
    public AccountView status(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody ChangeAccountStatus request) { return service.changeAccountStatus(actor, id, request); }

    /**
     * Chức năng: {@code PATCH /api/admin/accounts/{id}/identity} — Chỉnh sửa thông tin định danh (tên đăng nhập/email) của tài khoản.
     * Đầu vào / Annotation: {@code @AuthenticationPrincipal actor}, {@code @PathVariable id}, {@code @Valid @RequestBody EditAccountIdentity}.
     * Xử lý & Kết quả: Gọi {@code service.editAccountIdentity(actor, id, request)} và trả về {@code AccountView}.
     */
    @PatchMapping("/{id}/identity")
    public AccountView identity(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id,
            @Valid @RequestBody EditAccountIdentity request) { return service.editAccountIdentity(actor, id, request); }

    /**
     * Chức năng: {@code DELETE /api/admin/accounts/{id}} — Xóa tài khoản khỏi hệ thống.
     * Đầu vào / Annotation: {@code @AuthenticationPrincipal actor} và {@code @PathVariable id} của tài khoản cần xóa.
     * Xử lý & Kết quả: Gọi {@code service.deleteAccount(actor, id)} và trả về HTTP {@code 204 No Content}.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id) {
        service.deleteAccount(actor, id);
        return ResponseEntity.noContent().build();
    }
}
