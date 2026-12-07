package com.hrm.controller;
import java.time.*;import com.hrm.service.*;import com.hrm.security.AuthenticatedAccount;import org.springframework.web.bind.annotation.*;import org.springframework.security.core.annotation.AuthenticationPrincipal;
/**
 * Controller không gian làm việc dành cho Trưởng phòng (quản lý nhân sự phòng ban, lịch làm việc, duyệt đơn nghỉ phép/nghỉ việc).
 * Đường dẫn API gốc: {@code /api/department-workspace}.
 * {@code @RestController}: trả JSON trực tiếp; {@code @RequestMapping}: khai báo đường dẫn gốc chung.
 */
@RestController @RequestMapping("/api/department-workspace") public class DepartmentWorkspaceController {
 private final DepartmentWorkspaceService service;private final DepartmentReviewService reviews;
 /** Khởi tạo controller với service không gian làm việc phòng ban và service duyệt đơn của trưởng phòng. */
 public DepartmentWorkspaceController(DepartmentWorkspaceService service,DepartmentReviewService reviews){this.service=service;this.reviews=reviews;}
 /**
  * Chức năng: Lấy các tùy chọn bộ lọc (nhân viên, loại đơn, ca làm...) trong phạm vi phòng ban (GET /api/department-workspace/options).
  * Đầu vào: {@code @AuthenticationPrincipal} p là tài khoản trưởng phòng đang đăng nhập.
  * Xử lý & Kết quả: Gọi {@code DepartmentWorkspaceService.options} và trả về dữ liệu tùy chọn.
  */
 @GetMapping("/options") public Object options(@AuthenticationPrincipal AuthenticatedAccount p){return service.options(p);}
 /**
  * Chức năng: Lấy danh sách dữ liệu phân trang theo loại nghiệp vụ trong phòng ban (GET /api/department-workspace/list/{kind}).
  * Đầu vào: {@code @AuthenticationPrincipal} p; {@code @PathVariable} kind; {@code @RequestParam} from, to, q, status, employeeId, page.
  * Xử lý & Kết quả: Gọi {@code DepartmentWorkspaceService.list} và trả về danh sách kết quả theo loại {@code kind}.
  */
 @GetMapping("/list/{kind}") public Object list(@AuthenticationPrincipal AuthenticatedAccount p,@PathVariable String kind,@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(required=false) String q,@RequestParam(required=false) String status,@RequestParam(required=false) Long employeeId,@RequestParam(defaultValue="0") int page){return service.list(p,kind,from,to,q,status,employeeId,page);}
 /**
  * Chức năng: Lấy dữ liệu lịch nghỉ phép của một nhân viên theo khoảng ngày để hiển thị lên lịch (GET /api/department-workspace/calendar-leave).
  * Đầu vào: {@code @AuthenticationPrincipal} principal; {@code @RequestParam} employeeId, from, to.
  * Xử lý & Kết quả: Gọi {@code DepartmentWorkspaceService.calendarLeave} và trả về danh sách ngày nghỉ.
  */
 @GetMapping("/calendar-leave")
 public Object calendarLeave(@AuthenticationPrincipal AuthenticatedAccount principal,
     @RequestParam long employeeId, @RequestParam LocalDate from, @RequestParam LocalDate to) {
  return service.calendarLeave(principal, employeeId, from, to);
 }
 /**
  * Chức năng: Tổng hợp số liệu tóm tắt chấm công/đơn từ của phòng ban hoặc một nhân viên (GET /api/department-workspace/summary).
  * Đầu vào: {@code @AuthenticationPrincipal} p; {@code @RequestParam} from, to, employeeId (tùy chọn).
  * Xử lý & Kết quả: Gọi {@code DepartmentWorkspaceService.summary} và trả về đối tượng thống kê tổng hợp.
  */
 @GetMapping("/summary") public Object summary(@AuthenticationPrincipal AuthenticatedAccount p,@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(required=false) Long employeeId){return service.summary(p,from,to,employeeId);}
 /**
  * Chức năng: Xem thông tin hồ sơ nhân sự của nhân viên thuộc phòng ban quản lý (GET /api/department-workspace/personnel/{id}).
  * Đầu vào: {@code @AuthenticationPrincipal} p; {@code @PathVariable} id là mã nhân viên.
  * Xử lý & Kết quả: Gọi {@code DepartmentWorkspaceService.personnel} và trả về thông tin chi tiết nhân viên.
  */
 @GetMapping("/personnel/{id}") public Object personnel(@AuthenticationPrincipal AuthenticatedAccount p,@PathVariable long id){return service.personnel(p,id);}
 /**
  * Chức năng: Xem chi tiết một bản ghi nghiệp vụ theo loại và mã (GET /api/department-workspace/detail/{kind}/{id}).
  * Đầu vào: {@code @AuthenticationPrincipal} p; {@code @PathVariable} kind (loại đối tượng) và id.
  * Xử lý & Kết quả: Gọi {@code DepartmentWorkspaceService.detail} và trả về dữ liệu chi tiết.
  */
 @GetMapping("/detail/{kind}/{id}") public Object detail(@AuthenticationPrincipal AuthenticatedAccount p,@PathVariable String kind,@PathVariable long id){return service.detail(p,kind,id);}
 /**
  * Chức năng: Chặn truy cập GET tới endpoint duyệt đơn (GET /api/department-workspace/reviews/{kind}/{id}).
  * Đầu vào: {@code @AuthenticationPrincipal} p; {@code @PathVariable} kind, id.
  * Xử lý & Kết quả: Luôn ném ngoại lệ HTTP 403 Forbidden nhắc phạm vi quyền duyệt của trưởng phòng.
  */
 @GetMapping("/reviews/{kind}/{id}") public Object review(@AuthenticationPrincipal AuthenticatedAccount p,@PathVariable String kind,@PathVariable long id){throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,"Trưởng phòng chỉ duyệt đơn nghỉ phép và nghỉ việc.");}
 /**
  * Record chứa dữ liệu quyết định phê duyệt/từ chối hoặc hủy lịch của trưởng phòng.
  * {@code approve}: duyệt (true) hay từ chối (false); {@code reason}: lý do xử lý; {@code expectedVersion}: phiên bản khóa lạc quan chống ghi đè.
  */
 public record Decision(boolean approve,String reason,String expectedVersion){}
 /**
  * Chức năng: Thực hiện duyệt hoặc từ chối đơn nghỉ phép/nghỉ việc thuộc phòng ban (POST /api/department-workspace/reviews/{kind}/{id}).
  * Đầu vào: {@code @AuthenticationPrincipal} p; {@code @PathVariable} kind, id; {@code @RequestBody} body chứa quyết định.
  * Xử lý & Kết quả: Gọi {@code DepartmentReviewService.decide} để xử lý duyệt/từ chối đơn và kiểm tra phiên bản đồng thời.
  */
 @PostMapping("/reviews/{kind}/{id}") public void decide(@AuthenticationPrincipal AuthenticatedAccount p,@PathVariable String kind,@PathVariable long id,@RequestBody Decision body){reviews.decide(p,kind,id,body.approve(),body.reason(),body.expectedVersion());}
 /**
  * Chức năng: Hủy lịch làm việc của nhân viên trong phòng ban kèm lý do (POST /api/department-workspace/schedules/{id}/cancel).
  * Đầu vào: {@code @AuthenticationPrincipal} p; {@code @PathVariable} id là mã lịch; {@code @RequestBody} body chứa lý do hủy.
  * Xử lý & Kết quả: Gọi {@code DepartmentWorkspaceService.cancel} và trả về kết quả lịch sau khi hủy.
  */
 @PostMapping("/schedules/{id}/cancel") public Object cancel(@AuthenticationPrincipal AuthenticatedAccount p,@PathVariable long id,@RequestBody Decision body){return service.cancel(p,id,body.reason());}
 /**
  * Chức năng: Tạo mới lịch làm việc cho nhân viên trong phòng ban (POST /api/department-workspace/schedules).
  * Đầu vào: {@code @AuthenticationPrincipal} p; {@code @RequestBody} body là dữ liệu phân ca từ {@code ScheduleWorkspaceService.SaveInput}.
  * Xử lý & Kết quả: Gọi {@code DepartmentWorkspaceService.save} với id null và trả về lịch vừa tạo.
  */
 @PostMapping("/schedules") public Object create(@AuthenticationPrincipal AuthenticatedAccount p,@RequestBody ScheduleWorkspaceService.SaveInput body){return service.save(p,null,body);}
 /**
  * Chức năng: Cập nhật lịch làm việc đã có của nhân viên trong phòng ban (PUT /api/department-workspace/schedules/{id}).
  * Đầu vào: {@code @AuthenticationPrincipal} p; {@code @PathVariable} id; {@code @RequestBody} body chứa thông tin cập nhật.
  * Xử lý & Kết quả: Gọi {@code DepartmentWorkspaceService.save} với mã lịch {@code id} và trả về lịch sau cập nhật.
  */
 @PutMapping("/schedules/{id}") public Object update(@AuthenticationPrincipal AuthenticatedAccount p,@PathVariable long id,@RequestBody ScheduleWorkspaceService.SaveInput body){return service.save(p,id,body);}
}
