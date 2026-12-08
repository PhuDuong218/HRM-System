
package com.hrm.controller;

import java.security.Principal;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

import com.hrm.dto.PositionDTO;
import com.hrm.dto.PositionRequestDTO;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.CatalogAuditService;
import com.hrm.service.DepartmentHeadAccessService;
import com.hrm.service.PositionService;

import jakarta.validation.Valid;

/**
 * Controller REST quản lý danh mục chức vụ (Position) trong hệ thống HRM.
 * Ánh xạ đường dẫn gốc {@code /positions}; {@code @RestController} phục vụ các API xem, tìm kiếm, tạo, cập nhật và vô hiệu hóa chức vụ.
 */
@RestController
@RequestMapping("/positions")
public class PositionController {

    private final PositionService positionService;
    private final DepartmentHeadAccessService access;
    private final CatalogAuditService catalog;

    /**
     * Khởi tạo controller chức vụ với {@code PositionService}, {@code DepartmentHeadAccessService} và {@code CatalogAuditService} ghi nhận audit danh mục.
     */
    public PositionController(
            PositionService positionService,
            DepartmentHeadAccessService access,
            CatalogAuditService catalog) {

        this.positionService = positionService;
        this.access = access;
        this.catalog = catalog;
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách chức vụ không phân trang ({@code GET /positions} khi không truyền tham số tìm kiếm/phân trang).
     * Đầu vào / Phân quyền: {@code @PreAuthorize} yêu cầu quyền {@code position.view} hoặc {@code POSITION_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code positionService.getAllPositions()} trả về danh sách {@code List<PositionDTO>}.
     */
    // 1. Lay danh sach chuc vu
    @GetMapping(params = {
            "!page", "!size", "!keyword", "!active"
    })
    @PreAuthorize("hasAnyAuthority('position.view','POSITION_MANAGE')")
    public List<PositionDTO> getAllPositions() {
        return positionService.getAllPositions();
    }

    /**
     * Chức năng: Tìm kiếm và phân trang danh mục chức vụ ({@code GET /positions} hoặc {@code GET /positions/search}).
     * Đầu vào / Phân quyền: {@code @RequestParam} ({@code page}, {@code size}, {@code keyword}, {@code active}), {@code Principal} người dùng; {@code @PreAuthorize} yêu cầu quyền {@code position.view} hoặc {@code POSITION_MANAGE}.
     * Xử lý & Kết quả: Kiểm tra tài khoản thực hiện qua {@code actorAccountId(principal)} rồi gọi {@code positionService.searchPositions(...)} trả về {@code Page<PositionDTO>}.
     */
    // 2. Tim kiem va phan trang
    @GetMapping({ "", "/search" })
    @PreAuthorize("hasAnyAuthority('position.view','POSITION_MANAGE')")
    public Page<PositionDTO> searchPositions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean active,
            Principal principal) {

        actorAccountId(principal);

        return positionService.searchPositions(
                keyword, active, page, size);
    }

    /**
     * Chức năng: Xem thông tin chi tiết của một chức vụ theo ID ({@code GET /positions/{id}}).
     * Đầu vào / Phân quyền: {@code @PathVariable id} là mã chức vụ; {@code @PreAuthorize} yêu cầu quyền {@code position.view} hoặc {@code POSITION_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code positionService.getPositionById(id)} trả về {@code PositionDTO}.
     */
    // 3. Xem chi tiet chuc vu
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('position.view','POSITION_MANAGE')")
    public PositionDTO getPositionById(
            @PathVariable Long id) {

        return positionService.getPositionById(id);
    }

    /**
     * Chức năng: Tạo mới một chức vụ và tự động ghi nhật ký audit ({@code POST /positions}, mã trạng thái {@code 201 Created}).
     * Đầu vào / Phân quyền: {@code @Valid @RequestBody requestDTO} để kiểm tra dữ liệu đầu vào; {@code @PreAuthorize} yêu cầu quyền {@code position.create} hoặc {@code POSITION_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code catalog.createPosition(...)} kèm ID tài khoản hiện tại để lưu chức vụ, ghi audit và trả về {@code PositionDTO}.
     */
    // 4. Tao chuc vu va ghi audit
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('position.create','POSITION_MANAGE')")
    public PositionDTO addPosition(
            @Valid @RequestBody PositionRequestDTO requestDTO) {

        return catalog.createPosition(
                requestDTO,
                currentActorAccountId());
    }

    /**
     * Chức năng: Cập nhật thông tin chức vụ theo ID và ghi nhật ký audit ({@code PUT /positions/{id}}).
     * Đầu vào / Phân quyền: {@code @PathVariable id} và {@code @Valid @RequestBody requestDTO}; {@code @PreAuthorize} yêu cầu quyền {@code position.update} hoặc {@code POSITION_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code catalog.updatePosition(...)} kèm ID tài khoản hiện tại để cập nhật, ghi audit và trả về {@code PositionDTO}.
     */
    // 5. Cap nhat chuc vu va ghi audit
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('position.update','POSITION_MANAGE')")
    public PositionDTO updatePosition(
            @PathVariable Long id,
            @Valid @RequestBody PositionRequestDTO requestDTO) {

        return catalog.updatePosition(
                id,
                requestDTO,
                currentActorAccountId());
    }

    /**
     * Chức năng: Vô hiệu hóa (ngừng sử dụng) chức vụ theo ID và ghi audit ({@code DELETE /positions/{id}}).
     * Đầu vào / Phân quyền: {@code @PathVariable id} là mã chức vụ; {@code @PreAuthorize} yêu cầu quyền {@code position.delete} hoặc {@code POSITION_MANAGE}.
     * Xử lý & Kết quả: Gọi {@code catalog.deactivatePosition(...)} kèm ID tài khoản hiện tại và trả về thông báo văn bản UTF-8.
     */
    // 6. Vo hieu hoa chuc vu va ghi audit
    @DeleteMapping(value = "/{id}", produces = "text/plain;charset=UTF-8")
    @PreAuthorize("hasAnyAuthority('position.delete','POSITION_MANAGE')")
    public ResponseEntity<String> deletePosition(
            @PathVariable Long id) {

        catalog.deactivatePosition(
                id,
                currentActorAccountId());

        return ResponseEntity.ok(
                "Đã vô hiệu hóa chức vụ thành công!");
    }

    /**
     * Chức năng: Lấy ID tài khoản đang đăng nhập từ {@code SecurityContextHolder}.
     * Xử lý & Kết quả: Truyền {@code Authentication} hiện tại vào {@code actorAccountId(...)} để trích xuất ID tài khoản.
     */
    // 7. Xac dinh tai khoan thuc hien thao tac
    private Long currentActorAccountId() {
        return actorAccountId(
                SecurityContextHolder
                        .getContext()
                        .getAuthentication());
    }

    /**
     * Chức năng: Xác định ID tài khoản thực hiện thao tác từ đối tượng {@code Principal}.
     * Đầu vào: {@code principal} đại diện phiên đăng nhập hiện tại.
     * Xử lý & Kết quả: Lấy trực tiếp {@code accountId()} nếu principal là {@code AuthenticatedAccount} đã xác thực; ngược lại ủy quyền cho {@code access.requireManager(principal)}.
     */
    private Long actorAccountId(Principal principal) {

        // Ưu tiên lấy accountId trực tiếp từ principal đã xác thực đúng kiểu AuthenticatedAccount
        if (principal instanceof Authentication authentication
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthenticatedAccount actor) {

            return actor.accountId();
        }

        return access.requireManager(principal);
    }
}
