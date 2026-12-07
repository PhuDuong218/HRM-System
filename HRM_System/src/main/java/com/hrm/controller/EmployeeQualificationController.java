package com.hrm.controller;

import java.security.Principal;
import com.hrm.dto.*;
import com.hrm.service.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Controller quản lý bằng cấp, chứng chỉ chuyên môn của nhân viên.
 * Cung cấp các endpoint theo đường dẫn {@code /employees/{employeeId}/qualifications} và {@code /employee-qualifications/{id}}.
 * {@code @RestController} đánh dấu REST API trả về JSON.
 */
@RestController
public class EmployeeQualificationController {
    private final EmployeeQualificationService service;
    private final PersonnelAccessService access;
    private final PersonnelCatalogService writes;
    private final PersonnelScopeService scope;
    /**
     * Khởi tạo controller với các service nghiệp vụ bằng cấp, kiểm soát quyền truy cập, phạm vi HR và ghi audit.
     */
    public EmployeeQualificationController(EmployeeQualificationService service,PersonnelAccessService access,PersonnelCatalogService writes,PersonnelScopeService scope){this.service=service;this.access=access;this.writes=writes;this.scope=scope;}
    /**
     * Chức năng: Lấy danh sách bằng cấp của một nhân viên theo trang (GET /employees/{employeeId}/qualifications).
     * Đầu vào / Annotation: {@code @PathVariable employeeId}, {@code @RequestParam page}, {@code size}, {@link Principal} p.
     * Xử lý & Kết quả: Kiểm tra quyền chính chủ hoặc quản lý qua {@code access.ownerOrManager(p, employeeId)}, kiểm tra phạm vi đọc qua {@code scope.employee(employeeId, true)} và gọi {@code service.getQualificationsPage(...)}.
     */
    @GetMapping("/employees/{employeeId}/qualifications")
    public Page<EmployeeQualificationDTO> getEmployeeQualificationsByEmployeeId(@PathVariable Long employeeId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,Principal p){access.ownerOrManager(p,employeeId);scope.employee(employeeId,true);return service.getQualificationsPage(employeeId,page,size);}
    /**
     * Chức năng: Xem chi tiết một bản ghi bằng cấp theo ID (GET /employee-qualifications/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id} là mã bằng cấp nhân viên, {@link Principal} p.
     * Xử lý & Kết quả: Xác thực người gọi qua {@code access.actor(p)}, truy vấn dữ liệu rồi đối chiếu quyền chính chủ/quản lý và phạm vi HR trước khi trả về {@link EmployeeQualificationDTO}.
     */
    @GetMapping("/employee-qualifications/{id}") public EmployeeQualificationDTO getEmployeeQualificationById(@PathVariable Long id,Principal p){access.actor(p);var result=service.getEmployeeQualificationById(id);access.ownerOrManager(p,result.employeeId());scope.employee(result.employeeId(),true);return result;}
    /**
     * Chức năng: Thêm mới bằng cấp cho nhân viên (POST /employees/{employeeId}/qualifications).
     * Đầu vào / Annotation: {@code @PathVariable employeeId}, {@code @Valid @RequestBody} kiểm tra {@link EmployeeQualificationRequestDTO}, {@link Principal} p; {@code @ResponseStatus(HttpStatus.CREATED)} trả HTTP 201.
     * Xử lý & Kết quả: Bọc thao tác qua {@code writes.qualification(...)} để kiểm tra quyền, phạm vi và ghi nhật ký {@code EMPLOYEE_QUALIFICATION_CREATE} kèm lý do.
     */
    @PostMapping("/employees/{employeeId}/qualifications") @ResponseStatus(HttpStatus.CREATED)
    public EmployeeQualificationDTO addEmployeeQualification(@PathVariable Long employeeId,@Valid @RequestBody EmployeeQualificationRequestDTO request,Principal p){return writes.qualification(p,employeeId,null,"EMPLOYEE_QUALIFICATION_CREATE",()->service.addEmployeeQualification(employeeId,request),dto->dto.employeeQualificationId(),request.getReason());}
    /**
     * Chức năng: Cập nhật thông tin bằng cấp theo ID (PUT /employee-qualifications/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} kiểm tra {@link EmployeeQualificationRequestDTO}, {@link Principal} p.
     * Xử lý & Kết quả: Thực thi qua {@code writes.qualification(...)} để kiểm tra quyền, ghi audit {@code EMPLOYEE_QUALIFICATION_UPDATE} và trả về {@link EmployeeQualificationDTO}.
     */
    @PutMapping("/employee-qualifications/{id}") public EmployeeQualificationDTO updateEmployeeQualification(@PathVariable Long id,@Valid @RequestBody EmployeeQualificationRequestDTO request,Principal p){return writes.qualification(p,null,id,"EMPLOYEE_QUALIFICATION_UPDATE",()->service.updateEmployeeQualification(id,request),dto->dto.employeeQualificationId(),request.getReason());}
    /**
     * Chức năng: Xóa một bằng cấp của nhân viên theo ID (DELETE /employee-qualifications/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@link Principal} p; {@code @ResponseStatus(HttpStatus.NO_CONTENT)} trả về HTTP 204.
     * Xử lý & Kết quả: Ủy quyền cho {@code writes.qualification(...)} kiểm tra phạm vi, xóa qua {@code service.deleteEmployeeQualification(id)} và ghi audit {@code EMPLOYEE_QUALIFICATION_DELETE}.
     */
    @DeleteMapping("/employee-qualifications/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEmployeeQualification(@PathVariable Long id,Principal p){writes.qualification(p,null,id,"EMPLOYEE_QUALIFICATION_DELETE",()->{service.deleteEmployeeQualification(id);return id;},val->val);}
    /**
     * Chức năng: Đánh dấu một bằng cấp làm bằng cấp chính của nhân viên (PUT /employee-qualifications/{id}/primary).
     * Đầu vào / Annotation: {@code @PathVariable id} là mã bằng cấp, {@link Principal} p.
     * Xử lý & Kết quả: Thực thi qua {@code writes.qualification(...)} để cập nhật bằng cấp chính, ghi audit {@code EMPLOYEE_QUALIFICATION_PRIMARY} và trả về {@link EmployeeQualificationDTO}.
     */
    @PutMapping("/employee-qualifications/{id}/primary") public EmployeeQualificationDTO setPrimaryEmployeeQualification(@PathVariable Long id,Principal p){return writes.qualification(p,null,id,"EMPLOYEE_QUALIFICATION_PRIMARY",()->service.setPrimaryEmployeeQualification(id),dto->dto.employeeQualificationId());}
}
