package com.hrm.controller;

import java.security.Principal;

import com.hrm.dto.EmployeeDetailDTO;
import com.hrm.service.DepartmentHeadAccessService;
import com.hrm.service.EmployeeService;
import com.hrm.dto.EmployeeContactPatchDTO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.hrm.service.EmployeeContactService;
/**
 * Controller cung cấp hồ sơ chi tiết tổng hợp của nhân viên và cập nhật thông tin liên hệ.
 * Đường dẫn API gốc: {@code /employees}.
 * {@code @RestController} đánh dấu REST API trả JSON; {@code @RequestMapping("/employees")} đặt tiền tố đường dẫn chung.
 */
@RestController
@RequestMapping("/employees")
public class EmployeeDetailController {

    private final EmployeeService employeeService;
    private final DepartmentHeadAccessService accessService;
private final EmployeeContactService contactService;
    /**
     * Khởi tạo controller với service hồ sơ nhân viên, kiểm tra quyền đọc và service cập nhật liên hệ.
     */
    public EmployeeDetailController(
        EmployeeService employeeService,
        DepartmentHeadAccessService accessService,
        EmployeeContactService contactService) {

    this.employeeService = employeeService;
    this.accessService = accessService;
    this.contactService = contactService;
}

    /**
     * Chức năng: Xem hồ sơ chi tiết đầy đủ của một nhân viên (GET /employees/{id}/detail).
     * Đầu vào / Annotation: {@code @PathVariable id} là mã nhân viên, {@link Principal} là người dùng đang đăng nhập.
     * Xử lý & Kết quả: Cho phép nhân viên tự xem hồ sơ của chính mình; các trường hợp khác phải qua {@code accessService.requireReader(principal)}, sau đó gọi {@code employeeService.getEmployeeDetailById(id)}.
     */
    @GetMapping("/{id}/detail")
    public EmployeeDetailDTO getEmployeeDetail(
            @PathVariable Long id,
            Principal principal) {

        // Nếu không phải nhân viên đang tự xem hồ sơ của chính mình thì bắt buộc kiểm tra quyền đọc nhân sự
        var actor=com.hrm.service.PersonnelScopeService.current();
        if(actor==null || !"EMPLOYEE".equals(actor.roleCode()) || !java.util.Objects.equals(actor.employeeId(),id)) accessService.requireReader(principal);

        return employeeService.getEmployeeDetailById(id);
    }

    /**
     * Chức năng: Cập nhật cục bộ thông tin liên hệ của nhân viên (PATCH /employees/{id}/contact).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} kiểm tra dữ liệu {@link EmployeeContactPatchDTO}, {@link Principal}.
     * Xử lý & Kết quả: Gọi {@code contactService.patchContact(id, request, principal)} để kiểm tra quyền và cập nhật thông tin liên hệ, trả về {@link EmployeeDetailDTO}.
     */
    @PatchMapping("/{id}/contact")
public EmployeeDetailDTO patchEmployeeContact(
        @PathVariable Long id,
        @Valid @RequestBody EmployeeContactPatchDTO request,
        Principal principal) {

    return contactService.patchContact(id, request, principal);
}


}
