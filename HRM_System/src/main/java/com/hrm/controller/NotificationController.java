package com.hrm.controller;
import com.hrm.service.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.PositiveOrZero;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
/**
 * Controller quản lý hộp thư thông báo (inbox) của người dùng tại đường dẫn gốc {@code /api/notifications}.
 * Dùng {@code @RestController} và {@code @RequestMapping("/api/notifications")} để xem danh sách, đếm chưa đọc, đánh dấu đã đọc và điều hướng tới đối tượng liên quan.
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
 private final NotificationService service;
 /**
  * Khởi tạo controller và tiêm {@code NotificationService}.
  */
 public NotificationController(NotificationService service){this.service=service;}
 /**
  * Chức năng: Lấy danh sách thông báo của người dùng hiện tại theo trạng thái đọc và phân trang (GET {@code /api/notifications}).
  * Đầu vào: {@code @RequestParam} {@code read} (tùy chọn), {@code page}, {@code size}, {@code snapshotId} (mốc dữ liệu tùy chọn) và {@code Principal p}.
  * Xử lý & Kết quả: Gọi {@code service.list(read, page, size, snapshotId, p)}, trả về {@code NotificationService.Inbox}.
  */
 @GetMapping public NotificationService.Inbox list(@RequestParam(required=false) Boolean read,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,@RequestParam(required=false) Long snapshotId,Principal p){return service.list(read,page,size,snapshotId,p);}
 /**
  * Chức năng: Đếm số lượng thông báo chưa đọc của người dùng hiện tại (GET {@code /api/notifications/unread-count}).
  * Đầu vào: {@code Principal p}.
  * Xử lý & Kết quả: Gọi {@code service.unread(p)}, trả về {@code Map<String, Long>} chứa số thông báo chưa đọc.
  */
 @GetMapping("/unread-count") public Map<String,Long> count(Principal p){return service.unread(p);}
 /**
  * Chức năng: Đánh dấu một thông báo cụ thể là đã đọc (PUT {@code /api/notifications/{id}/read}).
  * Đầu vào: {@code @PathVariable long id} và {@code Principal p}.
  * Xử lý & Kết quả: Gọi {@code service.read(id, p)} để cập nhật trạng thái đã đọc trong hệ thống.
  */
 @PutMapping("/{id}/read") public void read(@PathVariable long id,Principal p){service.read(id,p);}
 /**
  * Record DTO nhận dữ liệu đầu vào cho thao tác đánh dấu đã đọc hàng loạt; trường {@code throughId} có {@code @PositiveOrZero} đại diện cho ID thông báo mốc mới nhất cần đánh dấu.
  */
 public record ReadAll(@PositiveOrZero long throughId){}
 /**
  * Chức năng: Đánh dấu toàn bộ thông báo từ mốc {@code throughId} trở về trước là đã đọc (PUT {@code /api/notifications/read-all}).
  * Đầu vào: {@code @Valid @RequestBody ReadAll body} và {@code Principal p}.
  * Xử lý & Kết quả: Gọi {@code service.readAll(body.throughId(), p)} để cập nhật hàng loạt.
  */
 @PutMapping("/read-all") public void all(@Valid @RequestBody ReadAll body,Principal p){service.readAll(body.throughId(),p);}
 /**
  * Chức năng: Lấy thông tin đối tượng/đường dẫn đích của một thông báo để điều hướng trên giao diện (GET {@code /api/notifications/{id}/target}).
  * Đầu vào: {@code @PathVariable long id} và {@code Principal p}.
  * Xử lý & Kết quả: Gọi {@code service.target(id, p)}, trả về {@code Map<String, Object>} mô tả đích điều hướng.
  */
 @GetMapping("/{id}/target") public Map<String,Object> target(@PathVariable long id,Principal p){return service.target(id,p);}
}
