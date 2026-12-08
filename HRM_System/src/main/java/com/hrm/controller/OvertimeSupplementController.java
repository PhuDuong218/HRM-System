package com.hrm.controller;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OvertimeSupplementService;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
/**
 * Controller quản lý quy trình bổ sung giờ công tăng ca (OT) còn thiếu cho nhân viên sau khi ca OT đã duyệt kết thúc.
 * Đường dẫn API gốc: /api/overtime/workspace/supplements.
 *
 * @RestController đánh dấu lớp xử lý REST API trả về JSON.
 * @RequestMapping("/api/overtime/workspace/supplements") khai báo đường dẫn gốc cho các endpoint bổ sung công OT.
 */
@RestController
@RequestMapping("/api/overtime/workspace/supplements")
public class OvertimeSupplementController {
 private final OvertimeSupplementService service;
 // Tiêm OvertimeSupplementService để xử lý danh sách đủ điều kiện, gửi yêu cầu và phê duyệt bổ sung OT.
 public OvertimeSupplementController(OvertimeSupplementService service){this.service=service;}
 /**
  * Chức năng: GET /api/overtime/workspace/supplements/candidates - Lấy danh sách đơn OT đã duyệt của bản thân có thể gửi yêu cầu bổ sung giờ công.
  * Đầu vào: @AuthenticationPrincipal xác định nhân viên hiện tại; @RequestParam from/to là khoảng ngày lọc; page là số trang (mặc định 0).
  * Xử lý & Kết quả: Gọi service.candidates(...) để đánh giá điều kiện hợp lệ, hạn chót nộp bổ sung và trả về trang dữ liệu Candidate.
  */
 @GetMapping("/candidates") public Object candidates(@AuthenticationPrincipal AuthenticatedAccount p,@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(defaultValue="0") int page){return service.candidates(p,from,to,page);}
 /**
  * Chức năng: GET /api/overtime/workspace/supplements - Tra cứu danh sách yêu cầu bổ sung công OT theo phạm vi cá nhân hoặc quản lý.
  * Đầu vào: @AuthenticationPrincipal người dùng hiện tại; @RequestParam mine (mặc định true: chỉ xem của mình), from/to và page.
  * Xử lý & Kết quả: Gọi service.list(...) lọc theo quyền và trả về danh sách phân trang các yêu cầu bổ sung OT.
  */
 @GetMapping public Object list(@AuthenticationPrincipal AuthenticatedAccount p,@RequestParam(defaultValue="true") boolean mine,@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(defaultValue="0") int page){return service.list(p,mine,from,to,page);}
 /**
  * Chức năng: POST /api/overtime/workspace/supplements/overtime/{id} - Nhân viên gửi yêu cầu bổ sung giờ vào/ra và khoảng nghỉ thực tế cho đơn OT.
  * Đầu vào: @AuthenticationPrincipal chủ sở hữu đơn OT; @PathVariable id là mã đơn OT; @RequestBody body chứa giờ đề xuất, khoảng nghỉ, phiên bản và lý do.
  * Xử lý & Kết quả: Gọi service.submit(...) để kiểm tra khóa kỳ công, xác thực dữ liệu và lưu yêu cầu, trả về Map chứa requestId vừa tạo.
  */
 @PostMapping("/overtime/{id}") public Object submit(@AuthenticationPrincipal AuthenticatedAccount p,@PathVariable long id,@RequestBody OvertimeSupplementService.Proposal body){return Map.of("requestId",service.submit(p,id,body));}
 /**
  * DTO nhận quyết định phê duyệt hoặc từ chối yêu cầu bổ sung công OT.
  * approve: true nếu chấp nhận, false nếu từ chối; reason: lý do xử lý bắt buộc.
  */
 public record Decision(boolean approve,String reason){}
 /**
  * Chức năng: POST /api/overtime/workspace/supplements/{id}/decision - Người có thẩm quyền duyệt hoặc từ chối yêu cầu bổ sung công OT.
  * Đầu vào: @AuthenticationPrincipal tài khoản người duyệt; @PathVariable id là mã yêu cầu bổ sung; @RequestBody body chứa quyết định và lý do.
  * Xử lý & Kết quả: Gọi service.decide(...) để cập nhật trạng thái yêu cầu và tự động ghi nhận giờ thực tế vào đơn OT nếu được chấp nhận.
  */
 @PostMapping("/{id}/decision") public void decide(@AuthenticationPrincipal AuthenticatedAccount p,@PathVariable long id,@RequestBody Decision body){service.decide(p,id,body.approve(),body.reason());}
}
