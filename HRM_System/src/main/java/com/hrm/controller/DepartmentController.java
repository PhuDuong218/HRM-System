
package com.hrm.controller;

import java.security.Principal;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.hrm.dto.DepartmentDTO;
import com.hrm.dto.DepartmentRequestDTO;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.CatalogAuditService;
import com.hrm.service.DepartmentHeadAccessService;
import com.hrm.service.DepartmentService;

import jakarta.validation.Valid;

/**
 * Controller quản lý danh mục phòng ban trong hệ thống HRM (xem, tìm kiếm, tạo, sửa, ngừng hoạt động).
 * Đường dẫn API gốc: {@code /departments}.
 * {@code @RestController}: xử lý REST API; {@code @RequestMapping}: gắn tiền tố URL chung;
 * {@code @PreAuthorize} trên từng phương thức yêu cầu vai trò ADMIN/HR và quyền {@code DEPARTMENT_MANAGE}.
 */
@RestController
@RequestMapping("/departments")
public class DepartmentController {

    private final DepartmentService departmentService;
    private final DepartmentHeadAccessService access;
    private final CatalogAuditService catalog;

    /** Khởi tạo controller với service phòng ban, service kiểm tra quyền và service ghi nhận audit danh mục. */
    public DepartmentController(
            DepartmentService departmentService,
            DepartmentHeadAccessService access,
            CatalogAuditService catalog) {
        this.departmentService = departmentService;
        this.access = access;
        this.catalog = catalog;
    }

    // 1. Lay danh sach phong ban
    /**
     * Chức năng: Lấy toàn bộ danh sách phòng ban khi không truyền tham số tìm kiếm/phân trang (GET /departments).
     * Đầu vào: {@code @PreAuthorize} kiểm tra ADMIN/HR + {@code DEPARTMENT_MANAGE}; Principal người thực hiện.
     * Xử lý & Kết quả: Xác thực tài khoản thao tác rồi gọi {@code DepartmentService.getAllDepartment}, trả về danh sách {@code DepartmentDTO}.
     */
    @GetMapping(params = { "!page", "!size", "!keyword", "!active" })
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public List<DepartmentDTO> listDepartments(Principal principal) {
        actorAccountId(principal);
        return departmentService.getAllDepartment();
    }

