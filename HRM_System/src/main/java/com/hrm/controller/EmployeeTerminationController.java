package com.hrm.controller;

import java.security.Principal;

import com.hrm.service.DepartmentHeadAccessService;
import com.hrm.service.EmployeeTerminationAuditService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Controller xử lý nghiệp vụ chấm dứt hợp đồng / cho nhân viên nghỉ việc (đường dẫn gốc: /employees).
 * @RestController đánh dấu REST API trả về phản hồi HTTP; @RequestMapping định tuyến nhóm endpoint nhân sự.
 */
@RestController
@RequestMapping("/employees")
public class EmployeeTerminationController {
    @org.springframework.beans.factory.annotation.Autowired private com.hrm.service.EmployeeRequestService requests;

    private final EmployeeTerminationAuditService terminationAudit;
    private final DepartmentHeadAccessService accessService;

    /**
     * Khởi tạo controller với service xử lý audit nghỉ việc và service kiểm tra quyền quản lý.
     */
    public EmployeeTerminationController(
            EmployeeTerminationAuditService terminationAudit,
            DepartmentHeadAccessService accessService) {

        this.terminationAudit = terminationAudit;
        this.accessService = accessService;
    }

    /**
     * Chức năng: POST /employees/{id}/terminate - Cho nhân viên nghỉ việc theo API cũ (trả về 204 No Content).
     * Đầu vào: @PathVariable id (mã nhân viên), Principal (tài khoản thực hiện).
     * Xử lý & Kết quả: Kiểm tra quyền quản lý qua accessService.requireManager rồi gọi terminationAudit.terminate.
     */
    /** Retained for old clients; new UI submits an explicit decision to termination-decisions. */
    @Deprecated @PostMapping("/{id}/terminate") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void terminateEmployee(@PathVariable Long id,Principal principal){terminationAudit.terminate(id,accessService.requireManager(principal));}
    /**
     * Chức năng: POST /employees/{id}/termination-decisions - Tạo quyết định cho nghỉ việc chính thức (204 No Content).
     * Đầu vào: @PathVariable id (mã nhân viên), @Valid @RequestBody DirectTerminationRequest (lý do, ngày nghỉ), Principal.
     * Xử lý & Kết quả: Xác thực quyền quản lý qua accessService.requireManager và gọi requests.directTermination để xử lý.
     */
    @PostMapping("/{id}/termination-decisions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void terminateEmployee(
            @PathVariable Long id,
            @jakarta.validation.Valid @RequestBody com.hrm.dto.DirectTerminationRequest request,
            Principal principal) {

        accessService.requireManager(principal);

        requests.directTermination(id,request,principal);
    }
}