package com.hrm.service;

import java.math.*;
import java.security.Principal;
import java.time.*;
import java.util.*;
import com.hrm.dto.EmployeeRequestDTOs.*;
import com.hrm.exception.ResourceNotFoundException;
import com.hrm.util.PagingUtils;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Request header, subtype, approval, usage and audit always share one transaction. */
/**
 * Service trung tâm xử lý nghiệp vụ đơn từ của nhân viên (nghỉ phép, nghỉ việc) và quy trình phê duyệt, hủy/rút đơn, thôi việc.
 * Annotation {@code @Service} đánh dấu bean tầng nghiệp vụ; {@code @Transactional(readOnly=true)} mặc định mở giao dịch chỉ đọc cho các hàm truy vấn.
 */
@Service
@Transactional(readOnly=true)
public class EmployeeRequestService {
    @org.springframework.beans.factory.annotation.Autowired private LeaveEvidenceStore evidenceFiles;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private WorkflowNotifications notifications;
    /**
     * Chức năng: Gửi thông báo sự kiện vòng đời đơn từ nếu module thông báo được kích hoạt.
     * Đầu vào: {@code id} mã đơn, {@code action} hành động (nộp/duyệt/từ chối), {@code actor} mã tài khoản thực hiện.
     * Xử lý & Kết quả: Ủy quyền sang {@code WorkflowNotifications.request} khi bean {@code notifications} khác null; không trả về giá trị.
     */
    private void notifyRequest(long id,String action,long actor){if(notifications!=null)notifications.request(id,action,actor);}
    @org.springframework.beans.factory.annotation.Autowired private PersonnelScopeService personnelScope;
    @org.springframework.beans.factory.annotation.Autowired private EmploymentExitGuard exitGuard;
    @org.springframework.beans.factory.annotation.Autowired private ResignationNoticeAdvice notice;

