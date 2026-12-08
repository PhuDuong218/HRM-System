package com.hrm.controller;
import java.security.Principal;import java.util.Map;import com.hrm.service.*;import org.springframework.web.bind.annotation.*;
/**
 * Controller cung cấp các tùy chọn và chính sách nghỉ phép cho nhân viên hiện tại tại đường dẫn gốc {@code /api/me/leave-options}.
 * Dùng {@code @RestController} và {@code @RequestMapping("/api/me/leave-options")} để trả về thông tin chính sách nghỉ phép (bao gồm chế độ thai sản).
 */
@RestController @RequestMapping("/api/me/leave-options") public class MyLeaveController {
 private final PersonnelAccessService access;private final MaternityLeavePolicy policy;
 /**
  * Khởi tạo controller và tiêm {@code PersonnelAccessService}, {@code MaternityLeavePolicy}.
  */
 public MyLeaveController(PersonnelAccessService access,MaternityLeavePolicy policy){this.access=access;this.policy=policy;}
 /**
  * Chức năng: Lấy các tùy chọn loại nghỉ phép và chính sách áp dụng riêng cho nhân viên đang đăng nhập (GET {@code /api/me/leave-options}).
  * Đầu vào: {@code Principal principal} xác định tài khoản người dùng hiện tại.
  * Xử lý & Kết quả: Lấy {@code employeeId} từ {@code access.actor(principal)} rồi gọi {@code policy.options(...)}, trả về {@code Map<String, Object>}.
  */
 @GetMapping public Map<String,Object> options(Principal principal){return policy.options(access.actor(principal).employeeId());}
}
