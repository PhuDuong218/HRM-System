package com.hrm.controller;
import com.hrm.dto.EmployeeRehireRequest;
import com.hrm.service.*;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
/**
 * Controller xử lý nghiệp vụ tiếp nhận lại nhân viên đã nghỉ việc (rehire).
 * Đường dẫn API gốc: {@code /employees}.
 * {@code @RestController} đánh dấu REST API trả về JSON; {@code @RequestMapping("/employees")} đặt tiền tố đường dẫn chung.
 */
@RestController
@RequestMapping("/employees")
public class EmployeeRehireController {
 private final EmployeeRehireService service; private final DepartmentHeadAccessService access;
 /**
  * Khởi tạo controller với service tiếp nhận lại nhân viên và service kiểm tra quyền quản lý.
  */
 public EmployeeRehireController(EmployeeRehireService service,DepartmentHeadAccessService access){this.service=service;this.access=access;}
 /**
  * Chức năng: Tiếp nhận lại một nhân viên đã nghỉ việc quay trở lại làm việc (POST /employees/{id}/rehire).
  * Đầu vào / Annotation: {@code @PathVariable id} là mã nhân viên, {@code @Valid @RequestBody} nhận {@link EmployeeRehireRequest}, {@link Principal};
  * {@code @PreAuthorize("hasRole('ADMIN') and hasAuthority('EMPLOYEE_MANAGE')")} giới hạn quyền cho ADMIN quản lý nhân sự; {@code @ResponseStatus(HttpStatus.NO_CONTENT)} trả HTTP 204.
  * Xử lý & Kết quả: Lấy ID người thực hiện qua {@code access.requireManager(principal)} và gọi {@code service.rehire(id, request, ...)} để tạo phân công mới, khôi phục trạng thái đang làm và ghi audit.
  */
 @PostMapping("/{id}/rehire")
 @PreAuthorize("hasRole('ADMIN') and hasAuthority('EMPLOYEE_MANAGE')")
 @ResponseStatus(HttpStatus.NO_CONTENT)
 public void rehire(@PathVariable long id,@Valid @RequestBody EmployeeRehireRequest request,Principal principal){service.rehire(id,request,access.requireManager(principal));}
}
