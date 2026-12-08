package com.hrm.controller;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OvertimeCalendarService;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
/**
 * Controller cung cấp lịch làm thêm giờ (OT) và thao tác chấm công theo ca tăng ca tại đường dẫn gốc {@code /api/overtime/workspace/calendar}.
 * Dùng {@code @RestController} và {@code @RequestMapping("/api/overtime/workspace/calendar")} để phục vụ màn hình lịch OT trong workspace.
 */
@RestController
@RequestMapping("/api/overtime/workspace/calendar")
public class OvertimeCalendarController {
 private final OvertimeCalendarService service;
 /**
  * Khởi tạo controller và tiêm {@code OvertimeCalendarService}.
  */
 public OvertimeCalendarController(OvertimeCalendarService service){this.service=service;}
 /**
  * Chức năng: Lấy dữ liệu lịch làm thêm giờ theo khoảng thời gian, lọc theo cá nhân, nhân viên hoặc phòng ban (GET {@code /api/overtime/workspace/calendar}).
  * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount actor}, {@code @RequestParam} {@code mine} (mặc định {@code true}), {@code from}, {@code to}, {@code employeeId}, {@code departmentId} và {@code page}.
  * Xử lý & Kết quả: Gọi {@code service.calendar(actor, mine, from, to, employeeId, departmentId, page)} và trả về dữ liệu lịch OT.
  */
 @GetMapping public Object calendar(@AuthenticationPrincipal AuthenticatedAccount actor,@RequestParam(defaultValue="true") boolean mine,@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(required=false) Long employeeId,@RequestParam(required=false) Long departmentId,@RequestParam(defaultValue="0") int page){return service.calendar(actor,mine,from,to,employeeId,departmentId,page);}
 /**
  * Chức năng: Ghi nhận chấm công vào ca ({@code check-in}) hoặc ra ca ({@code check-out}) cho một lịch/đơn OT (POST {@code /api/overtime/workspace/calendar/{id}/{action}}).
  * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount actor}, {@code @PathVariable long id}, {@code @PathVariable String action} (ràng buộc regex chỉ nhận {@code check-in} hoặc {@code check-out}) và {@code @RequestBody OvertimeCalendarService.ClockInput body}.
  * Xử lý & Kết quả: Gọi {@code service.clock(actor, id, action.equals("check-in"), body)} để lưu thời điểm chấm công OT thực tế.
  */
 @PostMapping("/{id}/{action:check-in|check-out}") public Object clock(@AuthenticationPrincipal AuthenticatedAccount actor,@PathVariable long id,@PathVariable String action,@RequestBody OvertimeCalendarService.ClockInput body){return service.clock(actor,id,action.equals("check-in"),body);}
}
