package com.hrm.controller;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import com.hrm.dto.*;
import com.hrm.service.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Controller quản lý quỹ phép (leave entitlement) của nhân viên (đường dẫn gốc: /leave-entitlements).
 * @RestController đánh dấu REST API trả JSON; @RequestMapping định tuyến nhóm endpoint quỹ phép.
 */
@RestController
@RequestMapping("/leave-entitlements")
public class LeaveEntitlementController {
    @org.springframework.beans.factory.annotation.Autowired private PersonnelScopeService scope;
    private final LeaveEntitlementService service;
    private final PersonnelAccessService access;
    private final PersonnelCatalogService writes;
    /**
     * Khởi tạo controller với service nghiệp vụ quỹ phép, kiểm tra quyền truy cập và ghi nhận audit khi thay đổi dữ liệu.
     */
    public LeaveEntitlementController(LeaveEntitlementService service,PersonnelAccessService access,PersonnelCatalogService writes){this.service=service;this.access=access;this.writes=writes;}
    /**
     * Chức năng: GET /leave-entitlements - Tra cứu phân trang danh sách quỹ phép theo nhân viên, loại nghỉ và khoảng thời gian.
     * Đầu vào: @RequestParam employeeId, leaveTypeId, fromDate, toDate (@DateTimeFormat ISO DATE), page, size và Principal p.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý qua access.manager(p) rồi gọi service.getAllEntitlements trả về Page<LeaveEntitlementDTO>.
     */
    @GetMapping public Page<LeaveEntitlementDTO> getAllEntitlements(@RequestParam(required=false) Long employeeId,@RequestParam(required=false) Long leaveTypeId,
        @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
        @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,Principal p){access.manager(p);return service.getAllEntitlements(employeeId,leaveTypeId,fromDate,toDate,page,size);}
    /**
     * Chức năng: GET /leave-entitlements/employee/{employeeId} - Lấy danh sách quỹ phép của một nhân viên cụ thể.
     * Đầu vào: @PathVariable employeeId, Principal p.
     * Xử lý & Kết quả: Kiểm tra quyền chính chủ/quản lý (access.ownerOrManager) và phạm vi phòng ban (scope.employee), trả về List<LeaveEntitlementDTO>.
     */
    @GetMapping("/employee/{employeeId}") public List<LeaveEntitlementDTO> getByEmployeeId(@PathVariable Long employeeId,Principal p){access.ownerOrManager(p,employeeId);scope.employee(employeeId,true);return service.getByEmployeeId(employeeId);}
    /**
     * Chức năng: GET /leave-entitlements/{id} - Xem chi tiết một bản ghi quỹ phép theo mã id.
     * Đầu vào: @PathVariable id, Principal p.
     * Xử lý & Kết quả: Xác thực tài khoản, lấy bản ghi rồi kiểm tra quyền sở hữu/quản lý và phạm vi nhân viên trước khi trả về DTO.
     */
    @GetMapping("/{id}") public LeaveEntitlementDTO getById(@PathVariable Long id,Principal p){access.actor(p);var result=service.getById(id);access.ownerOrManager(p,result.employeeId());scope.employee(result.employeeId(),true);return result;}
    /**
     * Chức năng: POST /leave-entitlements - Cấp mới một bản ghi quỹ phép cho nhân viên (trả về 201 Created).
     * Đầu vào: @Valid @RequestBody LeaveEntitlementRequestDTO request, Principal p.
     * Xử lý & Kết quả: Gọi writes.write thực thi service.addLeaveEntitlement kèm ghi nhật ký audit LEAVE_ENTITLEMENT_CREATE.
     */
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public LeaveEntitlementDTO addLeaveEntitlement(@Valid @RequestBody LeaveEntitlementRequestDTO request,Principal p){return writes.write(p,"leave_entitlements",null,"LEAVE_ENTITLEMENT_CREATE",()->service.addLeaveEntitlement(request),dto->dto.entitlementId(),request.getReason());}
    /**
     * Chức năng: PUT /leave-entitlements/{id} - Cập nhật thông tin bản ghi quỹ phép theo mã id.
     * Đầu vào: @PathVariable id, @Valid @RequestBody LeaveEntitlementRequestDTO request, Principal p.
     * Xử lý & Kết quả: Gọi writes.write thực thi service.updateLeaveEntitlement kèm ghi nhật ký audit LEAVE_ENTITLEMENT_UPDATE.
     */
    @PutMapping("/{id}") public LeaveEntitlementDTO updateLeaveEntitlement(@PathVariable Long id,@Valid @RequestBody LeaveEntitlementRequestDTO request,Principal p){return writes.write(p,"leave_entitlements",id,"LEAVE_ENTITLEMENT_UPDATE",()->service.updateLeaveEntitlement(id,request),dto->dto.entitlementId(),request.getReason());}
}
