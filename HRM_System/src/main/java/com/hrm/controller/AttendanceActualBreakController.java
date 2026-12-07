package com.hrm.controller;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AttendanceActualBreakService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
/**
 * Controller REST quản lý thời gian nghỉ giải lao thực tế trong không gian làm việc chấm công.
 * Đường dẫn API gốc: {@code /api/attendance-workspace}. {@code @RestController} trả về JSON, {@code @RequestMapping} đặt tiền tố URL gốc.
 */
@RestController
@RequestMapping("/api/attendance-workspace")
public class AttendanceActualBreakController {
 private final AttendanceActualBreakService service;
 /**
  * Khởi tạo controller với {@code AttendanceActualBreakService} để xử lý dữ liệu nghỉ giải lao thực tế.
  */
 public AttendanceActualBreakController(AttendanceActualBreakService service){this.service=service;}
 /**
  * Chức năng: {@code GET /api/attendance-workspace/schedules/{id}/actual-breaks} — Lấy chi tiết các khoảng nghỉ giải lao thực tế theo lịch làm việc.
  * Đầu vào / Annotation: {@code @AuthenticationPrincipal actor} là tài khoản đang đăng nhập; {@code @PathVariable id} là mã lịch làm việc; {@code @RequestParam mine} (mặc định {@code false}) xác định chế độ xem của cá nhân.
  * Xử lý & Kết quả: Gọi {@code service.detail(actor, mine, id)} và trả về dữ liệu chi tiết.
  */
 @GetMapping("/schedules/{id}/actual-breaks")
 public Object get(@AuthenticationPrincipal AuthenticatedAccount actor,@PathVariable long id,@RequestParam(defaultValue="false") boolean mine){return service.detail(actor,mine,id);}
 /**
  * Chức năng: {@code POST /api/attendance-workspace/records/{id}/actual-breaks} — Lưu thời gian nghỉ giải lao thực tế cho một bản ghi chấm công.
  * Đầu vào / Annotation: {@code @AuthenticationPrincipal actor} là người thao tác; {@code @PathVariable id} là mã bản ghi chấm công; {@code @RequestBody body} chứa dữ liệu khoảng nghỉ cần lưu.
  * Xử lý & Kết quả: Gọi {@code service.save(actor, id, body)} và trả về kết quả đã cập nhật.
  */
 @PostMapping("/records/{id}/actual-breaks")
 public Object save(@AuthenticationPrincipal AuthenticatedAccount actor,@PathVariable long id,@RequestBody AttendanceActualBreakService.Save body){return service.save(actor,id,body);}
}
