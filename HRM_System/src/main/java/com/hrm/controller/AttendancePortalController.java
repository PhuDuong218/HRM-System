package com.hrm.controller;

import com.hrm.dto.AttendanceDTOs.*;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.AttendancePortalService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Scoped page API, independent of the legacy task API deployment switch. */
/**
 * Controller trung tâm cho không gian làm việc chấm công (Attendance Workspace) phục vụ cả nhân viên và quản lý.
 * Đường dẫn API gốc: /api/attendance-workspace.
 * {@code @RestController}, {@code @RequestMapping}: cung cấp đầy đủ API xem lịch/công, check-in/check-out, duyệt công, xử lý khiếu nại và điều chỉnh có kiểm soát phiên bản.
 */
@RestController
@RequestMapping("/api/attendance-workspace")
public class AttendancePortalController {
    private final AttendancePortalService service;
    /**
     * Khởi tạo controller với {@link AttendancePortalService}.
     */
    public AttendancePortalController(AttendancePortalService service){this.service=service;}
    /**
     * Service chuyên trách hậu kiểm/duyệt lại giờ vào và giờ ra của bản ghi chấm công.
     */
    @org.springframework.beans.factory.annotation.Autowired private com.hrm.service.AttendanceClockReviewService clockReview;
    /**
     * Chức năng: Duyệt hoặc đánh dấu kiểm tra lại giờ vào (check-in) của bản ghi chấm công (POST /api/attendance-workspace/records/{id}/review-check-in).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người duyệt; {@code @PathVariable} lấy ID bản ghi; {@code @Valid @RequestBody} nhận {@link VersionCommand}.
     * Xử lý & Kết quả: Gọi {@code clockReview.review} với cờ check-in ({@code true}) và trả về bản ghi đã cập nhật.
     */
    @PostMapping("/records/{id}/review-check-in") public Object reviewIn(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@Valid @RequestBody VersionCommand body){return clockReview.review(a,id,true,body.expectedVersion(),body.reason());}
    /**
     * Chức năng: Duyệt hoặc đánh dấu kiểm tra lại giờ ra (check-out) của bản ghi chấm công (POST /api/attendance-workspace/records/{id}/review-check-out).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người duyệt; {@code @PathVariable} lấy ID bản ghi; {@code @Valid @RequestBody} nhận {@link VersionCommand}.
     * Xử lý & Kết quả: Gọi {@code clockReview.review} với cờ check-out ({@code false}) và trả về bản ghi đã cập nhật.
     */
    @PostMapping("/records/{id}/review-check-out") public Object reviewOut(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@Valid @RequestBody VersionCommand body){return clockReview.review(a,id,false,body.expectedVersion(),body.reason());}
    /**
     * Chức năng: Lấy ngữ cảnh quyền hạn và thông tin khởi tạo trang chấm công của người dùng (GET /api/attendance-workspace/context).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản hiện tại.
     * Xử lý & Kết quả: Gọi {@code service.context} và trả về dữ liệu ngữ cảnh workspace.
     */
    @GetMapping("/context") public Object context(@AuthenticationPrincipal AuthenticatedAccount a){return service.context(a);}
    /**
     * Chức năng: Lấy chính sách lịch làm việc và quy định chấm công áp dụng cho người dùng (GET /api/attendance-workspace/calendar-policy).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản hiện tại.
     * Xử lý & Kết quả: Gọi {@code service.calendarInfo} và trả về thông tin chính sách lịch.
     */
    @GetMapping("/calendar-policy") public Object calendarPolicy(@AuthenticationPrincipal AuthenticatedAccount a){return service.calendarInfo(a);}
    /**
     * Chức năng: Lấy danh sách phòng ban thuộc phạm vi quản lý của người dùng (GET /api/attendance-workspace/departments).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản hiện tại.
     * Xử lý & Kết quả: Gọi {@code service.departments} và trả về danh sách phòng ban.
     */
    @GetMapping("/departments") public Object departments(@AuthenticationPrincipal AuthenticatedAccount a){return service.departments(a);}
    /**
     * Chức năng: Lấy danh sách các mục chấm công/yêu cầu đang chờ xử lý (GET /api/attendance-workspace/pending).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy tài khoản quản lý; {@code @RequestParam} chỉ định số trang {@code page}.
     * Xử lý & Kết quả: Gọi {@code service.pending} và trả về danh sách phân trang các mục chờ duyệt.
     */
    @GetMapping("/pending") public Object pending(@AuthenticationPrincipal AuthenticatedAccount a,@RequestParam(defaultValue="0") int page){return service.pending(a,page);}
    /**
     * Chức năng: Tra cứu danh sách bản ghi chấm công theo nhiều tiêu chí lọc và phân trang (GET /api/attendance-workspace/records).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người dùng; các {@code @RequestParam} lọc chế độ cá nhân ({@code mine}), khoảng ngày, từ khóa, phòng ban, nhân viên, trạng thái xác minh, bất thường và thống kê.
     * Xử lý & Kết quả: Gọi {@code service.search} và trả về dữ liệu bản ghi kèm thống kê (nếu {@code includeStats=true}).
     */
    @GetMapping("/records")
    public Object records(
            @AuthenticationPrincipal AuthenticatedAccount a,
            @RequestParam(defaultValue = "false") boolean mine,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String verification,
            @RequestParam(required = false) String anomaly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "true") boolean includeStats) {
        return service.search(a, mine, from, to, q, departmentId, employeeId, verification, anomaly, page, size, includeStats);
    }
    /**
     * Chức năng: Xem chi tiết một ca làm việc/lịch trình chấm công theo ID (GET /api/attendance-workspace/schedules/{id}).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người dùng; {@code @PathVariable} lấy ID lịch; {@code @RequestParam} xác định phạm vi cá nhân ({@code mine}).
     * Xử lý & Kết quả: Gọi {@code service.detail} và trả về chi tiết ca làm việc và trạng thái chấm công.
     */
    @GetMapping("/schedules/{id}") public Object detail(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@RequestParam(defaultValue="false") boolean mine){return service.detail(a,mine,id);}
    /**
     * Chức năng: Gửi nhắc nhở nhân viên khi thiếu dữ liệu chấm công vào/ra cho ca làm việc (POST /api/attendance-workspace/schedules/{id}/remind-missing-clock).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người gửi nhắc nhở; {@code @PathVariable} lấy ID lịch làm việc.
     * Xử lý & Kết quả: Gọi {@code service.remindMissingClock} để gửi thông báo nhắc nhở.
     */
    @PostMapping("/schedules/{id}/remind-missing-clock")
    public void remindMissingClock(@AuthenticationPrincipal AuthenticatedAccount actor, @PathVariable long id) {
        service.remindMissingClock(actor, id);
    }
    /**
     * Chức năng: Đánh dấu vắng mặt cho nhân viên tại một ca làm việc (POST /api/attendance-workspace/schedules/{id}/absence).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người thao tác; {@code @PathVariable} lấy ID lịch; {@code @RequestBody} nhận lý do trong {@link VersionCommand}.
     * Xử lý & Kết quả: Gọi {@code service.markAbsent} và trả về kết quả cập nhật trạng thái vắng mặt.
     */
    @PostMapping("/schedules/{id}/absence") public Object absence(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@RequestBody VersionCommand body){return service.markAbsent(a,id,body.reason());}
    /**
     * Chức năng: Tạo bản ghi chấm công thủ công từ giao diện workspace (POST /api/attendance-workspace/manual).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người tạo; {@code @Valid @RequestBody} nhận dữ liệu {@link AttendanceInput}.
     * Xử lý & Kết quả: Gọi {@code service.manual} và trả về bản ghi chấm công vừa tạo.
     */
    @PostMapping("/manual") public Object manual(@AuthenticationPrincipal AuthenticatedAccount a,@Valid @RequestBody AttendanceInput body){return service.manual(a,body);}
    /**
     * Chức năng: Điều chỉnh bản ghi chấm công có kiểm tra phiên bản tránh xung đột ghi đè (PUT /api/attendance-workspace/records/{id}).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người chỉnh sửa; {@code @PathVariable} lấy ID bản ghi; {@code @Valid @RequestBody} nhận {@link CorrectionCommand}.
     * Xử lý & Kết quả: Gọi {@code service.correctVersioned} và trả về bản ghi đã chỉnh sửa.
     */
    @PutMapping("/records/{id}") public Object correct(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@Valid @RequestBody CorrectionCommand body){return service.correctVersioned(a,id,body.correction(),body.expectedVersion());}
    /**
     * Chức năng: Xác nhận bản ghi chấm công kèm kiểm soát phiên bản (POST /api/attendance-workspace/records/{id}/confirm).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người xác nhận; {@code @PathVariable} lấy ID bản ghi; {@code @Valid @RequestBody} nhận {@link VersionCommand}.
     * Xử lý & Kết quả: Gọi {@code service.verifyVersioned} với cờ xác nhận ({@code true}) và trả về bản ghi đã chốt.
     */
    @PostMapping("/records/{id}/confirm") public Object confirm(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@Valid @RequestBody VersionCommand body){return service.verifyVersioned(a,id,true,null,body.expectedVersion());}
    /**
     * Record DTO dùng cho các thao tác cần khóa lạc quan (optimistic locking) theo {@code expectedVersion} và lý do tùy chọn.
     * {@code @NotBlank}: bắt buộc có {@code expectedVersion}.
     */
    public record VersionCommand(@jakarta.validation.constraints.NotBlank String expectedVersion,String reason){}
    /**
     * Record DTO gói dữ liệu chỉnh sửa chấm công ({@link AttendanceCorrection}) kèm phiên bản kỳ vọng ({@code expectedVersion}).
     * {@code @NotBlank}, {@code @NotNull}, {@code @Valid}: kiểm tra dữ liệu chỉnh sửa và phiên bản hợp lệ.
     */
    public record CorrectionCommand(@jakarta.validation.constraints.NotBlank String expectedVersion,@jakarta.validation.constraints.NotNull @Valid AttendanceCorrection correction){}
    /**
     * Chức năng: Hủy xác nhận bản ghi chấm công có kiểm tra phiên bản và lý do (POST /api/attendance-workspace/records/{id}/unconfirm).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người thao tác; {@code @PathVariable} lấy ID bản ghi; {@code @Valid @RequestBody} nhận {@link VersionCommand}.
     * Xử lý & Kết quả: Gọi {@code service.verifyVersioned} với cờ hủy xác nhận ({@code false}) và trả về bản ghi đã cập nhật.
     */
    @PostMapping("/records/{id}/unconfirm") public Object unconfirm(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@Valid @RequestBody VersionCommand body){return service.verifyVersioned(a,id,false,body.reason(),body.expectedVersion());}
    /**
     * Chức năng: Nhân viên thực hiện chấm công vào ca (check-in) (POST /api/attendance-workspace/schedules/{id}/check-in).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy nhân viên; {@code @PathVariable} lấy ID ca làm việc.
     * Xử lý & Kết quả: Gọi {@code service.clock} với {@code true} (check-in) và trả về thông tin chấm công.
     */
    @PostMapping("/schedules/{id}/check-in") public Object checkIn(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id){return service.clock(a,id,true);}
    /**
     * Chức năng: Nhân viên thực hiện chấm công ra ca (check-out) (POST /api/attendance-workspace/schedules/{id}/check-out).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy nhân viên; {@code @PathVariable} lấy ID ca làm việc.
     * Xử lý & Kết quả: Gọi {@code service.clock} với {@code false} (check-out) và trả về thông tin chấm công.
     */
    @PostMapping("/schedules/{id}/check-out") public Object checkOut(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id){return service.clock(a,id,false);}
    /**
     * Chức năng: Tra cứu danh sách yêu cầu/khiếu nại chấm công theo bộ lọc và phân trang (GET /api/attendance-workspace/requests).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người dùng; các {@code @RequestParam} lọc {@code mine}, khoảng ngày, {@code type}, {@code status} và {@code page}.
     * Xử lý & Kết quả: Gọi {@code service.requests} và trả về danh sách yêu cầu phân trang.
     */
    @GetMapping("/requests") public Object requests(@AuthenticationPrincipal AuthenticatedAccount a,@RequestParam(defaultValue="false") boolean mine,
      @RequestParam LocalDate from,@RequestParam LocalDate to,@RequestParam(required=false) String type,@RequestParam(required=false) String status,@RequestParam(defaultValue="0") int page){return service.requests(a,mine,from,to,type,status,page);}
    /**
     * Chức năng: Xem chi tiết một yêu cầu/khiếu nại chấm công (GET /api/attendance-workspace/requests/{id}).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người dùng; {@code @PathVariable} lấy ID yêu cầu; {@code @RequestParam} chỉ định phạm vi cá nhân ({@code mine}).
     * Xử lý & Kết quả: Gọi {@code service.request} và trả về thông tin chi tiết yêu cầu.
     */
    @GetMapping("/requests/{id}") public Object request(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@RequestParam(defaultValue="false") boolean mine){return service.request(a,mine,id);}
    /**
     * Chức năng: Gửi đề xuất/yêu cầu điều chỉnh chấm công mới (POST /api/attendance-workspace/requests).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người gửi; {@code @RequestBody} nhận nội dung đề xuất {@link AttendancePortalService.Proposal}.
     * Xử lý & Kết quả: Gọi {@code service.submit} và trả về Map chứa {@code requestId} vừa tạo.
     */
    @PostMapping("/requests") public Object submit(@AuthenticationPrincipal AuthenticatedAccount a,@RequestBody AttendancePortalService.Proposal body){return java.util.Map.of("requestId",service.submit(a,body));}
    /**
     * Chức năng: Đánh dấu đã tiếp nhận yêu cầu điều chỉnh chấm công (POST /api/attendance-workspace/requests/{id}/receive).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người tiếp nhận; {@code @PathVariable} lấy ID yêu cầu.
     * Xử lý & Kết quả: Gọi {@code service.receive} để chuyển trạng thái yêu cầu sang đã tiếp nhận.
     */
    @PostMapping("/requests/{id}/receive") public void receive(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id){service.receive(a,id);}
    /**
     * Chức năng: Phê duyệt hoặc từ chối yêu cầu điều chỉnh chấm công (POST /api/attendance-workspace/requests/{id}/decision).
     * Đầu vào: {@code @AuthenticationPrincipal} lấy người quyết định; {@code @PathVariable} lấy ID yêu cầu; {@code @RequestBody} nhận {@link AttendancePortalService.Decision}.
     * Xử lý & Kết quả: Gọi {@code service.decide} để hoàn tất xử lý yêu cầu.
     */
    @PostMapping("/requests/{id}/decision") public void decide(@AuthenticationPrincipal AuthenticatedAccount a,@PathVariable long id,@RequestBody AttendancePortalService.Decision body){service.decide(a,id,body);}
}