    @org.springframework.beans.factory.annotation.Autowired private RequestApprovalStages approvalStages;
    @org.springframework.beans.factory.annotation.Autowired private LeaveRequestRules leaveRules;
    @org.springframework.beans.factory.annotation.Autowired private LeaveRequestNumberService leaveNumbers;
    private final JdbcTemplate jdbc;
    private final PersonnelAccessService access;
    private final PersonnelWorkflowSupport support;
    private final AssignmentGuardService timeline;
    /**
     * Chức năng: Khởi tạo service với các thành phần truy cập dữ liệu và kiểm soát quy trình nhân sự.
     * Đầu vào: {@code jdbc} thực thi SQL, {@code access} kiểm tra quyền, {@code support} tiện ích giao dịch/audit, {@code timeline} khóa đồng bộ phân công.
     * Xử lý & Kết quả: Gán các dependency bắt buộc vào field {@code final}.
     */
    public EmployeeRequestService(JdbcTemplate jdbc,PersonnelAccessService access,PersonnelWorkflowSupport support,AssignmentGuardService timeline) {
        this.jdbc=jdbc;this.access=access;this.support=support;this.timeline=timeline;
    }
    // Câu truy vấn SQL nền tảng ghép thông tin đầu đơn, chi tiết nghỉ phép/nghỉ việc, thực thi thôi việc và thông tin rút/hủy đơn
    private static final String SELECT="""
        SELECT r.request_id AS requestId,r.employee_id AS employeeId,r.request_code AS requestCode,
          r.request_type AS requestType,r.reason,CASE WHEN r.request_type='NGHI_PHEP' AND w.request_id IS NOT NULL THEN 'DA_HUY' ELSE r.status END AS status,r.processed_by AS processedBy,r.rejection_reason AS rejectionReason,
          CONVERT(varchar(23),r.submitted_at,126)+'Z' AS submittedAt,
          CONVERT(varchar(23),r.processed_at,126)+'Z' AS processedAt,
          l.leave_type_id AS leaveTypeId,CONVERT(varchar(23),l.leave_start,126) AS leaveStart,
          CONVERT(varchar(23),l.leave_end,126) AS leaveEnd,
          CONVERT(varchar(10),d.requested_last_working_date,23) AS requestedLastWorkingDate,
          CONVERT(varchar(10),d.approved_last_working_date,23) AS approvedLastWorkingDate,
          CONVERT(varchar(23),x.executed_at,126)+'Z' AS executedAt,
          CONVERT(varchar(23),w.withdrawn_at,126)+'Z' AS withdrawnAt,w.reason AS withdrawalReason,withdrawer.username AS withdrawnBy
        FROM dbo.employee_requests r
        LEFT JOIN dbo.leave_request_details l ON l.request_id=r.request_id
        LEFT JOIN dbo.resignation_request_details d ON d.request_id=r.request_id
        LEFT JOIN dbo.g2_resignation_executions x ON x.request_id=r.request_id
        LEFT JOIN dbo.employee_request_withdrawals w ON w.request_id=r.request_id
        LEFT JOIN dbo.accounts withdrawer ON withdrawer.account_id=w.withdrawn_by
        """;
    /**
     * Chức năng: Truy vấn thông tin đầy đủ của một đơn nghỉ phép hoặc nghỉ việc theo mã đơn, bắt buộc phải tồn tại.
     * Đầu vào: {@code id} mã định danh đơn từ.
     * Xử lý & Kết quả: Truy vấn qua {@code JdbcTemplate}; ném {@code ResourceNotFoundException} nếu không thấy, ngược lại trả về {@code Map} dữ liệu đơn.
     */
    private Map<String,Object> required(long id) {
        var rows=jdbc.queryForList(SELECT+" WHERE r.request_id=? AND r.request_type IN ('NGHI_PHEP','NGHI_VIEC')",id);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Không tìm thấy đơn: "+id);
        return rows.get(0);
    }
    /**
     * Chức năng: Lấy chi tiết đầy đủ một đơn từ kèm cấp duyệt, minh chứng, cảnh báo báo trước, phân bổ giờ phép, quyền hủy và lịch sử audit.
     * Đầu vào: {@code id} mã đơn cần xem, {@code p} thông tin người dùng đang đăng nhập ({@code Principal}).
     * Xử lý & Kết quả: Kiểm tra quyền đọc theo chủ đơn/cấp quản lý/phạm vi HR, tổng hợp dữ liệu từ các bảng liên quan qua {@code JdbcTemplate} và trả về {@code Map}.
     */
    public Map<String,Object> detail(long id,Principal p) {
        var actor=access.actor(p);
        var row=required(id);
        long employee=number(row,"employeeId");
        // Kiểm tra bảo mật: nếu không phải chủ đơn hoặc người duyệt theo cấp, buộc phải có quyền quản lý và thuộc phạm vi HR quản lý
        if(actor.employeeId()!=employee && (approvalStages==null||!approvalStages.canRead(employee,p))){
            access.manager(p);
            if("HR".equals(actor.role())) personnelScope.managedEmployee(employee);
        }
        if(approvalStages!=null)row.put("approvalStage",approvalStages.stage(id));
        if(leaveRules!=null)row.put("evidenceReference",leaveRules.evidence(id));
        if(notice!=null&&"NGHI_VIEC".equals(row.get("requestType")))row.put("noticeWarning",notice.warning(number(row,"employeeId"),Instant.parse(row.get("submittedAt").toString()).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate(),LocalDate.parse(row.get("requestedLastWorkingDate").toString())));
        // Kiểm tra tồn tại bảng quyết định thôi việc (tùy theo phiên bản migration) trước khi ghép số/loại quyết định
        if(jdbc.queryForObject("SELECT CASE WHEN OBJECT_ID('dbo.personnel_termination_decisions') IS NULL THEN 0 ELSE 1 END",Integer.class)==1){var decisions=jdbc.queryForList("SELECT decision_type AS decisionType,decision_number AS decisionNumber FROM dbo.personnel_termination_decisions WHERE request_id=?",id);if(!decisions.isEmpty())row.putAll(decisions.get(0));}
        // Truy vấn chi tiết số giờ phép đã phân bổ vào từng ca làm việc của nhân viên
        row.put("allocations", jdbc.queryForList("""
            SELECT a.allocation_id AS allocationId, a.schedule_id AS scheduleId,
                   a.entitlement_id AS entitlementId, a.charged_hours AS chargedHours,
                   CONVERT(char(10), s.work_date, 23) AS workDate,
                   CONVERT(varchar(19), s.planned_start, 126) AS plannedStart,
                   CONVERT(varchar(19), s.planned_end, 126) AS plannedEnd,
                   w.shift_code AS shiftCode, w.shift_name AS shiftName
            FROM dbo.g2_leave_allocations a
            LEFT JOIN dbo.work_schedules s ON s.schedule_id = a.schedule_id
            LEFT JOIN dbo.work_shifts w ON w.shift_id = s.shift_id
            WHERE a.request_id = ?
            ORDER BY s.work_date, s.planned_start, a.allocation_id
            """, id));
        cancellationInfo(row,p);
        row.put("history",jdbc.queryForList("SELECT l.audit_id auditId,l.action,ac.username actor,CONVERT(varchar(23),l.occurred_at,126)+'Z' occurredAt,l.reason FROM dbo.audit_logs l LEFT JOIN dbo.accounts ac ON ac.account_id=l.actor_account_id WHERE l.target_table='employee_requests' AND l.target_record_key=? ORDER BY l.occurred_at DESC,l.audit_id DESC",Long.toString(id)));
        return row;
    }
    /**
     * Chức năng: Lấy danh sách đơn từ phân trang theo chế độ cá nhân hoặc quản lý (không lọc theo mã nhân viên cụ thể).
     * Đầu vào: {@code mine} cờ xem đơn của chính mình, {@code status} trạng thái, {@code type} loại đơn, {@code page}/{@code size} phân trang, {@code p} người dùng hiện tại.
     * Xử lý & Kết quả: Gọi hàm nạp chồng {@code list(..., null)} và trả về {@code Page<Map<String, Object>>}.
     */
    public Page<Map<String,Object>> list(boolean mine,String status,String type,int page,int size,Principal p) {
        return list(mine,status,type,page,size,p,null);
    }
    /**
     * Chức năng: Lấy danh sách đơn từ có phân trang và lọc theo phạm vi quyền hạn, trạng thái, loại đơn và nhân viên.
     * Đầu vào: {@code mine}, {@code status}, {@code type}, {@code page}, {@code size}, {@code p}, và {@code employeeId} (tùy chọn).
     * Xử lý & Kết quả: Dựng điều kiện lọc qua {@code listScope}, đếm tổng và truy vấn phân trang qua {@code JdbcTemplate}, gắn thêm {@code cancellationInfo} và trả về {@code PageImpl}.
     */
    public Page<Map<String,Object>> list(boolean mine,String status,String type,int page,int size,Principal p,Long employeeId) {
        var filter=listScope(mine,status,type,p,employeeId);
        var pageable=PagingUtils.create(page,size,Sort.unsorted());
        String where=filter.where();var args=new ArrayList<Object>(filter.args());
        long total=jdbc.queryForObject("SELECT COUNT_BIG(*) FROM dbo.employee_requests r LEFT JOIN dbo.employee_request_withdrawals w ON w.request_id=r.request_id"+where,Long.class,args.toArray());
        args.add(pageable.getOffset());args.add(pageable.getPageSize());
        var rows=jdbc.queryForList(SELECT+where+" ORDER BY r.submitted_at DESC,r.request_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",args.toArray());
        for(var row:rows)cancellationInfo(row,p);
        return new PageImpl<>(rows,pageable,total);
    }
    /**
     * Record nội bộ đóng gói mệnh đề SQL {@code WHERE} và danh sách tham số truyền vào câu truy vấn danh sách đơn.
     * Gồm {@code where} (chuỗi điều kiện SQL) và {@code args} (danh sách giá trị bind parameter).
     */
    private record ListScope(String where,List<Object> args) {}
    /**
     * Chức năng: Xây dựng điều kiện lọc SQL và kiểm tra quyền truy cập danh sách đơn từ.
     * Đầu vào: {@code mine} (chế độ cá nhân/quản lý), {@code status}, {@code type}, {@code p}, {@code employeeId}.
     * Xử lý & Kết quả: Xác thực vai trò ({@code actor}/{@code manager}), kiểm tra giá trị hợp lệ của trạng thái/loại đơn, giới hạn phạm vi nhân viên của HR và trả về {@code ListScope}.
     */
    private ListScope listScope(boolean mine,String status,String type,Principal p,Long employeeId) {
        var actor=mine?access.actor(p):access.manager(p);
        if(status!=null&&!Set.of("CHO_DUYET","DA_DUYET","TU_CHOI","DA_HUY").contains(status)) throw PersonnelWorkflowSupport.bad("Trạng thái không hợp lệ");
        if(type!=null&&!Set.of("NGHI_PHEP","NGHI_VIEC").contains(type)) throw PersonnelWorkflowSupport.bad("Loại đơn không hợp lệ");
        // Mệnh đề lọc linh hoạt: quy đổi đơn nghỉ phép đã rút thành DA_HUY và ẩn đơn đã rút trừ khi xem cá nhân hoặc lọc DA_HUY
        String where=" WHERE r.request_type IN ('NGHI_PHEP','NGHI_VIEC') AND (?=0 OR r.employee_id=?) AND (? IS NULL OR (CASE WHEN r.request_type='NGHI_PHEP' AND w.request_id IS NOT NULL THEN 'DA_HUY' ELSE r.status END)=?) AND (? IS NULL OR r.request_type=?) AND (?=1 OR w.request_id IS NULL)";
        // Nếu HR xem danh sách quản lý thì chỉ được thấy đơn của nhân viên thuộc phạm vi phụ trách
        if(!mine && PersonnelScopeService.isHr()) where+=" AND "+personnelScope.sqlEmployees("r.employee_id");
        var args=new ArrayList<Object>(Arrays.asList(mine?1:0,actor.employeeId(),status,status,type,type,(mine||"DA_HUY".equals(status))?1:0));
        if(!mine && employeeId!=null){where+=" AND r.employee_id=?";args.add(employeeId);}
        return new ListScope(where,args);
    }
    /**
     * Chức năng: Đếm số lượng đơn nghỉ phép đang chờ duyệt thuộc phạm vi quản lý của người dùng hiện tại.
     * Đầu vào: {@code p} thông tin người dùng đang đăng nhập.
     * Xử lý & Kết quả: Dùng {@code listScope} với trạng thái {@code CHO_DUYET} và loại {@code NGHI_PHEP}, truy vấn {@code COUNT_BIG} trả về {@code long}.
     */
    public long pendingLeaveCount(Principal p) {
        var filter=listScope(false,"CHO_DUYET","NGHI_PHEP",p,null);
        return jdbc.queryForObject("SELECT COUNT_BIG(*) FROM dbo.employee_requests r LEFT JOIN dbo.employee_request_withdrawals w ON w.request_id=r.request_id"+filter.where(),Long.class,filter.args().toArray());
    }
    /**
     * Chức năng: Tạo bản ghi phần đầu (header) của đơn từ với mã đơn sinh ngẫu nhiên theo tiền tố {@code REQ-}.
     * Đầu vào: {@code employee} mã nhân viên, {@code type} loại đơn, {@code reason} lý do, {@code actor} mã tài khoản tạo.
     * Xử lý & Kết quả: Gọi hàm nạp chồng {@code header} kèm mã UUID và trả về {@code request_id} mới tạo.
     */
    private long header(long employee,String type,String reason,long actor) {
        return header(employee,type,reason,actor,"REQ-"+UUID.randomUUID());
    }
    /**
     * Chức năng: Chèn bản ghi phần đầu đơn từ vào bảng {@code employee_requests} và đăng ký luồng cấp duyệt ban đầu.
     * Đầu vào: {@code employee} mã nhân viên, {@code type} loại đơn, {@code reason} lý do, {@code actor} người tạo, {@code code} mã đơn duy nhất.
     * Xử lý & Kết quả: Chèn DB qua {@code JdbcTemplate}, lấy {@code request_id}, đăng ký qua {@code approvalStages.register} và trả về ID.
     */
    private long header(long employee,String type,String reason,long actor,String code){
        jdbc.update("INSERT dbo.employee_requests(employee_id,request_code,request_type,reason,submitted_at,created_by) VALUES(?,?,?,?,?,?)",
            employee,code,type,reason.trim(),support.utc(),actor);
        long id=jdbc.queryForObject("SELECT request_id FROM dbo.employee_requests WHERE request_code=?",Long.class,code);
        if(approvalStages!=null)approvalStages.register(id,employee);
        return id;
    }
    /**
     * Chức năng: Tạo và nộp đơn xin nghỉ phép (bao gồm cả nghỉ phép thông thường và bổ sung phép quá khứ).
     * Đầu vào: {@code input} thông tin đơn nghỉ phép, {@code p} người nộp đơn; {@code @Transactional} đảm bảo toàn vẹn khóa và lưu đơn.
     * Xử lý & Kết quả: Khóa nhân viên/timeline, kiểm tra nghiệp vụ thời gian/minh chứng/hạn mức, lưu header và chi tiết nghỉ phép, ghi audit, gửi thông báo và trả về thông tin đơn.
     */
    @Transactional
    public Map<String,Object> leave(Leave input,Principal p) {
        var actor=access.actor(p);support.lock();timeline.lockTimeline();
        lockEmployee(actor.employeeId());
        var now = support.localNow();
        if (input.leaveStart() == null || input.leaveEnd() == null)
            throw PersonnelWorkflowSupport.bad("Cần nhập thời gian nghỉ");
        boolean pastDate = input.leaveStart().toLocalDate().isBefore(now.toLocalDate());
        // Chặn nộp đơn nghỉ phép thường cho ngày quá khứ; bắt buộc chọn luồng bổ sung phép
        if (pastDate && !input.retroactive())
            throw PersonnelWorkflowSupport.bad("Ngày nghỉ đã qua. Hãy chọn Bổ sung phép.");
        // Bổ sung phép chỉ hợp lệ với khoảng thời gian bắt đầu trước hôm nay và đã kết thúc trước thời điểm hiện tại
        if (input.retroactive() && (!pastDate || input.leaveEnd().isAfter(now)))
            throw PersonnelWorkflowSupport.bad("Bổ sung phép chỉ dành cho khoảng nghỉ đã kết thúc và bắt đầu trước hôm nay.");
        validateLeave(actor.employeeId(),input.leaveTypeId(),input.leaveStart(),input.leaveEnd(),null);
        String leaveCode=jdbc.queryForObject("SELECT type_code FROM dbo.leave_types WHERE leave_type_id=?",String.class,input.leaveTypeId());
        // Nếu có tệp minh chứng hoặc thuộc loại nghỉ ốm, kiểm tra quyền sở hữu tệp minh chứng của người nộp
        if(input.evidenceReference()!=null&&!input.evidenceReference().isBlank()||leaveCode!=null&&java.util.Set.of("SICK","NGHI_OM","OM","PO").contains(leaveCode.toUpperCase(java.util.Locale.ROOT)))evidenceFiles.requireOwned(actor.accountId(),input.evidenceReference());
        if(leaveRules!=null)leaveRules.eligibility(actor.employeeId(),input.leaveTypeId(),input.evidenceReference(),input.leaveStart().toLocalDate());
        long id=header(actor.employeeId(),"NGHI_PHEP",input.reason(),actor.accountId(),leaveNumbers.next(input.leaveTypeId()));
        if(leaveRules!=null)leaveRules.evidence(id,input.evidenceReference());
        jdbc.update("INSERT dbo.leave_request_details(request_id,leave_type_id,leave_start,leave_end,created_by) VALUES(?,?,?,?,?)",
            id,input.leaveTypeId(),input.leaveStart(),input.leaveEnd(),actor.accountId());
        var result=required(id);support.audit(actor.accountId(),input.retroactive()?"LEAVE_REQUEST_RETROACTIVE_CREATE":"LEAVE_REQUEST_CREATE","employee_requests",id,input.reason(),null,result);notifyRequest(id,"SUBMITTED",actor.accountId());return result;
    }
    /**
     * Chức năng: Tạo và nộp đơn xin nghỉ việc của nhân viên đang làm việc.
     * Đầu vào: {@code input} chứa ngày làm việc cuối mong muốn và lý do, {@code p} người nộp đơn; {@code @Transactional} ghi dữ liệu an toàn.
     * Xử lý & Kết quả: Khóa nhân viên, kiểm tra ngày làm cuối không ở quá khứ và chưa có đơn nghỉ việc đang chờ, lưu đơn, ghi audit, gửi thông báo và trả về đơn mới tạo.
     */
    @Transactional
    public Map<String,Object> resign(Resignation input,Principal p) {
        var actor=access.actor(p);support.lock();timeline.lockTimeline();
        lockEmployee(actor.employeeId());
        if(input.requestedLastWorkingDate().isBefore(support.today())) throw PersonnelWorkflowSupport.bad("Ngày làm cuối không được ở quá khứ");
        // Kiểm tra trùng lặp: không cho phép nộp thêm khi đã có đơn nghỉ việc chờ duyệt hoặc đã duyệt nhưng chưa thực thi
        long duplicate=jdbc.queryForObject("""
            SELECT COUNT_BIG(*) FROM dbo.employee_requests r LEFT JOIN dbo.g2_resignation_executions x ON x.request_id=r.request_id
            WHERE r.employee_id=? AND r.request_type='NGHI_VIEC' AND (r.status='CHO_DUYET' OR (r.status='DA_DUYET' AND x.request_id IS NULL))
              AND NOT EXISTS(SELECT 1 FROM dbo.employee_request_withdrawals w WHERE w.request_id=r.request_id)
            """,Long.class,actor.employeeId());
        if(duplicate>0) throw PersonnelWorkflowSupport.conflict("Đã có đơn nghỉ việc chờ duyệt hoặc chờ hiệu lực");
        long id=header(actor.employeeId(),"NGHI_VIEC",input.reason(),actor.accountId());
        jdbc.update("INSERT dbo.resignation_request_details(request_id,requested_last_working_date,created_by) VALUES(?,?,?)",id,input.requestedLastWorkingDate(),actor.accountId());
        var result=required(id);support.audit(actor.accountId(),"RESIGNATION_REQUEST_CREATE","employee_requests",id,input.reason(),null,result);notifyRequest(id,"SUBMITTED",actor.accountId());return result;
    }
    /**
     * Chức năng: Khóa dòng bản ghi nhân viên trong DB để tránh xung đột đồng thời và xác nhận nhân viên vẫn đang làm việc.
     * Đầu vào: {@code employee} mã nhân viên cần khóa.
     * Xử lý & Kết quả: Thực thi {@code SELECT ... WITH(UPDLOCK,HOLDLOCK)}; ném lỗi nếu không tồn tại hoặc trạng thái khác {@code DANG_LAM}.
     */
    private void lockEmployee(long employee) {
        var rows=jdbc.queryForList("SELECT employment_status FROM dbo.employees WITH(UPDLOCK,HOLDLOCK) WHERE employee_id=?",String.class,employee);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Không tìm thấy nhân viên");
        if(!"DANG_LAM".equals(rows.get(0))) throw PersonnelWorkflowSupport.conflict("Nhân viên đã nghỉ việc");
    }
    /**
     * Chức năng: Kiểm tra điều kiện tiên quyết trước khi duyệt hoặc từ chối một đơn từ đang chờ xử lý.
     * Đầu vào: {@code row} dữ liệu đơn hiện tại, {@code actor} thông tin người phê duyệt.
     * Xử lý & Kết quả: Kiểm tra phạm vi quản lý của HR, cấm tự duyệt đơn của chính mình và đảm bảo đơn đang {@code CHO_DUYET} chưa bị rút.
     */
    private void pending(Map<String,Object> row,PersonnelAccessService.Actor actor) {
        long employee=number(row,"employeeId");
        // Đảm bảo nhân viên nộp đơn nằm trong phạm vi quản lý nếu người xử lý có vai trò HR
        if("HR".equals(actor.role())) personnelScope.managedEmployee(employee);
        // Ngăn chặn tự phê duyệt hoặc tự từ chối đơn của chính mình
        if(employee==actor.employeeId()) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Không được tự duyệt/từ chối đơn");
        if(!"CHO_DUYET".equals(row.get("status"))||row.get("withdrawnAt")!=null) throw PersonnelWorkflowSupport.conflict("Đơn đã được xử lý hoặc đã rút");
    }
    /**
     * Chức năng: Cho phép chính người nộp rút lại đơn nghỉ phép hoặc đơn nghỉ việc đang ở trạng thái chờ duyệt.
     * Đầu vào: {@code id} mã đơn, {@code input} lý do rút đơn, {@code p} người thực hiện; {@code @Transactional} đảm bảo ghi nhận rút đơn và audit đồng bộ.
     * Xử lý & Kết quả: Phân nhánh riêng cho đơn nghỉ phép chờ duyệt ({@code withdrawPendingLeave}); với đơn nghỉ việc thì kiểm tra chính chủ và lưu vào bảng {@code employee_request_withdrawals}.
     */
    @Transactional
    public Map<String,Object> withdraw(long id,Rejection input,Principal p) {
        var actor=access.actor(p);support.lock();var before=required(id);
        if("NGHI_PHEP".equals(before.get("requestType")) && !"CHO_DUYET".equals(before.get("status"))) throw PersonnelWorkflowSupport.conflict("Chỉ được rút đơn nghỉ phép đang chờ xử lý");
        if("NGHI_PHEP".equals(before.get("requestType"))) return withdrawPendingLeave(id, input, p, before);
        // Bảo mật: chỉ nhân viên tạo đơn mới được quyền rút đơn nghỉ việc của mình
        if(actor.employeeId()!=number(before,"employeeId"))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Chỉ người nộp được rút đơn của mình");
        if(!"CHO_DUYET".equals(before.get("status"))||before.get("withdrawnAt")!=null)throw PersonnelWorkflowSupport.conflict("Chỉ được rút đơn đang chờ và chưa rút");
        jdbc.update("INSERT dbo.employee_request_withdrawals(request_id,withdrawn_by,withdrawn_at,reason) VALUES(?,?,?,?)",id,actor.accountId(),support.utc(),input.reason().trim());
        var after=required(id);support.audit(actor.accountId(),"REQUEST_WITHDRAW","employee_requests",id,input.reason(),before,after);return after;
    }
    /**
     * Chức năng: Từ chối đơn nghỉ phép hoặc đơn nghỉ việc đang chờ duyệt.
     * Đầu vào: {@code id} mã đơn, {@code input} lý do từ chối, {@code p} người phê duyệt; {@code @Transactional}.
     * Xử lý & Kết quả: Kiểm tra quyền {@code approver} và trạng thái chờ duyệt, cập nhật trạng thái {@code TU_CHOI} qua {@code process}, ghi audit và gửi thông báo.
     */
    @Transactional
    public Map<String,Object> reject(long id,Rejection input,Principal p) {
        var actor=access.approver(p);support.lock();var before=required(id);pending(before,actor);
        process(id,"TU_CHOI",actor.accountId(),input.reason().trim());
        var after=required(id);support.audit(actor.accountId(),"REQUEST_REJECT","employee_requests",id,input.reason(),before,after);notifyRequest(id,"REJECTED",actor.accountId());return after;
    }
    /**
     * Chức năng: Phê duyệt cuối đối với đơn nghỉ phép (phân bổ trừ giờ phép) hoặc đơn nghỉ việc (chốt ngày làm việc cuối).
     * Đầu vào: {@code id} mã đơn, {@code input} thông tin quyết định duyệt (ghi chú, ngày làm cuối), {@code p} người duyệt; {@code @Transactional}.
     * Xử lý & Kết quả: Xác nhận quyền duyệt cuối, kiểm tra lại điều kiện/hạn mức phép hoặc ràng buộc bàn giao nghỉ việc, cập nhật {@code DA_DUYET}, ghi audit và thông báo.
     */
    @Transactional
    public Map<String,Object> approve(long id,Decision input,Principal p) {
        var actor=access.approver(p);support.lock();timeline.lockTimeline();
        var before=required(id);pending(before,actor);long employee=number(before,"employeeId");
        // Đảm bảo các cấp duyệt trung gian (nếu có) đã hoàn tất trước khi duyệt cuối
        if(approvalStages!=null)approvalStages.requireFinalApproval(id,employee,actor.accountId());
        lockEmployee(employee);
        if("NGHI_PHEP".equals(before.get("requestType"))) {
            if(input.approvedLastWorkingDate()!=null) throw PersonnelWorkflowSupport.bad("Đơn phép không có ngày nghỉ việc");
            long type=number(before,"leaveTypeId");
            var start=LocalDateTime.parse(before.get("leaveStart").toString());var end=LocalDateTime.parse(before.get("leaveEnd").toString());
            if(leaveRules!=null) leaveRules.eligibility(employee,type,leaveRules.evidence(id),start.toLocalDate());
            var charges=validateLeave(employee,type,start,end,id);
            // Ghi nhận từng khoản phân bổ giờ nghỉ theo ca làm việc và quỹ phép tương ứng
            for(var c:charges) jdbc.update("INSERT dbo.g2_leave_allocations(request_id,schedule_id,entitlement_id,charged_hours) VALUES(?,?,?,?)",
                id,c.schedule(),c.entitlement(),c.hours());
        } else {
            LocalDate last=input.approvedLastWorkingDate()==null?LocalDate.parse(before.get("requestedLastWorkingDate").toString()):input.approvedLastWorkingDate();
            if(last.isBefore(support.today())) throw PersonnelWorkflowSupport.bad("Ngày làm cuối được duyệt không được ở quá khứ");
            // Kiểm tra các ràng buộc bàn giao/nghỉ việc trước khi phê duyệt ngày làm việc cuối
            checkResignation(employee,last);
            jdbc.update("UPDATE dbo.resignation_request_details SET approved_last_working_date=?,updated_at=?,updated_by=? WHERE request_id=?",last,support.utc(),actor.accountId(),id);
        }
        process(id,"DA_DUYET",actor.accountId(),null);
        var after=required(id);support.audit(actor.accountId(),"REQUEST_APPROVE","employee_requests",id,input.note(),before,after);notifyRequest(id,"APPROVED",actor.accountId());return after;
    }
    /**
     * Chức năng: Kiểm tra mức độ sẵn sàng bàn giao và điều kiện duyệt cuối cho đơn nghỉ việc trước khi HR ra quyết định.
     * Đầu vào: {@code id} mã đơn nghỉ việc, {@code proposed} ngày làm cuối dự kiến (tùy chọn), {@code p} người kiểm tra.
     * Xử lý & Kết quả: Kiểm tra quyền {@code approver}, phạm vi quản lý, gọi {@code exitGuard.inspect} phát hiện các vướng mắc (chấm công/bàn giao/công nợ) và trả về {@code ResignationReadinessDTO}.
     */
    public com.hrm.dto.ResignationReadinessDTO resignationReadiness(long id,LocalDate proposed,Principal p){
        var actor=access.approver(p);var row=required(id);long employee=number(row,"employeeId");
        personnelScope.managedEmployee(employee);
        if(actor.employeeId()==employee)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Không được tự duyệt đơn nghỉ việc");
        if(!"NGHI_VIEC".equals(row.get("requestType")))throw PersonnelWorkflowSupport.bad("Chỉ kiểm tra bàn giao cho đơn nghỉ việc");
        LocalDate last=proposed!=null?proposed:LocalDate.parse(Objects.toString(row.get("approvedLastWorkingDate"),row.get("requestedLastWorkingDate").toString()));
        if(last.isBefore(support.today()))throw PersonnelWorkflowSupport.bad("Ngày làm cuối được duyệt không được ở quá khứ");
        var person=jdbc.queryForMap("SELECT employee_code,full_name,employment_status FROM dbo.employees WHERE employee_id=?",employee);
        String blocker=approvalStages==null?null:approvalStages.finalApprovalBlocker(id,employee);
        if(!"CHO_DUYET".equals(row.get("status"))||row.get("withdrawnAt")!=null)blocker="Đơn không còn ở trạng thái chờ duyệt cuối";
        if(!"DANG_LAM".equals(person.get("employment_status")))blocker="Nhân viên đã nghỉ việc";
        // Quét các vấn đề tồn đọng trước khi nghỉ việc để hiển thị cảnh báo cho HR
        var issues=exitGuard.inspect(employee,last);
        boolean ready=blocker==null&&issues.isEmpty();
        return new com.hrm.dto.ResignationReadinessDTO(id,employee,person.get("employee_code").toString(),person.get("full_name").toString(),last,ready,
            blocker!=null?blocker:ready?"Đã đủ điều kiện kiểm tra để HR duyệt cuối":"Cần xử lý các dữ liệu bên dưới trước khi duyệt cuối",issues);
    }
    /**
     * Chức năng: Cho phép cấp phê duyệt hủy đơn nghỉ phép đã được duyệt nhưng chưa bắt đầu.
     * Đầu vào: {@code id} mã đơn nghỉ phép, {@code input} lý do hủy, {@code p} người phê duyệt; {@code @Transactional}.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý, đảm bảo đơn chưa bắt đầu và kỳ công chưa bị khóa qua {@code leaveRules.requireMutable}, lưu bản ghi hủy và audit.
     */
    @Transactional
    public Map<String,Object> cancelApproved(long id,Rejection input,Principal p){
        var actor=access.approver(p);support.lock();timeline.lockTimeline();var before=required(id);
        long employee=number(before,"employeeId");personnelScope.employee(employee,false);
        if(!"NGHI_PHEP".equals(before.get("requestType"))||!"DA_DUYET".equals(before.get("status"))||before.get("withdrawnAt")!=null)throw PersonnelWorkflowSupport.conflict("Chỉ được hủy đơn nghỉ phép đã duyệt và chưa hủy");
        var start=LocalDateTime.parse(before.get("leaveStart").toString());var end=LocalDateTime.parse(before.get("leaveEnd").toString());
        // Không cho phép hủy trực tiếp nếu thời gian nghỉ đã bắt đầu
        if(!start.isAfter(support.localNow()))throw PersonnelWorkflowSupport.conflict("Đơn đã bắt đầu; cần quy trình điều chỉnh riêng");
        leaveRules.requireMutable(employee,start,end);
        jdbc.update("INSERT dbo.employee_request_withdrawals(request_id,withdrawn_by,withdrawn_at,reason) VALUES(?,?,?,?)",id,actor.accountId(),support.utc(),input.reason().trim());
        var after=required(id);support.audit(actor.accountId(),"LEAVE_APPROVAL_CANCEL","employee_requests",id,input.reason(),before,after);return after;
    }
    /**
     * Chức năng: Xử lý rút đơn nghỉ phép đang chờ duyệt theo yêu cầu của chính nhân viên nộp đơn.
     * Đầu vào: {@code id} mã đơn, {@code input} lý do rút, {@code p} người thực hiện, {@code before} trạng thái đơn trước khi rút.
     * Xử lý & Kết quả: Kiểm tra chính chủ, lý do hợp lệ và chưa có cấp duyệt nào xử lý qua {@code pendingLeaveWithdrawalBlocker}, lưu rút đơn, ghi audit và cập nhật {@code cancellationInfo}.
     */
    private Map<String,Object> withdrawPendingLeave(long id, Rejection input, Principal p, Map<String,Object> before) {
        var actor = access.actor(p);
        if (actor.employeeId() != number(before, "employeeId"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ người nộp được rút đơn của mình");
        if (input == null || input.reason() == null || input.reason().isBlank() || input.reason().length() > 1000)
            throw PersonnelWorkflowSupport.bad("Nhập lý do rút đơn, tối đa 1000 ký tự.");
        String blocker = pendingLeaveWithdrawalBlocker(before);
        if (blocker != null) throw PersonnelWorkflowSupport.conflict(blocker);
        jdbc.update("INSERT dbo.employee_request_withdrawals(request_id,withdrawn_by,withdrawn_at,reason) VALUES(?,?,?,?)",
                id, actor.accountId(), support.utc(), input.reason().trim());
        var after = required(id);
        support.audit(actor.accountId(), "REQUEST_WITHDRAW", "employee_requests", id, input.reason().trim(), before, after);
        cancellationInfo(after,p);
        return after;
    }

    /**
     * Chức năng: Kiểm tra lý do chặn không cho rút đơn nghỉ phép đang chờ duyệt (đã rút hoặc đã có cấp trên quyết định).
     * Đầu vào: {@code row} dữ liệu đơn nghỉ phép.
     * Xử lý & Kết quả: Kiểm tra cột {@code withdrawnAt}, {@code processedAt} và trạng thái cấp duyệt qua {@code approvalStages}; trả về thông báo chặn hoặc {@code null} nếu được phép rút.
     */
    private String pendingLeaveWithdrawalBlocker(Map<String,Object> row) {
        if (row.get("withdrawnAt") != null) return "Đơn đã được rút.";
        if (row.get("processedAt") != null) return "Cấp trên đã xử lý đơn; không thể rút.";
        if (approvalStages != null) {
            var stage = approvalStages.stage(number(row,"requestId"));
            // Nếu cấp duyệt trung gian đã ra quyết định thì nhân viên không thể tự rút đơn nữa
            if (stage != null && (stage.get("decidedAt") != null
                    || Set.of("APPROVED", "REJECTED").contains(Objects.toString(stage.get("stageStatus"), ""))))
                return "Cấp trên đã xử lý đơn; không thể rút.";
        }
        return null;
    }

    /**
     * Chức năng: Xác định xem người dùng hiện tại có bị chặn hủy/rút đơn nghỉ phép hay không và trả về lý do chặn.
     * Đầu vào: {@code row} dữ liệu đơn, {@code p} người đang thao tác.
     * Xử lý & Kết quả: Kiểm tra phân quyền (chủ đơn, ADMIN/HR, hoặc người có quyền đọc), kiểm tra quy tắc rút đơn chờ duyệt hoặc chính sách hủy qua {@code LeaveCancellationPolicy.blocker}.
     */
    private String cancellationBlocker(Map<String,Object> row,Principal p){
        var actor=access.actor(p);long employee=number(row,"employeeId");
        // Phân quyền hủy đơn khi người thao tác không phải chủ đơn
        if(actor.employeeId()!=employee){
            if(Set.of("ADMIN","HR").contains(actor.role())){access.approver(p);personnelScope.managedEmployee(employee);}
            else if(approvalStages==null||!approvalStages.canRead(employee,p))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Không có quyền hủy đơn của nhân viên này");
            else if("DA_DUYET".equals(row.get("status")))return "Đơn đã duyệt cuối: chủ đơn hoặc HR/ADMIN xử lý hủy";
        }
        if (actor.employeeId() == employee && "NGHI_PHEP".equals(row.get("requestType"))
                && "CHO_DUYET".equals(row.get("status"))) return pendingLeaveWithdrawalBlocker(row);
        Object start=row.get("leaveStart");
        return LeaveCancellationPolicy.blocker(Objects.toString(row.get("requestType"),""),Objects.toString(row.get("status"),""),row.get("withdrawnAt")!=null,start==null?null:LocalDateTime.parse(start.toString()),support.localNow());
    }
    /**
     * Chức năng: Gắn cờ {@code canCancelLeave} và thông điệp {@code cancelLeaveBlocker} vào dữ liệu đơn trả về cho giao diện.
     * Đầu vào: {@code row} bản ghi đơn từ, {@code p} người dùng hiện tại.
     * Xử lý & Kết quả: Gọi {@code cancellationBlocker}; nếu bị từ chối quyền ({@code ResponseStatusException}) thì ghi nhận lý do chặn thay vì làm lỗi API xem chi tiết/danh sách.
     */
    private void cancellationInfo(Map<String,Object> row,Principal p){
        String blocker;
        try{blocker=cancellationBlocker(row,p);}catch(ResponseStatusException denied){blocker=denied.getReason();}
        row.put("canCancelLeave",blocker==null);row.put("cancelLeaveBlocker",blocker==null?"":blocker);
    }
    /**
     * Chức năng: Thực hiện hủy đơn nghỉ phép (áp dụng cho cả đơn chờ duyệt của chủ đơn hoặc đơn đã duyệt còn hiệu lực hủy).
     * Đầu vào: {@code id} mã đơn, {@code input} lý do hủy bắt buộc, {@code p} người hủy; {@code @Transactional}.
     * Xử lý & Kết quả: Kiểm tra lý do, chuyển sang rút đơn nếu là chủ đơn đang chờ duyệt, ngược lại kiểm tra {@code cancellationBlocker}, khóa nhân viên, kiểm tra kỳ công chưa khóa và lưu bản ghi hủy.
     */
    @Transactional
    public Map<String,Object> cancelLeave(long id,Rejection input,Principal p){
        var actor=access.actor(p);
        if(input.reason()==null||input.reason().isBlank()||input.reason().length()>1000)throw PersonnelWorkflowSupport.bad("Bắt buộc lý do hủy tối đa 1000 ký tự");
        support.lock();timeline.lockTimeline();var before=required(id);
        if ("NGHI_PHEP".equals(before.get("requestType")) && "CHO_DUYET".equals(before.get("status"))
                && actor.employeeId() == number(before,"employeeId")) return withdrawPendingLeave(id,input,p,before);
        String blocker=cancellationBlocker(before,p);if(blocker!=null)throw PersonnelWorkflowSupport.conflict(blocker);
        long employee=number(before,"employeeId");lockEmployee(employee);
        // Với đơn đã duyệt, buộc kiểm tra kỳ tính công/lịch nghỉ vẫn còn cho phép chỉnh sửa trước khi hủy
        if("DA_DUYET".equals(before.get("status")))leaveRules.requireMutable(employee,LocalDateTime.parse(before.get("leaveStart").toString()),LocalDateTime.parse(before.get("leaveEnd").toString()));
        jdbc.update("INSERT dbo.employee_request_withdrawals(request_id,withdrawn_by,withdrawn_at,reason) VALUES(?,?,?,?)",id,actor.accountId(),support.utc(),input.reason().trim());
        var after=required(id);support.audit(actor.accountId(),"LEAVE_REQUEST_CANCEL","employee_requests",id,input.reason().trim(),before,after);cancellationInfo(after,p);return after;
    }
    /**
     * Chức năng: Cập nhật trạng thái xử lý đơn ({@code DA_DUYET} hoặc {@code TU_CHOI}) một cách nguyên tử chỉ khi đơn đang {@code CHO_DUYET}.
     * Đầu vào: {@code id} mã đơn, {@code status} trạng thái đích, {@code actor} người xử lý, {@code rejection} lý do từ chối (nếu có).
     * Xử lý & Kết quả: Dùng câu lệnh T-SQL {@code UPDATE ... OUTPUT ... WHERE status='CHO_DUYET'} để chống cập nhật đồng thời; ném lỗi xung đột nếu không cập nhật được đúng 1 dòng.
     */
    private void process(long id,String status,long actor,String rejection) {
        // Cập nhật có điều kiện kết hợp OUTPUT table variable để chống race condition giữa các giao dịch duyệt song song
        int updated=jdbc.queryForObject("""
            SET NOCOUNT ON;
            DECLARE @changed TABLE(request_id bigint);
            UPDATE dbo.employee_requests SET status=?,processed_by=?,processed_at=?,rejection_reason=?,updated_at=?,updated_by=?
            OUTPUT inserted.request_id INTO @changed
            WHERE request_id=? AND status='CHO_DUYET';
            SELECT COUNT(*) FROM @changed;
            SET NOCOUNT OFF;
            """,Integer.class,status,actor,support.utc(),rejection,support.utc(),actor,id);
        if(updated!=1) throw PersonnelWorkflowSupport.conflict("Đơn đã được xử lý bởi giao dịch khác");
    }
    /**
     * Record nội bộ biểu diễn một khoản trừ giờ phép gắn với ca làm việc ({@code schedule}), quỹ phép ({@code entitlement}) và số giờ ({@code hours}).
     */
    private record Charge(long schedule,Long entitlement,BigDecimal hours) {}
    /**
     * Chức năng: Kiểm tra toàn bộ điều kiện hợp lệ của khoảng thời gian nghỉ phép và tính toán chi tiết số giờ phép cần trừ theo từng ca làm việc.
     * Đầu vào: {@code employee} mã nhân viên, {@code type} loại nghỉ, {@code start}/{@code end} khung giờ nghỉ, {@code ignore} mã đơn bỏ qua khi kiểm tra trùng (lúc duyệt).
     * Xử lý & Kết quả: Kiểm tra quy tắc thời gian, chính sách trừ quỹ, trùng đơn, ngày làm cuối đã duyệt, khóa và tính giờ trên lịch ca làm việc, đối chiếu số dư quỹ phép rồi trả về danh sách {@code Charge}.
     */
    private List<Charge> validateLeave(long employee,long type,LocalDateTime start,LocalDateTime end,Long ignore) {
        if(leaveRules!=null){
            LocalDateTime submitted=ignore==null?null:LocalDateTime.ofInstant(Instant.parse(required(ignore).get("submittedAt").toString()),ZoneId.of("Asia/Ho_Chi_Minh"));
            leaveRules.validateTime(employee,type,start,end,submitted);
        }else if(start==null||end==null||!start.isBefore(end)||start.isBefore(support.localNow())) throw PersonnelWorkflowSupport.bad("Thời gian nghỉ phải ở tương lai và kết thúc sau bắt đầu");
        // Truy vấn chính sách để biết loại nghỉ có đang hoạt động và có trừ vào quỹ hạn mức phép hay không
        var policies=jdbc.queryForList("""
            SELECT p.consumes_entitlement FROM dbo.leave_types t JOIN dbo.g2_leave_policies p ON p.leave_type_id=t.leave_type_id
            WHERE t.leave_type_id=? AND t.is_active=1
            """,Boolean.class,type);
        if(policies.size()!=1) throw PersonnelWorkflowSupport.conflict("Loại nghỉ chưa hoạt động hoặc ADMIN chưa cấu hình chính sách trừ hạn mức");
        // Kiểm tra trùng thời gian với các đơn nghỉ phép đang chờ duyệt hoặc đã duyệt (chưa bị rút/hủy)
        long overlap=jdbc.queryForObject("""
            SELECT COUNT_BIG(*) FROM dbo.employee_requests r JOIN dbo.leave_request_details l ON l.request_id=r.request_id
            WHERE r.employee_id=? AND r.status IN ('CHO_DUYET','DA_DUYET') AND l.leave_start<? AND l.leave_end>?
              AND (? IS NULL OR r.request_id<>?)
              AND NOT EXISTS(SELECT 1 FROM dbo.employee_request_withdrawals w WHERE w.request_id=r.request_id)
            """,Long.class,employee,end,start,ignore,ignore);
        if(overlap>0) throw PersonnelWorkflowSupport.conflict("Trùng thời gian với đơn đang chờ hoặc đã duyệt");
        // Không cho phép xin nghỉ phép vượt quá ngày làm việc cuối của đơn nghỉ việc đã được duyệt
        var resigned=jdbc.queryForList("""
            SELECT d.approved_last_working_date FROM dbo.employee_requests r JOIN dbo.resignation_request_details d ON d.request_id=r.request_id
            WHERE r.employee_id=? AND r.status='DA_DUYET' AND NOT EXISTS(SELECT 1 FROM dbo.g2_resignation_executions done WHERE done.request_id=r.request_id) AND NOT EXISTS(SELECT 1 FROM dbo.employee_request_withdrawals cw WHERE cw.request_id=r.request_id) AND d.approved_last_working_date<?
            """,LocalDate.class,employee,end.minusNanos(1).toLocalDate());
        if(!resigned.isEmpty()) throw PersonnelWorkflowSupport.conflict("Thời gian nghỉ vượt ngày làm cuối đã duyệt");
        // Khóa các ca làm việc giao với khoảng xin nghỉ để tính số giờ thực tế cần nghỉ
        var schedules=jdbc.queryForList("""
            SELECT schedule_id,work_date,planned_start,planned_end,planned_break_minutes FROM dbo.work_schedules WITH(UPDLOCK,HOLDLOCK)
            WHERE cancelled_at IS NULL AND employee_id=? AND planned_start<? AND planned_end>? ORDER BY planned_start,schedule_id
            """,employee,end,start);
        if(schedules.isEmpty()) {
      String code=jdbc.queryForObject("SELECT type_code FROM dbo.leave_types WHERE leave_type_id=?",String.class,type);
      // Trường hợp nghỉ thai sản không trừ quỹ phép có thể không cần xếp lịch làm việc trước
      if(!policies.get(0)&&java.util.Set.of("MATERNITY","THAI_SAN").contains(code))return List.of();
      throw PersonnelWorkflowSupport.conflict("Chưa có lịch làm việc trong khoảng nghỉ");
    }
        var charges=new ArrayList<Charge>();var totals=new HashMap<Long,BigDecimal>();LocalDateTime previousEnd=null;
        // Duyệt từng ca làm việc để tính phần giao với khoảng xin nghỉ, trừ giờ nghỉ giữa ca và quy đổi sang giờ phép
        for(var row:schedules) {
            var a=((java.sql.Timestamp)row.get("planned_start")).toLocalDateTime();var b=((java.sql.Timestamp)row.get("planned_end")).toLocalDateTime();
            if(previousEnd!=null&&a.isBefore(previousEnd)) throw PersonnelWorkflowSupport.conflict("Lịch làm việc bị chồng thời gian, cần đối soát");previousEnd=b;
            var from=start.isAfter(a)?start:a;var to=end.isBefore(b)?end:b;
            int pause=((Number)row.get("planned_break_minutes")).intValue();
            if(leaveRules==null&&pause>0&&(from.isAfter(a)||to.isBefore(b))) throw PersonnelWorkflowSupport.conflict("Nghỉ một phần ca có giờ nghỉ giữa ca chưa xác định vị trí; chọn trọn ca hoặc chia lịch chính xác");
            long millis=leaveRules==null?Duration.between(from,to).toMillis()-pause*60000L:leaveRules.netMillis(((Number)row.get("schedule_id")).longValue(),a,b,from,to,pause);
            if(millis<=0) continue;
            BigDecimal hours=BigDecimal.valueOf(millis).divide(BigDecimal.valueOf(3600000),4,RoundingMode.HALF_UP);
            Long entitlement=null;
            // Nếu loại nghỉ có trừ hạn mức, khóa bản ghi quỹ phép phủ ngày làm việc đó và cộng dồn số giờ sẽ trừ
            if(policies.get(0)) {
                var date=((java.sql.Date)row.get("work_date")).toLocalDate();
                var limits=jdbc.queryForList("SELECT entitlement_id FROM dbo.leave_entitlements WITH(UPDLOCK,HOLDLOCK) WHERE employee_id=? AND leave_type_id=? AND period_start<=? AND period_end>?",Long.class,employee,type,date,date);
                if(limits.size()!=1) throw PersonnelWorkflowSupport.conflict("Phải có đúng một hạn mức phủ ngày làm việc "+date);
                entitlement=limits.get(0);totals.merge(entitlement,hours,BigDecimal::add);
            }
            charges.add(new Charge(((Number)row.get("schedule_id")).longValue(),entitlement,hours));
        }
        if(charges.isEmpty()) throw PersonnelWorkflowSupport.conflict("Khoảng nghỉ không có giờ làm việc có thể tính");
        if(leaveRules!=null){var maximum=leaveRules.get(type).maximumHours();if(maximum!=null&&charges.stream().map(Charge::hours).reduce(BigDecimal.ZERO,BigDecimal::add).compareTo(maximum)>0)throw PersonnelWorkflowSupport.conflict("Số giờ nghỉ vượt hạn mức mỗi đơn của loại nghỉ");}
        // Đối chiếu tổng giờ sắp trừ với số giờ phép còn lại của từng kỳ hạn mức
        for(var entry:totals.entrySet()) {
            BigDecimal granted=jdbc.queryForObject("SELECT entitled_hours FROM dbo.leave_entitlements WHERE entitlement_id=?",BigDecimal.class,entry.getKey());
            if(used(entry.getKey()).add(entry.getValue()).compareTo(granted)>0) throw PersonnelWorkflowSupport.conflict("Không đủ số giờ phép còn lại");
        }
        return charges;
    }
    /**
     * Chức năng: Tính tổng số giờ phép đã sử dụng của một bản ghi hạn mức phép (chỉ tính các đơn đã duyệt và chưa hủy).
     * Đầu vào: {@code entitlement} mã bản ghi hạn mức phép.
     * Xử lý & Kết quả: Cộng tổng {@code charged_hours} từ {@code g2_leave_allocations} qua {@code JdbcTemplate} và trả về {@code BigDecimal}.
     */
    public BigDecimal used(long entitlement) {
        return jdbc.queryForObject("""
            SELECT COALESCE(SUM(a.charged_hours),0) FROM dbo.g2_leave_allocations a JOIN dbo.employee_requests r ON r.request_id=a.request_id
            WHERE a.entitlement_id=? AND r.status='DA_DUYET' AND NOT EXISTS(SELECT 1 FROM dbo.employee_request_withdrawals cw WHERE cw.request_id=r.request_id)
            """,BigDecimal.class,entitlement);
    }
    /**
     * Chức năng: Lấy danh sách số dư quỹ phép (được cấp, đã dùng, còn lại) của một nhân viên theo từng kỳ.
     * Đầu vào: {@code employee} mã nhân viên, {@code p} người yêu cầu xem.
     * Xử lý & Kết quả: Kiểm tra quyền chính chủ hoặc quản lý và phạm vi HR, truy vấn tổng hợp bằng {@code OUTER APPLY} và trả về danh sách {@code Map}.
     */
    public List<Map<String,Object>> balances(long employee,Principal p) {
        access.ownerOrManager(p,employee);
        personnelScope.employee(employee,true);
        return jdbc.queryForList("""
            SELECT e.entitlement_id AS entitlementId,e.leave_type_id AS leaveTypeId,
              CONVERT(varchar(10),e.period_start,23) AS periodStart,CONVERT(varchar(10),e.period_end,23) AS periodEnd,
              e.entitled_hours AS entitledHours,COALESCE(u.hours,0) AS usedHours,e.entitled_hours-COALESCE(u.hours,0) AS remainingHours
            FROM dbo.leave_entitlements e OUTER APPLY (
              SELECT SUM(a.charged_hours) AS hours FROM dbo.g2_leave_allocations a JOIN dbo.employee_requests r ON r.request_id=a.request_id
              WHERE a.entitlement_id=e.entitlement_id AND r.status='DA_DUYET' AND NOT EXISTS(SELECT 1 FROM dbo.employee_request_withdrawals cw WHERE cw.request_id=r.request_id)) u
            WHERE e.employee_id=? ORDER BY e.period_start DESC,e.entitlement_id DESC
            """,employee);
    }
    /**
     * Chức năng: Kiểm tra các điều kiện ràng buộc trước khi duyệt hoặc thực thi nghỉ việc của nhân viên.
     * Đầu vào: {@code employee} mã nhân viên, {@code last} ngày làm việc cuối.
     * Xử lý & Kết quả: Ủy quyền sang {@code exitGuard.check} để xác thực không còn vướng mắc chặn thôi việc.
     */
    private void checkResignation(long employee,LocalDate last) { exitGuard.check(employee,last); }
    /**
     * Chức năng: Lập quyết định thôi việc trực tiếp từ phía quản lý/HR (không qua bước nhân viên tự nộp đơn).
     * Đầu vào: {@code employee} mã nhân viên thôi việc, {@code input} thông tin ngày làm cuối/loại và số quyết định, {@code p} người ra quyết định; {@code @Transactional}.
     * Xử lý & Kết quả: Kiểm tra quyền quản lý, không cho tự ra quyết định với chính mình, kiểm tra ràng buộc nghỉ việc/trùng đơn, tạo và duyệt luôn đơn {@code EXIT-...}, lưu quyết định thôi việc và thực thi ngay nếu ngày làm cuối đã qua.
     */
    @Transactional
    public Map<String,Object> directTermination(long employee,com.hrm.dto.DirectTerminationRequest input,Principal p){
        var actor=access.manager(p);personnelScope.employee(employee,false);
        // Bảo mật: không cho phép tự ra quyết định thôi việc cho chính tài khoản của mình
        if(actor.employeeId()==employee)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Không được tự ra quyết định thôi việc");
        support.lock();timeline.lockTimeline();lockEmployee(employee);
        if(jdbc.queryForObject("SELECT CASE WHEN OBJECT_ID('dbo.personnel_termination_decisions') IS NULL THEN 0 ELSE 1 END",Integer.class)!=1)throw PersonnelWorkflowSupport.conflict("Cần migration 008 để lưu quyết định thôi việc");
        if(input.lastWorkingDate()==null||input.reason()==null||input.reason().isBlank()||input.decisionType()==null||input.decisionNumber()==null||input.decisionNumber().isBlank())throw PersonnelWorkflowSupport.bad("Cần lý do, ngày làm cuối, loại và số quyết định");
        checkResignation(employee,input.lastWorkingDate());
        long pending=jdbc.queryForObject("SELECT COUNT_BIG(*) FROM dbo.employee_requests r LEFT JOIN dbo.g2_resignation_executions x ON x.request_id=r.request_id WHERE r.employee_id=? AND r.request_type='NGHI_VIEC' AND (r.status='CHO_DUYET' OR (r.status='DA_DUYET' AND x.request_id IS NULL)) AND NOT EXISTS(SELECT 1 FROM dbo.employee_request_withdrawals w WHERE w.request_id=r.request_id)",Long.class,employee);
        if(pending>0)throw PersonnelWorkflowSupport.conflict("Đã có đơn/quyết định nghỉ việc chưa hoàn tất; cần xử lý trước");
        String code="EXIT-"+UUID.randomUUID();
        jdbc.update("INSERT dbo.employee_requests(employee_id,request_code,request_type,reason,submitted_at,created_by) VALUES(?,?,'NGHI_VIEC',?,?,?)",employee,code,input.reason().trim(),support.utc(),actor.accountId());
        long id=jdbc.queryForObject("SELECT request_id FROM dbo.employee_requests WHERE request_code=?",Long.class,code);
        jdbc.update("INSERT dbo.resignation_request_details(request_id,requested_last_working_date,approved_last_working_date,created_by) VALUES(?,?,?,?)",id,input.lastWorkingDate(),input.lastWorkingDate(),actor.accountId());
        process(id,"DA_DUYET",actor.accountId(),null);
        jdbc.update("INSERT dbo.personnel_termination_decisions(request_id,decision_type,decision_number,created_by) VALUES(?,?,?,?)",id,input.decisionType().name(),input.decisionNumber().trim(),actor.accountId());
        support.audit(actor.accountId(),"EMPLOYEE_TERMINATION_DECISION","employee_requests",id,input.reason(),null,input);
        // Nếu ngày làm cuối đã qua thì thực thi chấm dứt hợp đồng/tài khoản ngay trong cùng giao dịch
        if(input.lastWorkingDate().isBefore(support.today()))execute(id,actor.accountId());
        return required(id);
    }
    /**
     * Chức năng: Thực thi hiệu lực nghỉ việc khi đã qua ngày làm việc cuối được duyệt (đóng phân công, đổi trạng thái nhân viên, vô hiệu hóa tài khoản).
     * Đầu vào: {@code id} mã đơn nghỉ việc đã duyệt, {@code actor} mã tài khoản thực thi (hoặc null nếu chạy batch tự động); {@code @Transactional}.
     * Xử lý & Kết quả: Chốt ngày hết hiệu lực phân công hiện tại, chuyển nhân viên sang {@code DA_NGHI}, khóa tài khoản kèm tăng {@code token_version} để thu hồi JWT cũ, lưu lịch sử thực thi và audit.
     */
    /** Invoked after the approved last working day, never at approval time. */
    @Transactional
    public Map<String,Object> execute(long id,Long actor) {
        support.lock();timeline.lockTimeline();var before=required(id);
        if(!"NGHI_VIEC".equals(before.get("requestType"))||!"DA_DUYET".equals(before.get("status"))) throw PersonnelWorkflowSupport.conflict("Chỉ thực thi đơn nghỉ việc đã duyệt");
        if(before.get("executedAt")!=null) return before;
        LocalDate last=LocalDate.parse(before.get("approvedLastWorkingDate").toString());
        if(!last.isBefore(support.today())) throw PersonnelWorkflowSupport.conflict("Chưa qua ngày làm cuối được duyệt");
        long employee=number(before,"employeeId");lockEmployee(employee);checkResignation(employee,last);
        // Tìm đúng một phân công công việc đang có hiệu lực tại ngày làm việc cuối của nhân viên
        var rows=jdbc.queryForList("""
            SELECT assignment_id FROM dbo.employee_assignments WHERE employee_id=? AND effective_from<=?
              AND (effective_to IS NULL OR effective_to>?)
            """,Long.class,employee,last,last);
        if(rows.size()!=1) throw PersonnelWorkflowSupport.conflict("Phải có đúng một phân công vào ngày làm cuối");
        jdbc.update("UPDATE dbo.employee_assignments SET effective_to=?,updated_at=?,updated_by=? WHERE assignment_id=?",last.plusDays(1),support.utc(),actor,rows.get(0));
        jdbc.update("UPDATE dbo.employees SET employment_status='DA_NGHI',termination_date=?,updated_at=?,updated_by=? WHERE employee_id=?",last,support.utc(),actor,employee);
        // Khóa tài khoản và tăng token_version để vô hiệu hóa toàn bộ JWT cũ nếu tài khoản được mở lại sau này
        // Match direct termination: reopening an account must never revive an old JWT.
        jdbc.update("UPDATE dbo.accounts SET is_active=0,token_version=COALESCE(token_version,0)+1,updated_at=?,updated_by=? WHERE employee_id=?",support.utc(),actor,employee);
        jdbc.update("INSERT dbo.g2_resignation_executions(request_id,last_working_date,executed_at) VALUES(?,?,?)",id,last,support.utc());
        var after=required(id);support.audit(actor,"RESIGNATION_EXECUTE","employee_requests",id,"Áp dụng ngày làm cuối đã duyệt",before,after);return after;
    }
    /**
     * Chức năng: Lấy tối đa 100 mã đơn nghỉ việc đã duyệt, đã qua ngày làm cuối nhưng chưa thực thi (dùng cho tiến trình quét định kỳ).
     * Đầu vào: {@code afterId} mốc {@code request_id} để phân trang kiểu con trỏ (keyset pagination).
     * Xử lý & Kết quả: Truy vấn {@code TOP(100)} các đơn đến hạn thực thi qua {@code JdbcTemplate} và trả về danh sách {@code Long}.
     */
    public List<Long> due(long afterId) {
        return jdbc.queryForList("""
            SELECT TOP(100) r.request_id FROM dbo.employee_requests r JOIN dbo.resignation_request_details d ON d.request_id=r.request_id
            LEFT JOIN dbo.g2_resignation_executions x ON x.request_id=r.request_id
            WHERE r.status='DA_DUYET' AND d.approved_last_working_date<? AND x.request_id IS NULL AND r.request_id>?
            ORDER BY r.request_id
            """,Long.class,support.today(),afterId);
    }
    /**
     * Chức năng: Cấu hình chính sách trừ hay không trừ hạn mức phép cho một loại nghỉ phép (chỉ dành cho ADMIN).
     * Đầu vào: {@code type} mã loại nghỉ, {@code input} cấu hình {@code Policy}, {@code p} tài khoản quản trị; {@code @Transactional}.
     * Xử lý & Kết quả: Kiểm tra quyền ADMIN, cấm thay đổi chính sách nếu loại nghỉ đã phát sinh đơn, cập nhật hoặc chèn mới vào {@code g2_leave_policies} và ghi audit.
     */
    @Transactional
    public void policy(long type,Policy input,Principal p) {
        var actor=access.admin(p);support.lock();
        if(jdbc.queryForObject("SELECT COUNT(*) FROM dbo.leave_types WHERE leave_type_id=?",Integer.class,type)==0) throw new ResourceNotFoundException("Không tìm thấy loại nghỉ");
        var before=jdbc.queryForList("SELECT consumes_entitlement FROM dbo.g2_leave_policies WHERE leave_type_id=?",Boolean.class,type);
        if(before.size()==1&&before.get(0).equals(input.consumesEntitlement())) return;
        // Bảo toàn lịch sử: không cho sửa chính sách trừ quỹ khi loại nghỉ này đã có đơn phát sinh
        if(jdbc.queryForObject("SELECT COUNT(*) FROM dbo.leave_request_details WHERE leave_type_id=?",Integer.class,type)>0)
            throw PersonnelWorkflowSupport.conflict("Loại nghỉ đã có đơn; tạo loại mới khi đổi chính sách");
        jdbc.update("""
            UPDATE dbo.g2_leave_policies SET consumes_entitlement=?,updated_at=?,updated_by=? WHERE leave_type_id=?;
            IF @@ROWCOUNT=0 INSERT dbo.g2_leave_policies(leave_type_id,consumes_entitlement,updated_at,updated_by) VALUES(?,?,?,?);
            """,input.consumesEntitlement(),support.utc(),actor.accountId(),type,type,input.consumesEntitlement(),support.utc(),actor.accountId());
        support.audit(actor.accountId(),"LEAVE_POLICY_SET","leave_types",type,null,before,input);
    }
    /**
     * Chức năng: Xem cấu hình chính sách trừ hạn mức phép của một loại nghỉ phép.
     * Đầu vào: {@code type} mã loại nghỉ phép, {@code p} người yêu cầu (phải có quyền quản lý).
     * Xử lý & Kết quả: Kiểm tra quyền {@code manager}, truy vấn bảng {@code g2_leave_policies}; ném {@code ResourceNotFoundException} nếu chưa cấu hình, ngược lại trả về {@code Map}.
     */
    public Map<String,Object> policy(long type,Principal p) {
        access.manager(p);var rows=jdbc.queryForList("SELECT leave_type_id AS leaveTypeId,consumes_entitlement AS consumesEntitlement FROM dbo.g2_leave_policies WHERE leave_type_id=?",type);
        if(rows.isEmpty()) throw new ResourceNotFoundException("Chưa cấu hình chính sách loại nghỉ");return rows.get(0);
    }
    /**
     * Chức năng: Hàm tiện ích chuyển đổi an toàn một giá trị số trong {@code Map} kết quả SQL sang kiểu {@code long}.
     * Đầu vào: {@code row} bản ghi dạng {@code Map}, {@code key} tên cột cần lấy.
     * Xử lý & Kết quả: Ép kiểu sang {@code Number} và trả về giá trị {@code long}.
     */
    public static long number(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
}
