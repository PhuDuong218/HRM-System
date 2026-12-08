package com.hrm.controller;

import java.security.Principal;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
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

import com.hrm.dto.LeaveTypeDTO;
import com.hrm.dto.LeaveTypeRequestDTO;
import com.hrm.service.PersonnelAccessService;
import com.hrm.service.PersonnelCatalogService;
import com.hrm.service.LeaveTypeService;

import jakarta.validation.Valid;

/**
 * Controller quản lý danh mục loại nghỉ phép (phép năm, nghỉ ốm, thai sản...) tại đường dẫn gốc {@code /leave-types}.
 * Dùng {@code @RestController} và {@code @RequestMapping("/leave-types")} để cung cấp REST API CRUD và tìm kiếm phân trang.
 */
@RestController
@RequestMapping("/leave-types")
public class LeaveTypeController {
    private final LeaveTypeService service;
    private final PersonnelAccessService access;
    private final PersonnelCatalogService writes;

    /**
     * Khởi tạo controller và tiêm các service nghiệp vụ loại nghỉ phép, kiểm tra quyền truy cập và ghi nhận thay đổi danh mục.
     */
    public LeaveTypeController(LeaveTypeService service, PersonnelAccessService access, PersonnelCatalogService writes) {
        this.service = service;
        this.access = access;
        this.writes = writes;
    }

    /**
     * Chức năng: Lấy danh sách tất cả loại nghỉ phép có phân trang (GET {@code /leave-types} khi không truyền {@code keyword} và {@code active}).
     * Đầu vào: {@code @RequestParam} {@code page}, {@code size} (mặc định 0 và 10) và {@code Principal p} để xác định người dùng hiện tại.
     * Xử lý & Kết quả: Kiểm tra quyền qua {@code access.actor(p)} rồi gọi {@code service.getLeaveTypesPage(page, size)}, trả về {@code Page<LeaveTypeDTO>}.
     */
    @GetMapping(params={"!keyword","!active"})
    public Page<LeaveTypeDTO> getAllLeaveTypes(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size, Principal p) {
        access.actor(p);
        return service.getLeaveTypesPage(page, size);
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một loại nghỉ phép theo ID (GET {@code /leave-types/{id}}).
     * Đầu vào: {@code @PathVariable Long id} và {@code Principal p}.
     * Xử lý & Kết quả: Kiểm tra quyền qua {@code access.actor(p)} rồi gọi {@code service.getLeaveTypeById(id)}, trả về {@code LeaveTypeDTO}.
     */
    @GetMapping("/{id}")
    public LeaveTypeDTO getLeaveTypeById(@PathVariable Long id, Principal p) {
        access.actor(p);
        return service.getLeaveTypeById(id);
    }

    /**
     * Chức năng: Tạo mới một loại nghỉ phép (POST {@code /leave-types}), trả về mã trạng thái {@code 201 Created} qua {@code @ResponseStatus}.
     * Đầu vào: {@code @Valid @RequestBody LeaveTypeRequestDTO request} (kiểm tra hợp lệ dữ liệu) và {@code Principal p}.
     * Xử lý & Kết quả: Gọi {@code writes.write} để kiểm tra quyền, ghi log thao tác {@code LEAVE_TYPE_CREATE} và thực thi {@code service.addLeaveType(request)}, trả về {@code LeaveTypeDTO}.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LeaveTypeDTO addLeaveType(@Valid @RequestBody LeaveTypeRequestDTO request, Principal p) {
        return writes.write(p, "leave_types", null, "LEAVE_TYPE_CREATE", () -> service.addLeaveType(request),
                dto -> dto.leaveTypeId());
    }

    /**
     * Chức năng: Cập nhật thông tin loại nghỉ phép theo ID (PUT {@code /leave-types/{id}}).
     * Đầu vào: {@code @PathVariable Long id}, {@code @Valid @RequestBody LeaveTypeRequestDTO request} và {@code Principal p}.
     * Xử lý & Kết quả: Gọi {@code writes.write} ghi log thao tác {@code LEAVE_TYPE_UPDATE} và gọi {@code service.updateLeaveType(id, request)}, trả về {@code LeaveTypeDTO}.
     */
    @PutMapping("/{id}")
    public LeaveTypeDTO updateLeaveType(@PathVariable Long id, @Valid @RequestBody LeaveTypeRequestDTO request,
            Principal p) {
        return writes.write(p, "leave_types", id, "LEAVE_TYPE_UPDATE", () -> service.updateLeaveType(id, request),
                dto -> dto.leaveTypeId());
    }

    /**
     * Chức năng: Xóa/ngừng kích hoạt loại nghỉ phép theo ID (DELETE {@code /leave-types/{id}}), trả về {@code 204 No Content} qua {@code @ResponseStatus}.
     * Đầu vào: {@code @PathVariable Long id} và {@code Principal p}.
     * Xử lý & Kết quả: Gọi {@code writes.write} ghi log thao tác {@code LEAVE_TYPE_DEACTIVATE} và thực thi {@code service.deleteLeaveType(id)}.
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLeaveType(@PathVariable Long id, Principal p) {
        writes.write(p, "leave_types", id, "LEAVE_TYPE_DEACTIVATE", () -> {
            service.deleteLeaveType(id);
            return id;
        }, val -> val);
    }

    /**
     * Chức năng: Tìm kiếm và lọc loại nghỉ phép theo từ khóa hoặc trạng thái hoạt động có phân trang (GET {@code /leave-types}).
     * Đầu vào: {@code @RequestParam} {@code page}, {@code size}, {@code keyword} (tùy chọn), {@code active} (tùy chọn) và {@code Principal p}.
     * Xử lý & Kết quả: Kiểm tra quyền qua {@code access.actor(p)} và gọi {@code service.searchLeaveTypes(keyword, active, page, size)}, trả về {@code Page<LeaveTypeDTO>}.
     */
    @GetMapping
    public Page<LeaveTypeDTO> search(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean active, Principal p) {
        access.actor(p);
        return service.searchLeaveTypes(keyword, active, page, size);
    }
}

