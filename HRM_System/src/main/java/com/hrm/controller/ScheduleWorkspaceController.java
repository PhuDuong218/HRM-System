package com.hrm.controller;

import com.hrm.dto.PageResponse;
import com.hrm.dto.ScheduleChangeDTOs.Proposal;
import com.hrm.dto.ScheduleChangeDTOs.BreakWindow;
import com.hrm.dto.WorkTimeDTOs.*;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/**
 * Controller điều phối không gian làm việc xếp lịch (Schedule Workspace): tải dữ liệu danh mục, tìm kiếm,
 * tạo/cập nhật lịch làm việc, xem lịch sử thay đổi và xử lý quy trình yêu cầu đổi lịch (DOI_LICH).
 * API gốc /api/management/schedule-workspace được cấu hình qua @RestController và @RequestMapping.
 */
@RestController
@RequestMapping("/api/management/schedule-workspace")
public class ScheduleWorkspaceController {
    private final ScheduleWorkspaceService workspace;
    private final ScheduleChangeRequestService changes;
    private final WorkflowRequestQueryService requests;
    private final JdbcTemplate db;
    /**
     * Chức năng: Khởi tạo controller với các service workspace xếp lịch, xử lý yêu cầu đổi lịch, truy vấn quy trình và JdbcTemplate.
     */
    public ScheduleWorkspaceController(ScheduleWorkspaceService workspace, ScheduleChangeRequestService changes,
            WorkflowRequestQueryService requests, JdbcTemplate db) {
        this.workspace=workspace;this.changes=changes;this.requests=requests;this.db=db;
    }
    /**
     * Chức năng: GET /api/management/schedule-workspace/context — Lấy ngữ cảnh làm việc và quyền thao tác của người dùng.
     * Đầu vào: @AuthenticationPrincipal actor là tài khoản đang đăng nhập.
     * Xử lý & Kết quả: Gọi workspace.context(actor) và trả về thông tin ngữ cảnh ScheduleWorkspaceService.Context.
     */
    @GetMapping("/context")
    public ScheduleWorkspaceService.Context context(@AuthenticationPrincipal AuthenticatedAccount actor) {return workspace.context(actor);}
    /**
     * Chức năng: GET /api/management/schedule-workspace/employees — Tìm danh sách nhân viên phục vụ xếp lịch.
     * Đầu vào: @AuthenticationPrincipal actor; @RequestParam q (từ khóa tìm kiếm) và date (ngày tham chiếu, tùy chọn).
     * Xử lý & Kết quả: Gọi workspace.employees(actor, q, date) trả về danh sách EmployeeOption phù hợp quyền.
     */
    @GetMapping("/employees")
    public List<ScheduleWorkspaceService.EmployeeOption> employees(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam(defaultValue="") String q,@RequestParam(required=false) LocalDate date) {return workspace.employees(actor,q,date);}
    /**
     * Chức năng: GET /api/management/schedule-workspace/shifts — Lấy danh sách ca làm việc khả dụng để xếp lịch.
     * Đầu vào: @AuthenticationPrincipal actor.
     * Xử lý & Kết quả: Gọi workspace.shifts(actor) trả về danh sách ShiftOption.
     */
    @GetMapping("/shifts")
    public List<ScheduleWorkspaceService.ShiftOption> shifts(@AuthenticationPrincipal AuthenticatedAccount actor) {return workspace.shifts(actor);}
    /**
     * Chức năng: GET /api/management/schedule-workspace/search — Tìm kiếm và sắp xếp lịch làm việc cho quản lý.
     * Đầu vào: @AuthenticationPrincipal actor; @RequestParam employeeId, departmentId, shiftId, from, to, page và sort (mặc định desc).
     * Xử lý & Kết quả: Gọi workspace.searchSorted(...) trả về dữ liệu phân trang PageResponse<ScheduleWorkspaceService.Row>.
     */
    @GetMapping("/search")
    public PageResponse<ScheduleWorkspaceService.Row> search(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam(required=false) Long employeeId,@RequestParam(required=false) Long departmentId,
            @RequestParam(required=false) Long shiftId,@RequestParam LocalDate from,@RequestParam LocalDate to,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="desc") String sort) {return workspace.searchSorted(actor,employeeId,departmentId,shiftId,from,to,page,sort);}
    /**
     * Chức năng: GET /api/management/schedule-workspace/schedules/{id}/history — Xem lịch sử thay đổi của một lịch làm việc.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id là mã lịch làm việc.
     * Xử lý & Kết quả: Gọi workspace.history(actor, id) trả về danh sách mốc lịch sử thay đổi.
     */
    @GetMapping("/schedules/{id}/history")
    public List<ScheduleWorkspaceService.History> history(@AuthenticationPrincipal AuthenticatedAccount actor,@PathVariable long id) {return workspace.history(actor,id);}
    /**
     * Chức năng: GET /api/management/schedule-workspace/my-search — Tra cứu lịch làm việc cá nhân của người dùng hiện tại.
     * Đầu vào: @AuthenticationPrincipal actor; @RequestParam shiftId, from, to, page và sort.
     * Xử lý & Kết quả: Gọi workspace.mineSorted(...) trả về danh sách lịch cá nhân có phân trang.
     */
    @GetMapping("/my-search")
    public PageResponse<ScheduleWorkspaceService.Row> mine(@AuthenticationPrincipal AuthenticatedAccount actor,@RequestParam(required=false) Long shiftId,@RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="desc") String sort){return workspace.mineSorted(actor,shiftId,from,to,page,sort);}
    /**
     * Chức năng: POST /api/management/schedule-workspace/schedules — Tạo mới lịch làm việc trong workspace.
     * Đầu vào: @AuthenticationPrincipal actor; @RequestBody SaveInput body chứa thông tin lịch làm việc cần lưu.
     * Xử lý & Kết quả: Gọi workspace.save(actor, null, body) và trả về ScheduleView vừa tạo.
     */
    @PostMapping("/schedules")
    public ScheduleView create(@AuthenticationPrincipal AuthenticatedAccount actor,@RequestBody ScheduleWorkspaceService.SaveInput body) {return workspace.save(actor,null,body);}
    /**
     * Chức năng: PUT /api/management/schedule-workspace/schedules/{id} — Cập nhật lịch làm việc hiện có.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id; @RequestBody SaveInput body chứa dữ liệu cập nhật.
     * Xử lý & Kết quả: Gọi workspace.save(actor, id, body) và trả về ScheduleView sau khi cập nhật.
     */
    @PutMapping("/schedules/{id}")
    public ScheduleView update(@AuthenticationPrincipal AuthenticatedAccount actor,@PathVariable long id,@RequestBody ScheduleWorkspaceService.SaveInput body) {return workspace.save(actor,id,body);}
    /**
     * Chức năng: GET /api/management/schedule-workspace/requests — Lấy danh sách yêu cầu đổi lịch (DOI_LICH).
     * Đầu vào: @AuthenticationPrincipal actor; @RequestParam status (tùy chọn) và page (mặc định 0).
     * Xử lý & Kết quả: Xác thực ngữ cảnh workspace rồi gọi requests.list(...) trả về trang 10 bản ghi yêu cầu đổi lịch.
     */
    @GetMapping("/requests")
    public PageResponse<WorkflowRequestQueryService.RequestSummary> list(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam(required=false) String status,@RequestParam(defaultValue="0") int page) {
        workspace.context(actor);return requests.list(actor,"DOI_LICH",status,null,page,10);
    }
    /** DTO chứa thông tin chi tiết đơn đổi lịch: thông tin yêu cầu, giờ gốc, ca/giờ đề xuất và các khoảng nghỉ. */
    public record ChangeDetail(WorkflowRequestQueryService.RequestSummary request,long scheduleId,
            LocalDateTime originalStart,LocalDateTime originalEnd,Long proposedShiftId,
            LocalDateTime proposedStart,LocalDateTime proposedEnd,String employeeLabel,String shiftLabel,List<BreakWindow> breaks) {}
    /**
     * Chức năng: GET /api/management/schedule-workspace/requests/{id} — Lấy chi tiết một yêu cầu đổi lịch theo mã đơn.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id là mã yêu cầu đổi lịch.
     * Xử lý & Kết quả: Kiểm tra quyền truy cập, truy vấn chi tiết đơn đổi lịch kèm danh sách khung nghỉ từ DB; ném 404 nếu không tìm thấy.
     */
    @GetMapping("/requests/{id}")
    public ChangeDetail detail(@AuthenticationPrincipal AuthenticatedAccount actor,@PathVariable long id) {
        workspace.context(actor);
        var request=requests.get(actor,"DOI_LICH",id);
        var windows=db.query("SELECT break_start,break_end FROM dbo.schedule_change_request_breaks WHERE request_id=? ORDER BY break_start",
                (rs,n)->new BreakWindow(rs.getObject(1,LocalDateTime.class),rs.getObject(2,LocalDateTime.class)),id);
        return db.query("""
                SELECT d.schedule_id,d.original_start,d.original_end,d.proposed_shift_id,d.proposed_start,d.proposed_end,
                       CONCAT(e.employee_code,N' - ',e.full_name),CONCAT(s.shift_code,N' - ',s.shift_name)
                FROM dbo.schedule_change_request_details d JOIN dbo.employee_requests r ON r.request_id=d.request_id
                JOIN dbo.employees e ON e.employee_id=r.employee_id LEFT JOIN dbo.work_shifts s ON s.shift_id=d.proposed_shift_id
                WHERE d.request_id=?
                """,(rs,n)->new ChangeDetail(request,rs.getLong(1),rs.getObject(2,LocalDateTime.class),rs.getObject(3,LocalDateTime.class),
                        rs.getObject(4,Long.class),rs.getObject(5,LocalDateTime.class),rs.getObject(6,LocalDateTime.class),rs.getString(7),rs.getString(8),windows),id)
                .stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy yêu cầu đổi lịch"));
    }
    /** DTO nhận quyết định phê duyệt/từ chối và lý do từ chối yêu cầu đổi lịch. */
    public record Decision(boolean approve,String rejectionReason) {}
    /**
     * Chức năng: POST /api/management/schedule-workspace/requests/{id}/decision — Phê duyệt hoặc từ chối yêu cầu đổi lịch.
     * Đầu vào: @AuthenticationPrincipal actor; @PathVariable long id; @RequestBody Decision body.
     * Xử lý & Kết quả: Kiểm tra ngữ cảnh workspace và gọi changes.decide(...) để cập nhật trạng thái duyệt đơn.
     */
    @PostMapping("/requests/{id}/decision")
    public void decide(@AuthenticationPrincipal AuthenticatedAccount actor,@PathVariable long id,@RequestBody Decision body) {
        workspace.context(actor);changes.decide(actor,id,body.approve(),body.rejectionReason());
    }
    /** DTO trả về mã định danh của yêu cầu đổi lịch vừa được tạo. */
    public record Created(long requestId) {}
    /**
     * Chức năng: POST /api/management/schedule-workspace/requests — Gửi mới một yêu cầu đổi lịch.
     * Đầu vào: @AuthenticationPrincipal actor; @RequestBody Proposal body chứa nội dung đề xuất đổi lịch.
     * Xử lý & Kết quả: Kiểm tra ngữ cảnh workspace, gọi changes.submit(actor, body) và trả về đối tượng Created chứa requestId.
     */
    @PostMapping("/requests")
    public Created submit(@AuthenticationPrincipal AuthenticatedAccount actor,@RequestBody Proposal body) {
        workspace.context(actor);return new Created(changes.submit(actor,body));
    }
}
