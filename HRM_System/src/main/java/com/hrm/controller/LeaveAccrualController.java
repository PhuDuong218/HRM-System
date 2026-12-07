package com.hrm.controller;
import java.security.Principal;
import java.util.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import com.hrm.service.LeaveAccrualService;
/**
 * Controller cấu hình chính sách và chạy cấp phép tự động theo kỳ (/employee-requests/leave-accrual).
 * @RestController đánh dấu REST API trả JSON; @RequestMapping khai báo đường dẫn gốc của module cấp phép.
 */
@RestController @RequestMapping("/employee-requests/leave-accrual")
public class LeaveAccrualController {
 /** Khởi tạo controller với LeaveAccrualService xử lý cấu hình và tính toán cấp phép. */
 private final LeaveAccrualService service;public LeaveAccrualController(LeaveAccrualService service){this.service=service;}
 /**
  * Chức năng: GET /employee-requests/leave-accrual/{type} - Xem chính sách cấp phép theo mã loại nghỉ phép.
  * Đầu vào: @PathVariable type (mã loại nghỉ), Principal p (người gọi).
  * Xử lý & Kết quả: Gọi service.get(type, p) kiểm tra quyền quản lý và trả về thông tin cấu hình.
  */
 @GetMapping("/{type}") public Map<String,Object> get(@PathVariable long type,Principal p){return service.get(type,p);}
 /**
  * Chức năng: PUT /employee-requests/leave-accrual/{type} - Lưu hoặc cập nhật chính sách cấp phép cho loại nghỉ phép.
  * Đầu vào: @PathVariable type, @Valid @RequestBody LeaveAccrualService.Policy (số ngày/năm, giờ/ngày, thâm niên, phòng ban), Principal p.
  * Xử lý & Kết quả: Gọi service.save(type, body, p) để kiểm tra quyền ADMIN, lưu cấu hình, ghi audit và trả về Policy.
  */
 @PutMapping("/{type}") public LeaveAccrualService.Policy save(@PathVariable long type,@Valid @RequestBody LeaveAccrualService.Policy body,Principal p){return service.save(type,body,p);}
 /**
  * Chức năng: POST /employee-requests/leave-accrual/{type}/generate - Chạy cấp quỹ phép hàng loạt cho nhân viên đủ điều kiện trong kỳ.
  * Đầu vào: @PathVariable type, @Valid @RequestBody LeaveAccrualService.Run (ngày bắt đầu/kết thúc kỳ, lý do, phòng ban), Principal p.
  * Xử lý & Kết quả: Gọi service.generate(type, body, p) để tính phép theo tỷ lệ ngày và trả về kết quả từng nhân viên.
  */
 @PostMapping("/{type}/generate") public List<Map<String,Object>> generate(@PathVariable long type,@Valid @RequestBody LeaveAccrualService.Run body,Principal p){return service.generate(type,body,p);}
}
