package com.hrm.controller;

import com.hrm.dto.OvertimeDTOs.*;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OvertimeWorkspaceService;
import com.hrm.service.OvertimeRequestWorkflowService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Explicit OT workspace API, independent of the legacy all-task switch. */
/**
 * Controller cung cấp API không gian làm việc (Workspace) tập trung cho phân hệ Tăng ca (OT), hoạt động độc lập với cấu hình legacy.
 * Đường dẫn API gốc: /api/overtime/workspace.
 *
 * @RestController đánh dấu controller REST trả về JSON.
 * @RequestMapping("/api/overtime/workspace") định nghĩa đường dẫn gốc cho toàn bộ thao tác OT trên giao diện workspace.
 */
@RestController
@RequestMapping("/api/overtime/workspace")
public class OvertimeWorkspaceController {
    private final OvertimeWorkspaceService service;
    // Tiêm OvertimeWorkspaceService để điều phối toàn bộ nghiệp vụ xem, đăng ký, duyệt và xác nhận OT.
    public OvertimeWorkspaceController(OvertimeWorkspaceService service){this.service=service;}
    /**
     * Chức năng: GET /api/overtime/workspace/context - Lấy ngữ cảnh phân quyền OT của người dùng hiện tại.
     * Đầu vào: @AuthenticationPrincipal xác định tài khoản đang đăng nhập.
     * Xử lý & Kết quả: Gọi service.context(a) trả về vai trò, quyền xem/quản lý/đăng ký OT và thời gian máy chủ hiện tại.
     */
    @GetMapping("/context") public Object context(@AuthenticationPrincipal AuthenticatedAccount a){return service.context(a);}
    /**
     * Chức năng: GET /api/overtime/workspace/departments - Lấy danh sách phòng ban thuộc phạm vi quản lý OT của người dùng.
     * Đầu vào: @AuthenticationPrincipal tài khoản Admin hoặc HR.
     * Xử lý & Kết quả: Gọi service.departments(a) trả về danh sách mã và tên phòng ban được phép tra cứu.
     */
    @GetMapping("/departments") public Object departments(@AuthenticationPrincipal AuthenticatedAccount a){return service.departments(a);}
    /**
     * Chức năng: GET /api/overtime/workspace/pending - Lấy danh sách đơn OT đang chờ xử lý theo loại hàng đợi.
     * Đầu vào: @AuthenticationPrincipal tài khoản quản lý; @RequestParam kind ("approval" chờ duyệt hoặc "actual" chờ xác nhận); page là số trang.
     * Xử lý & Kết quả: Gọi service.pending(a, kind, page) trả về kết quả phân trang các đơn OT cần xử lý.
     */
    @GetMapping("/pending") public Object pending(@AuthenticationPrincipal AuthenticatedAccount a,@RequestParam String kind,@RequestParam(defaultValue="0") int page){return service.pending(a,kind,page);}
    /**
     * Chức năng: GET /api/overtime/workspace/requests hoặc /employees - Tìm kiếm, lọc đơn OT hoặc tổng hợp OT theo từng nhân viên.
     * Đầu vào: @AuthenticationPrincipal người dùng; HttpServletRequest để nhận diện URI; các @RequestParam lọc theo phạm vi cá nhân (mine), khoảng ngày, từ khóa, phòng ban, trạng thái, kết quả thực tế, loại đăng ký, nhân viên và trang.
     * Xử lý & Kết quả: Đóng gói tham số vào Filter rồi gọi service.employees(...) hoặc service.search(...) tùy đường dẫn gọi.
     */
    @GetMapping({"/requests","/employees"}) public Object search(@AuthenticationPrincipal AuthenticatedAccount a,
        jakarta.servlet.http.HttpServletRequest servlet,@RequestParam(defaultValue="false") boolean mine,@RequestParam LocalDate from,@RequestParam LocalDate to,
        @RequestParam(required=false) String q,@RequestParam(required=false) Long departmentId,@RequestParam(required=false) String status,
        @RequestParam(required=false) String actual,@RequestParam(required=false) String registration,@RequestParam(required=false) Long employeeId,@RequestParam(defaultValue="0") int page){
        var f=new OvertimeWorkspaceService.Filter(mine,from,to,q,departmentId,status,actual,registration,employeeId,page);
        // Phân nhánh theo hậu tố URI: trả về bảng tổng hợp theo nhân viên (/employees) hoặc danh sách đơn OT (/requests)
        return servlet.getRequestURI().endsWith("/employees")?service.employees(a,f):service.search(a,f);
    }
    /**
     * Chức năng: GET /api/overtime/workspace/requests/{id} - Xem chi tiết một đơn tăng ca.
     * Đầu vào: @AuthenticationPrincipal người dùng hiện tại; @PathVariable id là mã đơn OT.
     * Xử lý & Kết quả: Gọi service.detail(a, id) trả về thông tin đơn, khoảng nghỉ kế hoạch/thực tế, số liệu theo ngày, ca làm việc và nhật ký xử lý.
     */
    @GetMapping("/requests/{id}") public Object detail(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id){return service.detail(a,id);}
    /**
     * Chức năng: POST /api/overtime/workspace/requests - Đăng ký mới một đơn tăng ca.
     * Đầu vào: @AuthenticationPrincipal nhân viên đăng ký; @Valid @RequestBody body chứa khung giờ, lý do, nội dung công việc và khoảng nghỉ dự kiến.
     * Xử lý & Kết quả: Gọi service.register(a, body) kiểm tra quyền, khóa kỳ công và trả về thông tin đơn OT vừa tạo.
     */
    @PostMapping("/requests") public Object register(@AuthenticationPrincipal AuthenticatedAccount a,@Valid @RequestBody Register body){return service.register(a,body);}
    /**
     * DTO cập nhật đơn OT đang chờ duyệt gồm expectedVersion (khóa lạc quan) và dữ liệu đơn mới (@Valid request).
     */
    public record Edit(String expectedVersion,@Valid Register request){}
    /**
     * Chức năng: PUT /api/overtime/workspace/requests/{id} - Chỉnh sửa đơn tăng ca khi còn trạng thái chờ duyệt.
     * Đầu vào: @AuthenticationPrincipal chủ đơn; @PathVariable id là mã đơn OT; @RequestBody body chứa phiên bản và nội dung sửa đổi.
     * Xử lý & Kết quả: Gọi service.edit(...) kiểm tra xung đột phiên bản và trả về đơn OT sau cập nhật.
     */
    @PutMapping("/requests/{id}") public Object edit(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@RequestBody Edit body){return service.edit(a,id,body.expectedVersion(),body.request());}
    /**
     * Chức năng: POST /api/overtime/workspace/requests/{id}/{action} - Thực hiện hành động nghiệp vụ trên đơn OT (approve, reject, cancel, actual, amend-actual, confirm, reopen).
     * Đầu vào: @AuthenticationPrincipal người thực hiện; @PathVariable id là mã đơn; @PathVariable action giới hạn bằng regex các thao tác hợp lệ; @RequestBody body chứa phiên bản, lý do và giờ thực tế.
     * Xử lý & Kết quả: Gọi service.action(...) để chuyển trạng thái đơn hoặc ghi nhận/điều chỉnh/xác nhận giờ OT thực tế.
     */
    @PostMapping("/requests/{id}/{action:approve|reject|cancel|actual|amend-actual|confirm|reopen}") public Object action(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@PathVariable String action,@RequestBody OvertimeWorkspaceService.Mutation body){return service.action(a,id,action,body);}
    /**
     * DTO gửi yêu cầu quy trình phát sinh trên đơn OT (hủy OT hoặc OT vượt giờ), gồm expectedVersion, reason và windows.
     */
    public record WorkflowSubmission(String expectedVersion,String reason,List<OvertimeRequestWorkflowService.Window> windows){}
    /**
     * Chức năng: POST /api/overtime/workspace/requests/{id}/cancel-request - Gửi yêu cầu hủy đơn OT đã duyệt từ màn hình workspace.
     * Đầu vào: @AuthenticationPrincipal chủ đơn; @PathVariable id là mã đơn OT; @RequestBody body chứa phiên bản và lý do hủy.
     * Xử lý & Kết quả: Gọi service.requestCancellation(...) tạo yêu cầu hủy và trả về Map chứa requestId.
     */
    @PostMapping("/requests/{id}/cancel-request") public Object cancellation(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@RequestBody WorkflowSubmission body){return Map.of("requestId",service.requestCancellation(a,id,body.expectedVersion(),body.reason()));}
    /**
     * Chức năng: POST /api/overtime/workspace/requests/{id}/overflow-request - Gửi yêu cầu công nhận OT vượt khung đã duyệt từ màn hình workspace.
     * Đầu vào: @AuthenticationPrincipal chủ đơn; @PathVariable id là mã đơn OT; @RequestBody body chứa phiên bản, lý do và các khung giờ vượt.
     * Xử lý & Kết quả: Gọi service.requestOverflow(...) tạo yêu cầu OT vượt và trả về Map chứa requestId.
     */
    @PostMapping("/requests/{id}/overflow-request") public Object overflow(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@RequestBody WorkflowSubmission body){return Map.of("requestId",service.requestOverflow(a,id,body.expectedVersion(),body.reason(),body.windows()));}
    /**
     * Chức năng: GET /api/overtime/workspace/inbox - Lấy hộp thư các yêu cầu hủy OT và OT vượt giờ theo bộ lọc.
     * Đầu vào: @AuthenticationPrincipal người dùng; các @RequestParam mine, from, to, type (HUY_OT/OT_VUOT), status và page.
     * Xử lý & Kết quả: Gọi service.inbox(...) trả về PageResponse chứa danh sách yêu cầu quy trình và quyền duyệt tương ứng.
     */
    @GetMapping("/inbox") public Object inbox(@AuthenticationPrincipal AuthenticatedAccount a,@RequestParam(defaultValue="false") boolean mine,
        @RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(required=false) String type,@RequestParam(required=false) String status,@RequestParam(defaultValue="0") int page){return service.inbox(a,mine,from,to,type,status,page);}
    /**
     * DTO xử lý yêu cầu trong hộp thư gồm cờ approve, lý do reason và danh sách khoảng giờ được duyệt accepted.
     */
    public record Decision(boolean approve,String reason,List<OvertimeRequestWorkflowService.DecisionWindow> accepted){}
    /**
     * Chức năng: POST /api/overtime/workspace/inbox/{id}/decision - Phê duyệt hoặc từ chối yêu cầu hủy OT / OT vượt giờ từ hộp thư workspace.
     * Đầu vào: @AuthenticationPrincipal người có thẩm quyền duyệt; @PathVariable id là mã yêu cầu; @RequestBody body chứa quyết định xử lý.
     * Xử lý & Kết quả: Gọi service.decideRequest(...) kiểm tra kỳ công chưa khóa, thực thi quyết định và tính lại giờ công nhận nếu là OT vượt.
     */
    @PostMapping("/inbox/{id}/decision") public void decide(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@RequestBody Decision body){service.decideRequest(a,id,body.approve(),body.reason(),body.accepted());}
}