    // 2. Tim kiem va phan trang
    /**
     * Chức năng: Tìm kiếm và lọc phòng ban có phân trang (GET /departments hoặc GET /departments/search).
     * Đầu vào: {@code @PreAuthorize}; {@code @RequestParam} page (mặc định 0), size (mặc định 10), keyword, active; Principal.
     * Xử lý & Kết quả: Xác thực tài khoản thao tác, gọi {@code DepartmentService.searchDepartments} và trả về {@code Page<DepartmentDTO>}.
     */
    @GetMapping({ "", "/search" })
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public Page<DepartmentDTO> searchDepartments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean active,
            Principal principal) {

        actorAccountId(principal);
        return departmentService.searchDepartments(keyword, active, page, size);
    }

    // 3. Xem chi tiet phong ban
    /**
     * Chức năng: Xem thông tin chi tiết một phòng ban theo mã (GET /departments/{id}).
     * Đầu vào: {@code @PreAuthorize}; {@code @PathVariable} id là mã phòng ban; Principal.
     * Xử lý & Kết quả: Xác thực tài khoản thao tác, gọi {@code DepartmentService.getDepartment} và trả về {@code DepartmentDTO}.
     */
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public DepartmentDTO getDepartmentDetails(
            @PathVariable Long id,
            Principal principal) {

        actorAccountId(principal);
        return departmentService.getDepartment(id);
    }

    // 4. Tao phong ban va ghi audit
    /**
     * Chức năng: Tạo mới phòng ban và lưu nhật ký kiểm toán (POST /departments, mã 201 Created).
     * Đầu vào: {@code @PreAuthorize}; {@code @Valid @RequestBody} requestDTO chứa thông tin phòng ban; Principal.
     * Xử lý & Kết quả: Gọi {@code CatalogAuditService.createDepartment} kèm actorAccountId và trả về {@code DepartmentDTO}.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public DepartmentDTO createDepartment(
            @Valid @RequestBody DepartmentRequestDTO requestDTO,
            Principal principal) {

        return catalog.createDepartment(
                requestDTO,
                actorAccountId(principal));
    }

    // 5. Cap nhat phong ban va ghi audit
    /**
     * Chức năng: Cập nhật thông tin phòng ban theo mã và lưu nhật ký kiểm toán (PUT /departments/{id}).
     * Đầu vào: {@code @PreAuthorize}; {@code @PathVariable} id; {@code @Valid @RequestBody} requestDTO; Principal.
     * Xử lý & Kết quả: Gọi {@code CatalogAuditService.updateDepartment} kèm actorAccountId và trả về {@code DepartmentDTO}.
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public DepartmentDTO replaceDepartment(
            @PathVariable Long id,
            @Valid @RequestBody DepartmentRequestDTO requestDTO,
            Principal principal) {

        return catalog.updateDepartment(
                id,
                requestDTO,
                actorAccountId(principal));
    }

    // 6. Ngung su dung phong ban
    /**
     * Chức năng: Ngừng kích hoạt (xóa mềm) phòng ban theo mã (DELETE /departments/{id}).
     * Đầu vào: {@code @PreAuthorize}; {@code @PathVariable} id là mã phòng ban; Principal.
     * Xử lý & Kết quả: Gọi {@code CatalogAuditService.deactivateDepartment} và trả về chuỗi thông báo tiếng Việt UTF-8.
     */
    @DeleteMapping(value = "/{id}", produces = "text/plain;charset=UTF-8")
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public String deactivateDepartment(
            @PathVariable Long id,
            Principal principal) {

        catalog.deactivateDepartment(
                id,
                actorAccountId(principal));

        return "Đã ngừng sử dụng phòng ban có mã: " + id;
    }

    // 7. Giu cac phuong thuc cu de tuong thich code Nhi

    /**
     * Chức năng: Phương thức nội bộ tương thích ngược để lấy toàn bộ danh sách phòng ban.
     * Đầu vào: {@code @PreAuthorize} yêu cầu ADMIN/HR và quyền {@code DEPARTMENT_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code DepartmentService.getAllDepartment} và trả về danh sách {@code DepartmentDTO}.
     */
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public List<DepartmentDTO> getAllDepartments() {
        return departmentService.getAllDepartment();
    }

    /**
     * Chức năng: Phương thức nội bộ tương thích ngược để lấy chi tiết phòng ban theo mã.
     * Đầu vào: {@code @PreAuthorize}; tham số id là mã phòng ban.
     * Xử lý & Kết quả: Gọi {@code DepartmentService.getDepartment} và trả về {@code DepartmentDTO}.
     */
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public DepartmentDTO getDepartment(Long id) {
        return departmentService.getDepartment(id);
    }

    /**
     * Chức năng: Phương thức nội bộ tương thích ngược để tạo mới phòng ban có ghi audit.
     * Đầu vào: {@code @PreAuthorize}; requestDTO chứa thông tin phòng ban mới.
     * Xử lý & Kết quả: Lấy actorAccountId từ SecurityContext, gọi {@code CatalogAuditService.createDepartment} và trả về {@code DepartmentDTO}.
     */
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public DepartmentDTO addDepartment(
            DepartmentRequestDTO requestDTO) {

        return catalog.createDepartment(
                requestDTO,
                currentActorAccountId());
    }

    /**
     * Chức năng: Phương thức nội bộ tương thích ngược để cập nhật phòng ban có ghi audit.
     * Đầu vào: {@code @PreAuthorize}; id phòng ban và requestDTO chứa thông tin mới.
     * Xử lý & Kết quả: Lấy actorAccountId từ SecurityContext, gọi {@code CatalogAuditService.updateDepartment} và trả về {@code DepartmentDTO}.
     */
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public DepartmentDTO updateDepartment(
            Long id,
            DepartmentRequestDTO requestDTO) {

        return catalog.updateDepartment(
                id,
                requestDTO,
                currentActorAccountId());
    }

    /**
     * Chức năng: Phương thức nội bộ tương thích ngược để ngừng sử dụng phòng ban theo mã.
     * Đầu vào: {@code @PreAuthorize}; id là mã phòng ban.
     * Xử lý & Kết quả: Gọi {@code CatalogAuditService.deactivateDepartment} và trả về chuỗi xác nhận đã ngừng sử dụng.
     */
    @PreAuthorize("hasAnyRole('ADMIN','HR') and hasAuthority('DEPARTMENT_MANAGE')")
    public String deleteDepartment(Long id) {
        catalog.deactivateDepartment(
                id,
                currentActorAccountId());

        return "Đã ngừng sử dụng phòng ban có mã: " + id;
    }

    // 8. Xac dinh tai khoan thuc hien thao tac

    /**
     * Chức năng: Lấy accountId của người dùng đang đăng nhập từ {@code SecurityContextHolder}.
     * Đầu vào: Không có tham số.
     * Xử lý & Kết quả: Chuyển đối tượng Authentication hiện tại sang {@code actorAccountId} để trích xuất ID tài khoản.
     */
    private Long currentActorAccountId() {
        return actorAccountId(
                SecurityContextHolder.getContext().getAuthentication());
    }

    /**
     * Chức năng: Trích xuất mã tài khoản (accountId) từ {@code Principal} hoặc kiểm tra quyền quản lý dự phòng.
     * Đầu vào: principal là thông tin định danh từ Spring Security.
     * Xử lý & Kết quả: Trả về {@code actor.accountId()} nếu đã xác thực bằng {@code AuthenticatedAccount}, ngược lại ủy quyền cho {@code access.requireManager}.
     */
    private Long actorAccountId(Principal principal) {
        // Kiểm tra principal đã xác thực đúng kiểu AuthenticatedAccount để lấy trực tiếp accountId
        if (principal instanceof Authentication authentication
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthenticatedAccount actor) {
            return actor.accountId();
        }

        // Trường hợp principal không phải AuthenticatedAccount thì yêu cầu xác thực quyền quản lý qua service
        return access.requireManager(principal);
    }
}
