package com.hrm.controller;
import java.security.Principal;import java.util.Map;
import com.hrm.service.LeaveQuotaWorkspaceService;
import org.springframework.web.bind.annotation.*;
/**
 * Controller phục vụ không gian làm việc quản lý quỹ phép (/api/leave-workspace): tìm kiếm, xem chi tiết và điều chỉnh giờ phép.
 * @RestController đánh dấu REST API trả JSON; @RequestMapping("/api/leave-workspace") khai báo đường dẫn gốc.
 */
@RestController @RequestMapping("/api/leave-workspace")
public class LeaveQuotaWorkspaceController {
 /** Khởi tạo controller với LeaveQuotaWorkspaceService xử lý tra cứu và điều chỉnh quỹ phép. */
 private final LeaveQuotaWorkspaceService service;public LeaveQuotaWorkspaceController(LeaveQuotaWorkspaceService service){this.service=service;}
 /**
  * Chức năng: GET /api/leave-workspace - Tìm kiếm phân trang quỹ phép kèm thống kê tổng hợp theo năm và bộ lọc.
  * Đầu vào: Principal p, @RequestParam year (bắt buộc), departmentId, employeeId, leaveTypeId, q (từ khóa), page.
  * Xử lý & Kết quả: Gọi service.search để lọc theo phạm vi quản lý và trả về danh sách quỹ phép cùng thống kê.
  */
 @GetMapping public Map<String,Object> search(Principal p,@RequestParam int year,@RequestParam(required=false) Long departmentId,@RequestParam(required=false) Long employeeId,@RequestParam(required=false) Long leaveTypeId,@RequestParam(required=false) String q,@RequestParam(defaultValue="0") int page){return service.search(p,year,departmentId,employeeId,leaveTypeId,q,page);}
 /**
  * Chức năng: GET /api/leave-workspace/options - Lấy danh mục nhân viên, phòng ban và loại nghỉ phép dùng cho bộ lọc giao diện.
  * Đầu vào: Principal p.
  * Xử lý & Kết quả: Gọi service.options(p) để trả về các tùy chọn đã lọc theo phạm vi phòng ban của người quản lý.
  */
 @GetMapping("/options") public Map<String,Object> options(Principal p){return service.options(p);}
 /**
  * Chức năng: GET /api/leave-workspace/{id} - Xem chi tiết một quỹ phép kèm lịch sử kiểm toán và các đơn nghỉ đã trừ quỹ.
  * Đầu vào: Principal p, @PathVariable id (mã quỹ phép).
  * Xử lý & Kết quả: Gọi service.detail(p, id) kiểm tra quyền và trả về thông tin chi tiết.
  */
 @GetMapping("/{id}") public Map<String,Object> detail(Principal p,@PathVariable long id){return service.detail(p,id);}
 /**
  * Chức năng: POST /api/leave-workspace/{id}/adjust - Điều chỉnh tăng hoặc giảm số giờ của một quỹ phép.
  * Đầu vào: Principal p, @PathVariable id, @RequestBody LeaveQuotaWorkspaceService.Adjust (số giờ thay đổi, version, lý do).
  * Xử lý & Kết quả: Gọi service.adjust(p, id, input) để kiểm tra khóa lạc quan, cập nhật quỹ phép và ghi audit log.
  */
 @PostMapping("/{id}/adjust") public Map<String,Object> adjust(Principal p,@PathVariable long id,@RequestBody LeaveQuotaWorkspaceService.Adjust input){return service.adjust(p,id,input);}
}
