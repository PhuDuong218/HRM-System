package com.hrm.controller;

import java.security.Principal;
import java.util.*;
import com.hrm.dto.EmployeeRequestDTOs.*;
import com.hrm.service.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Controller quản lý toàn bộ luồng đơn từ nhân sự (nghỉ phép, nghỉ việc), quy trình duyệt hai cấp của trưởng phòng và chính sách/quy tắc nghỉ phép.
 * Đường dẫn API gốc: {@code /employee-requests}.
 * {@code @RestController} đánh dấu REST API trả về JSON; {@code @RequestMapping("/employee-requests")} khai báo tiền tố đường dẫn chung.
 */
@RestController
@RequestMapping("/employee-requests")
public class EmployeeRequestController {
    @org.springframework.beans.factory.annotation.Autowired private RequestApprovalStages stages;
    private final EmployeeRequestService service;
    private final PersonnelAccessService access;
    private final ResignationExecutionService runner;
    /**
     * Khởi tạo controller với các service xử lý đơn từ, kiểm soát quyền và thực thi nghỉ việc đến hạn.
     */
    public EmployeeRequestController(EmployeeRequestService service,PersonnelAccessService access,ResignationExecutionService runner) {this.service=service;this.access=access;this.runner=runner;}
    /**
     * Chức năng: Kiểm tra khả năng duyệt hai cấp và vai trò trưởng phòng của người dùng hiện tại (GET /employee-requests/capabilities).
     * Đầu vào / Annotation: {@link Principal} xác định tài khoản đang đăng nhập.
     * Xử lý & Kết quả: Gọi {@code stages.capabilities(p)} trả về trạng thái bật duyệt hai cấp và quyền trưởng phòng.
     */
    @GetMapping("/capabilities") public Map<String,Object> capabilities(Principal p){return stages.capabilities(p);}
    /**
     * Chức năng: Lấy hàng đợi đơn đang chờ trưởng phòng duyệt cấp 1 theo trang (GET /employee-requests/head-queue).
     * Đầu vào / Annotation: {@link Principal} p, {@code @RequestParam page} (mặc định 0), {@code size} (mặc định 10).
     * Xử lý & Kết quả: Gọi {@code stages.queue(p, page, size)} trả về danh sách đơn thuộc phòng ban trưởng phòng phụ trách.
     */
    @GetMapping("/head-queue") public Page<Map<String,Object>> headQueue(Principal p,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size){return stages.queue(p,page,size);}
    /**
     * Chức năng: Tìm kiếm và lọc các đơn thuộc phạm vi xử lý của trưởng phòng (GET /employee-requests/head-search).
     * Đầu vào / Annotation: {@link Principal} p và các {@code @RequestParam} lọc theo {@code stageStatus}, {@code status}, {@code type}, {@code keyword}, khoảng ngày ({@code fromDate}, {@code toDate}), phân trang ({@code page}, {@code size}).
     * Xử lý & Kết quả: Gọi {@code stages.search(...)} trả về trang kết quả các đơn trong phòng ban do trưởng phòng quản lý.
     */
    @GetMapping("/head-search") public Page<Map<String,Object>> headSearch(Principal p,@RequestParam(required=false) String stageStatus,@RequestParam(required=false) String status,@RequestParam(required=false) String type,@RequestParam(defaultValue="") String keyword,@RequestParam(required=false) java.time.LocalDate fromDate,@RequestParam(required=false) java.time.LocalDate toDate,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size){return stages.search(p,stageStatus,status,type,keyword,fromDate,toDate,page,size);}
    /**
     * Chức năng: Xem chi tiết đơn kèm lịch sử duyệt cấp 1 cho trưởng phòng (GET /employee-requests/head-detail/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id} là mã đơn, {@link Principal} p.
     * Xử lý & Kết quả: Kết hợp lịch sử từ {@code stages.history(id, p)} vào chi tiết đơn từ {@code service.detail(id, p)} rồi trả về Map kết quả.
     */
    @GetMapping("/head-detail/{id}") public Map<String,Object> headDetail(@PathVariable long id,Principal p){var history=stages.history(id,p);var detail=service.detail(id,p);detail.put("history",history);return detail;}
    /**
     * Record DTO chứa quyết định duyệt cấp 1 của trưởng phòng.
     * {@code approve} bắt buộc khác null ({@code @NotNull}); {@code note} là ghi chú/lý do tối đa 1000 ký tự ({@code @Size(max=1000)}).
     */
    public record HeadDecision(@jakarta.validation.constraints.NotNull Boolean approve,@jakarta.validation.constraints.Size(max=1000) String note){}
    /**
     * Chức năng: Trưởng phòng duyệt hoặc từ chối đơn ở cấp 1 (POST /employee-requests/{id}/head-decision).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} kiểm tra {@link HeadDecision}, {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code stages.decide(id, body.approve(), body.note(), p)} để cập nhật trạng thái cấp 1, ghi audit và trả về thông tin giai đoạn duyệt.
     */
    @PostMapping("/{id}/head-decision") public Map<String,Object> headDecision(@PathVariable long id,@Valid @RequestBody HeadDecision body,Principal p){return stages.decide(id,body.approve(),body.note(),p);}
    /**
     * Chức năng: Nhân viên nộp đơn xin nghỉ phép mới (POST /employee-requests/leave).
     * Đầu vào / Annotation: {@code @Valid @RequestBody} nhận {@link Leave}, {@link Principal} p; {@code @ResponseStatus(HttpStatus.CREATED)} trả HTTP 201.
     * Xử lý & Kết quả: Gọi {@code service.leave(body, p)} để kiểm tra số dư phép, quy tắc nghỉ và tạo đơn mới.
     */
    @PostMapping("/leave") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> leave(@Valid @RequestBody Leave body,Principal p){return service.leave(body,p);}
    /**
     * Chức năng: Nhân viên nộp đơn xin nghỉ việc (POST /employee-requests/resignation).
     * Đầu vào / Annotation: {@code @Valid @RequestBody} nhận {@link Resignation}, {@link Principal} p; {@code @ResponseStatus(HttpStatus.CREATED)} trả HTTP 201.
     * Xử lý & Kết quả: Gọi {@code service.resign(body, p)} để kiểm tra ràng buộc và lưu đơn xin nghỉ việc.
     */
    @PostMapping("/resignation") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> resignation(@Valid @RequestBody Resignation body,Principal p){return service.resign(body,p);}
    /**
     * Chức năng: Xem danh sách đơn từ của chính nhân viên đang đăng nhập (GET /employee-requests/mine).
     * Đầu vào / Annotation: {@code @RequestParam} lọc {@code status}, {@code type}, phân trang {@code page}, {@code size}, và {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.list(true, status, type, page, size, p)} với cờ {@code mine = true}.
     */
    @GetMapping("/mine")
    public Page<Map<String,Object>> mine(@RequestParam(required=false) String status,@RequestParam(required=false) String type,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,Principal p){return service.list(true,status,type,page,size,p);}
    /**
     * Chức năng: Xem danh sách đơn từ của nhân viên dành cho cấp quản lý có phân trang (GET /employee-requests).
     * Đầu vào / Annotation: {@code @RequestParam} lọc {@code status}, {@code type}, {@code employeeId}, phân trang {@code page}, {@code size}, và {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.list(false, status, type, page, size, p, employeeId)} áp dụng phạm vi quản lý.
     */
    @GetMapping
    public Page<Map<String,Object>> list(@RequestParam(required=false) String status,@RequestParam(required=false) String type,
            @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,Principal p,
            @RequestParam(required=false) Long employeeId){return service.list(false,status,type,page,size,p,employeeId);}
    /**
     * Chức năng: Xem chi tiết một đơn từ kèm phân bổ ca nghỉ, chứng từ và lịch sử xử lý (GET /employee-requests/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id} là mã đơn, {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.detail(id, p)} kiểm tra quyền truy cập và trả về thông tin chi tiết đơn.
     */
    @GetMapping("/{id}") public Map<String,Object> detail(@PathVariable long id,Principal p){return service.detail(id,p);}
    /**
     * Chức năng: Kiểm tra mức độ sẵn sàng/ràng buộc trước khi duyệt thực thi đơn nghỉ việc (GET /employee-requests/{id}/resignation-readiness).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @RequestParam(required=false) lastWorkingDate} ngày làm việc cuối dự kiến, {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.resignationReadiness(id, lastWorkingDate, p)} trả về {@link com.hrm.dto.ResignationReadinessDTO}.
     */
    @GetMapping("/{id}/resignation-readiness")
    public com.hrm.dto.ResignationReadinessDTO resignationReadiness(@PathVariable long id,@RequestParam(required=false) java.time.LocalDate lastWorkingDate,Principal p){return service.resignationReadiness(id,lastWorkingDate,p);}
    /**
     * Chức năng: Phê duyệt cuối cùng cho đơn nghỉ phép hoặc nghỉ việc (POST /employee-requests/{id}/approve).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link Decision}, {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.approve(id, body, p)} kiểm tra điều kiện duyệt hai cấp, trừ phép hoặc chốt ngày nghỉ việc và trả về trạng thái đơn.
     */
    @PostMapping("/{id}/approve") public Map<String,Object> approve(@PathVariable long id,@Valid @RequestBody Decision body,Principal p){return service.approve(id,body,p);}
    /**
     * Chức năng: Từ chối đơn nghỉ phép hoặc nghỉ việc (POST /employee-requests/{id}/reject).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link Rejection} chứa lý do từ chối, {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.reject(id, body, p)} cập nhật trạng thái {@code TU_CHOI} và trả về thông tin đơn.
     */
    @PostMapping("/{id}/reject") public Map<String,Object> reject(@PathVariable long id,@Valid @RequestBody Rejection body,Principal p){return service.reject(id,body,p);}
    /**
     * Chức năng: Nhân viên rút đơn khi đơn chưa được xử lý xong (POST /employee-requests/{id}/withdraw).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link Rejection} nêu lý do rút đơn, {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.withdraw(id, body, p)} ghi nhận rút đơn và trả về chi tiết đơn sau khi rút.
     */
    @PostMapping("/{id}/withdraw") public Map<String,Object> withdraw(@PathVariable long id,@Valid @RequestBody Rejection body,Principal p){return service.withdraw(id,body,p);}
    /**
     * Chức năng: Tra cứu số dư ngày/giờ phép năm của một nhân viên (GET /employee-requests/balances/{employeeId}).
     * Đầu vào / Annotation: {@code @PathVariable employeeId}, {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.balances(employeeId, p)} trả về danh sách quỹ phép còn lại.
     */
    @GetMapping("/balances/{employeeId}") public List<Map<String,Object>> balances(@PathVariable long employeeId,Principal p){return service.balances(employeeId,p);}
    /**
     * Chức năng: Cập nhật chính sách số ngày phép chuẩn theo loại nghỉ phép (PUT /employee-requests/leave-policies/{leaveTypeId}).
     * Đầu vào / Annotation: {@code @PathVariable leaveTypeId}, {@code @Valid @RequestBody} nhận {@link Policy}, {@link Principal} p; {@code @ResponseStatus(HttpStatus.NO_CONTENT)} trả HTTP 204.
     * Xử lý & Kết quả: Gọi {@code service.policy(leaveTypeId, body, p)} để lưu cấu hình chính sách nghỉ phép.
     */
    @PutMapping("/leave-policies/{leaveTypeId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void policy(@PathVariable long leaveTypeId,@Valid @RequestBody Policy body,Principal p){service.policy(leaveTypeId,body,p);}
    /**
     * Chức năng: Xem chính sách nghỉ phép hiện hành theo loại phép (GET /employee-requests/leave-policies/{leaveTypeId}).
     * Đầu vào / Annotation: {@code @PathVariable leaveTypeId}, {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.policy(leaveTypeId, p)} trả về thông tin chính sách loại nghỉ phép.
     */
    @GetMapping("/leave-policies/{leaveTypeId}") public Map<String,Object> policy(@PathVariable long leaveTypeId,Principal p){return service.policy(leaveTypeId,p);}
    @org.springframework.beans.factory.annotation.Autowired private LeaveRequestRules rules;
    /**
     * Chức năng: Lấy bộ quy tắc kiểm tra nghiệp vụ cho một loại đơn nghỉ phép (GET /employee-requests/leave-rules/{type}).
     * Đầu vào / Annotation: {@code @PathVariable type} là mã loại phép, {@link Principal} p.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý qua {@code access.manager(p)} rồi gọi {@code rules.get(type)} trả về {@link LeaveRequestRules.Rules}.
     */
    @GetMapping("/leave-rules/{type}") public LeaveRequestRules.Rules rules(@PathVariable long type,Principal p){access.manager(p);return rules.get(type);}
    /**
     * Chức năng: Lưu cấu hình quy tắc nộp/duyệt cho một loại nghỉ phép (PUT /employee-requests/leave-rules/{type}).
     * Đầu vào / Annotation: {@code @PathVariable type}, {@code @RequestBody} nhận {@link LeaveRequestRules.Rules}, {@link Principal} p.
     * Xử lý & Kết quả: Yêu cầu quyền ADMIN qua {@code access.admin(p)} và gọi {@code rules.save(type, body, ...)} để lưu quy tắc.
     */
    @PutMapping("/leave-rules/{type}") public LeaveRequestRules.Rules saveRules(@PathVariable long type,@RequestBody LeaveRequestRules.Rules body,Principal p){return rules.save(type,body,access.admin(p).accountId());}
    /**
     * Chức năng: Hủy đơn nghỉ phép (POST /employee-requests/{id}/cancel-leave).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link Rejection} chứa lý do hủy, {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.cancelLeave(id, body, p)} để hoàn quỹ phép (nếu có) và cập nhật trạng thái hủy.
     */
    @PostMapping("/{id}/cancel-leave") public Map<String,Object> cancelLeave(@PathVariable long id,@Valid @RequestBody Rejection body,Principal p){return service.cancelLeave(id,body,p);}
    /**
     * Chức năng: Hủy đơn đã được phê duyệt trước đó (POST /employee-requests/{id}/cancel-approved).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link Rejection} nêu lý do hủy, {@link Principal} p.
     * Xử lý & Kết quả: Gọi {@code service.cancelApproved(id, body, p)} để thu hồi hiệu lực đơn đã duyệt và hoàn tác dữ liệu liên quan.
     */
    @PostMapping("/{id}/cancel-approved") public Map<String,Object> cancel(@PathVariable long id,@Valid @RequestBody Rejection body,Principal p){return service.cancelApproved(id,body,p);}
    /**
     * Chức năng: Kích hoạt thực thi thủ công các đơn nghỉ việc đã duyệt đến ngày hiệu lực (POST /employee-requests/resignations/execute-due).
     * Đầu vào / Annotation: {@link Principal} p để xác thực quyền ADMIN.
     * Xử lý & Kết quả: Kiểm tra quyền ADMIN qua {@code access.admin(p)} rồi gọi {@code runner.run(...)} để chuyển trạng thái nhân viên nghỉ việc đến hạn.
     */
    @PostMapping("/resignations/execute-due") public List<Map<String,Object>> execute(Principal p){return runner.run(access.admin(p).accountId());}
}
