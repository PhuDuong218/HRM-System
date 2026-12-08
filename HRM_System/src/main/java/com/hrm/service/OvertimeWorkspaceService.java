package com.hrm.service;

import com.hrm.dto.OvertimeDTOs.*;
import com.hrm.dto.PageResponse;
import com.hrm.security.AuthenticatedAccount;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service trung tâm điều phối màn hình quản lý và đăng ký tăng ca (Overtime Workspace).
 * Annotation {@code @Service} đăng ký bean nghiệp vụ tổng hợp dữ liệu tìm kiếm, thống kê, chi tiết và thao tác OT phía server.
 */
/** Typed workspace for OT UI; all calculations/permissions remain server-owned. */
@Service
public class OvertimeWorkspaceService {
    /** Record trả về ngữ cảnh quyền và vai trò OT của tài khoản đăng nhập cho giao diện. */
    public record Context(String role,boolean mine,boolean manage,boolean canRegister,LocalDateTime serverNow){}
    /** Record tập hợp các cờ cho phép thao tác trên từng đơn OT (sửa, hủy, duyệt, ghi giờ, xác nhận, mở lại...). */
    public record Capabilities(boolean edit,boolean cancel,boolean cancelRequest,boolean approve,boolean recordActual,boolean confirm,boolean overflowRequest,boolean reopen,String confirmationReason,boolean amendActual){}
    /** Record biểu diễn một dòng đơn OT trên bảng danh sách kèm số phút dự kiến/thực tế/hợp lệ và bộ quyền {@code Capabilities}. */
    public record Row(OvertimeView ot,String employeeCode,String fullName,String department,String role,
        String workContent,String plannedBreakStatus,LocalDateTime submittedAt,LocalDateTime approvedAt,String approver,String confirmer,String version,
        Long requestedMinutes,Long approvedMinutes,Long actualMinutes,Long validMinutes,Long overflowMinutes,String warning,Capabilities actions){}
    /** Record thống kê tổng hợp số lượng đơn và số phút OT hợp lệ theo tập kết quả lọc. */
    public record Stats(long employees,long pending,long approved,long rejected,long needsAction,long validMinutes,long unresolved){}
    /** Record kết quả tìm kiếm danh sách đơn OT có phân trang và số liệu thống kê. */
    public record Search(List<Row> items,int page,int totalPages,long totalElements,Stats stats){}
    /** Record gom nhóm đơn OT theo từng nhân viên ở màn hình quản lý. */
    public record Employee(long employeeId,String employeeCode,String fullName,String department,long requests,long pending,long approved,
        long approvedMinutes,long validMinutes,long unresolved,long needsAction,List<RequestTime> requestTimes){}
    /** Record tóm tắt mã đơn và mốc thời gian nộp/duyệt của một đơn OT thuộc nhân viên. */
    public record RequestTime(long overtimeId,String requestCode,LocalDateTime submittedAt,LocalDateTime approvedAt){}
    /** Record kết quả phân trang danh sách nhân viên có phát sinh OT kèm thống kê chung. */
    public record EmployeeSearch(List<Employee> items,int page,int totalPages,long totalElements,Stats stats){}
    /** Record đối chiếu số phút OT dự kiến, thực tế, được công nhận và giờ làm chính thức theo từng ngày. */
    public record Day(LocalDate day,Long requestedMinutes,Long actualMinutes,Long recognizedMinutes,Long regularMinutes){}
    /** Record bản ghi lịch sử thao tác (audit log) hiển thị trong màn hình chi tiết đơn OT. */
    public record Audit(String action,String actor,LocalDateTime at,String reason){}
    /** Record dữ liệu chi tiết đầy đủ của một đơn OT (nghỉ giải lao, phân bổ theo ngày, ca làm việc, audit log). */
    public record Detail(Row row,List<BreakInput> plannedBreaks,List<BreakView> actualBreaks,List<Day> days,
        List<Map<String,Object>> schedules,List<Audit> audit,String reconciliationIssue){}
    /** Record biểu diễn một yêu cầu luồng phụ liên quan đến đơn OT như xin hủy OT hoặc duyệt OT vượt khung. */
    public record Workflow(long requestId,long overtimeId,String requestCode,String employeeLabel,String type,String status,String reason,
        LocalDateTime submittedAt,String processedBy,LocalDateTime processedAt,String rejectionReason,boolean canDecide,List<Map<String,Object>> intervals){}
    /** Record tiêu chí lọc danh sách OT (cá nhân/quản lý, khoảng ngày, từ khóa, phòng ban, trạng thái...). */
    public record Filter(boolean mine,LocalDate from,LocalDate to,String q,Long departmentId,String status,String actual,String registration,Long employeeId,int page){}
    /** Record dữ liệu đầu vào cho các thao tác cập nhật trạng thái/giờ thực tế trên đơn OT. */
    public record Mutation(String expectedVersion,String reason,Actual actual){}
    /** Record nội bộ chứa đoạn mệnh đề SQL và danh sách tham số lọc phạm vi dữ liệu. */
    private record Scope(String sql,List<Object> args){}
    private final JdbcTemplate db;private final OvertimePermissionService perms;private final OvertimeService core;
    private final OvertimeRequestWorkflowService workflows;private final OvertimeRecognizedMinutes recognition;private final OvertimeDailyLedger ledger;private final Clock clock;
    /**
     * Chức năng: Khởi tạo OvertimeWorkspaceService với các service nghiệp vụ OT, phân quyền, tính phút công nhận và đồng hồ nghiệp vụ.
     * Đầu vào / Annotation: {@code @Qualifier("hrmBusinessClock")} chỉ định bean {@code Clock} theo múi giờ nghiệp vụ.
     * Xử lý & Kết quả: Lưu các dependency vào trường final của service.
     */
    public OvertimeWorkspaceService(JdbcTemplate db,OvertimePermissionService perms,OvertimeService core,OvertimeRequestWorkflowService workflows,OvertimeRecognizedMinutes recognition,OvertimeDailyLedger ledger,@Qualifier("hrmBusinessClock") Clock clock){this.db=db;this.perms=perms;this.core=core;this.workflows=workflows;this.recognition=recognition;this.ledger=ledger;this.clock=clock;}
    /**
     * Chức năng: Kiểm tra điều kiện nghiệp vụ và ném lỗi xung đột nếu không đạt.
     * Đầu vào: {@code ok} điều kiện cần kiểm tra, {@code why} lý do trả về client.
     * Xử lý & Kết quả: Ném {@code ResponseStatusException} mã 409 CONFLICT khi {@code !ok}.
     */
    private static void need(boolean ok,String why){if(!ok)throw new ResponseStatusException(HttpStatus.CONFLICT,why);}
    /**
     * Chức năng: Lấy thời gian hiện tại theo đồng hồ nghiệp vụ.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Trả về {@code LocalDateTime.now(clock)}.
     */
    private LocalDateTime now(){return LocalDateTime.now(clock);}
    /**
     * Chức năng: Kiểm tra an toàn xem tác nhân có sở hữu một mã quyền cụ thể hay không.
     * Đầu vào: {@code a} thông tin tác nhân đã xác thực, {@code code} mã quyền cần kiểm tra.
     * Xử lý & Kết quả: Gọi {@code perms.requirePermission}, trả về {@code false} nếu bị 403 FORBIDDEN thay vì ném ngoại lệ.
     */
    private boolean has(OvertimePermissionService.VerifiedActor a,String code){try{perms.requirePermission(a,code);return true;}catch(ResponseStatusException e){if(e.getStatusCode()==HttpStatus.FORBIDDEN)return false;throw e;}}
    /**
     * Chức năng: Trả về ngữ cảnh sử dụng màn hình OT (vai trò, chế độ cá nhân/quản lý, quyền đăng ký, giờ server).
     * Đầu vào: {@code p} tài khoản đang đăng nhập.
     * Xử lý & Kết quả: Kiểm tra vai trò thuộc {@code ADMIN/HR/EMPLOYEE} và trả về {@code Context}.
     */
    public Context context(AuthenticatedAccount p){var a=perms.active(p);need(Set.of("ADMIN","HR","EMPLOYEE").contains(a.roleCode()),"Vai trò không hỗ trợ OT.");return new Context(a.roleCode(),!a.roleCode().equals("ADMIN"),Set.of("ADMIN","HR").contains(a.roleCode()),!a.roleCode().equals("ADMIN")&&has(a,"OVERTIME_REQUEST_CREATE"),now());}
    /**
     * Chức năng: Tạo điều kiện lọc dữ liệu SQL theo phạm vi quyền (cá nhân, HR theo phòng ban phụ trách hoặc ADMIN toàn hệ thống).
     * Đầu vào: {@code p} tài khoản đăng nhập, {@code mine} cờ xem OT cá nhân hay màn hình quản lý.
     * Xử lý & Kết quả: Chặn ADMIN xem OT cá nhân, kiểm tra quyền đọc bảng công cho quản lý và trả về {@code Scope}.
     */
    private Scope scope(AuthenticatedAccount p,boolean mine){var a=perms.active(p);if(mine){if(!OvertimeAuthorizationRules.canRegister(a.roleCode())||a.employeeId()==null)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"ADMIN không có OT cá nhân.");return new Scope(" AND o.employee_id=?",List.of(a.employeeId()));}perms.requirePayrollRead(p);if(a.roleCode().equals("ADMIN"))return new Scope("",List.of());return new Scope(" AND o.employee_id<>? AND "+OvertimePermissionService.hrScopeExistsSql("o.employee_id","CAST(o.requested_start AS date)"),List.of(a.employeeId(),a.accountId()));}
    private static final String FROM="""
      FROM dbo.overtime_requests o JOIN dbo.employees e ON e.employee_id=o.employee_id
      LEFT JOIN dbo.accounts ap ON ap.account_id=o.processed_by LEFT JOIN dbo.accounts cf ON cf.account_id=o.confirmed_by
      OUTER APPLY(SELECT TOP(1) d.department_id,d.department_name FROM dbo.employee_assignments ea JOIN dbo.departments d ON d.department_id=ea.department_id
       WHERE ea.employee_id=o.employee_id AND ea.effective_from<=CAST(o.requested_start AS date) AND (ea.effective_to IS NULL OR ea.effective_to>CAST(o.requested_start AS date)) ORDER BY ea.effective_from DESC,ea.assignment_id DESC) dep
      WHERE 1=1
      """;
    /**
     * Chức năng: Xây dựng mệnh đề WHERE động và tham số truy vấn từ bộ lọc tìm kiếm OT.
     * Đầu vào: {@code p} tài khoản đăng nhập, {@code f} đối tượng {@code Filter} (tối đa 366 ngày).
     * Xử lý & Kết quả: Chuẩn hóa từ khóa tìm kiếm tiếng Việt không dấu, lọc theo phòng ban/nhân viên/trạng thái/loại đăng ký và trả về {@code Scope}.
     */
    private Scope filter(AuthenticatedAccount p,Filter f){need(f.from()!=null&&f.to()!=null&&!f.to().isBefore(f.from())&&!f.to().isAfter(f.from().plusDays(366))&&f.page()>=0,"Khoảng lọc tối đa 366 ngày và phân trang phải hợp lệ.");var scoped=scope(p,f.mine());StringBuilder sql=new StringBuilder(scoped.sql()).append(" AND o.requested_start>=? AND o.requested_start<?");List<Object> args=new ArrayList<>(scoped.args());args.add(f.from().atStartOfDay());args.add(f.to().plusDays(1).atStartOfDay());
        // Chuẩn hóa từ khóa không dấu và escape ký tự wildcard LIKE để tìm mã/tên nhân viên an toàn
        if(f.q()!=null&&!f.q().isBlank()){need(f.q().length()<=200&&!f.q().trim().matches("-\\d+(\\.\\d+)?"),"Mã hoặc tên nhân viên không hợp lệ.");String term=java.text.Normalizer.normalize(f.q().trim(),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").replace('đ','d').replace('Đ','D');term="%"+term.replace("[","[[]").replace("%","[%]").replace("_","[_]")+"%";sql.append(" AND (e.employee_code COLLATE Latin1_General_100_CI_AI LIKE ? OR REPLACE(REPLACE(e.full_name,N'đ',N'd'),N'Đ',N'D') COLLATE Latin1_General_100_CI_AI LIKE ?)");args.add(term);args.add(term);}
        if(f.departmentId()!=null){need(f.departmentId()>0,"Phòng ban không hợp lệ.");sql.append(" AND dep.department_id=?");args.add(f.departmentId());}
        if(f.employeeId()!=null){need(f.employeeId()>0,"Nhân viên không hợp lệ.");sql.append(" AND o.employee_id=?");args.add(f.employeeId());}
        if(f.status()!=null&&!f.status().isBlank()){need(Set.of("CHO_DUYET","DA_DUYET","TU_CHOI","DA_HUY").contains(f.status()),"Trạng thái OT không hợp lệ.");sql.append(" AND o.status=?");args.add(f.status());}
        if(f.actual()!=null&&!f.actual().isBlank()){switch(f.actual()){case "UNFINISHED"->sql.append(" AND o.status='DA_DUYET' AND o.confirmed_by IS NULL");case "MISSING"->sql.append(" AND o.status='DA_DUYET' AND o.actual_start IS NULL");case "PENDING"->sql.append(" AND o.status='DA_DUYET' AND o.actual_start IS NOT NULL AND o.confirmed_by IS NULL");case "CONFIRMED"->sql.append(" AND o.status='DA_DUYET' AND o.confirmed_by IS NOT NULL AND o.confirmed_at IS NOT NULL");default->throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Bộ lọc xác nhận không hợp lệ.");}}
        if(f.registration()!=null&&!f.registration().isBlank()){need(Set.of("ADVANCE","RETROACTIVE").contains(f.registration()),"Loại đăng ký không hợp lệ.");sql.append(f.registration().equals("RETROACTIVE")?" AND DATEADD(hour,7,o.submitted_at)>o.requested_start":" AND DATEADD(hour,7,o.submitted_at)<=o.requested_start");}return new Scope(sql.toString(),args);
    }
    /**
     * Chức năng: Kiểm tra khoảng thời gian có giao với kỳ lương đã khóa hoặc đã công bố hay không.
     * Đầu vào: {@code start}, {@code end} khoảng thời gian kiểm tra.
     * Xử lý & Kết quả: Truy vấn {@code payroll_periods} và {@code payroll_batches} với {@code HOLDLOCK}; trả về {@code true} nếu đã khóa.
     */
    private boolean periodLocked(LocalDateTime start,LocalDateTime end){Long n=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.payroll_periods p WITH(HOLDLOCK) JOIN dbo.payroll_batches b WITH(HOLDLOCK) ON b.period_id=p.period_id WHERE p.period_start<=? AND p.period_end>=? AND (b.locked_at IS NOT NULL OR b.published_at IS NOT NULL OR b.status='DA_CHOT')",Long.class,end.minusNanos(1).toLocalDate(),start.toLocalDate());return n==null||n>0;}
    /**
     * Chức năng: Xác nhận kỳ công/lương còn mở trước khi cho phép thay đổi đơn OT.
     * Đầu vào: {@code start}, {@code end} khoảng thời gian OT.
     * Xử lý & Kết quả: Ném lỗi 409 CONFLICT nếu {@code periodLocked(start, end)} trả về {@code true}.
     */
    private void writable(LocalDateTime start,LocalDateTime end){need(!periodLocked(start,end),"Kỳ lương/công đã khóa hoặc công bố; không thay đổi OT bằng luồng thường.");}
    /**
     * Chức năng: Kiểm tra một đơn OT có đang tồn tại yêu cầu luồng phụ (hủy OT hoặc OT vượt) ở trạng thái chờ duyệt hay không.
     * Đầu vào: {@code id} mã đơn OT, {@code type} loại yêu cầu ({@code HUY_OT} / {@code OT_VUOT}).
     * Xử lý & Kết quả: Truy vấn {@code overtime_request_details} và {@code employee_requests}, trả về {@code true} nếu có bản ghi chờ duyệt.
     */
    private boolean pending(long id,String type){Long n=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.overtime_request_details d JOIN dbo.employee_requests r ON r.request_id=d.request_id WHERE d.overtime_id=? AND r.request_type=? AND r.status='CHO_DUYET'",Long.class,id,type);return n==null||n>0;}
    /**
     * Chức năng: Kiểm tra người dùng có quyền xử lý nghiệp vụ hoặc quyền xác nhận độc lập đối với đơn OT.
     * Đầu vào: {@code p} tài khoản, {@code o} đơn OT, {@code confirming} true nếu kiểm tra quyền xác nhận giờ OT.
     * Xử lý & Kết quả: Gọi {@code perms.requireConfirm} hoặc {@code perms.requireOperate}; trả về {@code false} nếu bị 403 FORBIDDEN.
     */
    private boolean can(AuthenticatedAccount p,OvertimeView o,boolean confirming){try{if(confirming)perms.requireConfirm(p,o.employeeId(),o.requestedStart().toLocalDate(),o.processedBy()==null?0:o.processedBy());else perms.requireOperate(p,o.employeeId(),o.requestedStart().toLocalDate());return true;}catch(ResponseStatusException e){if(e.getStatusCode()==HttpStatus.FORBIDDEN)return false;throw e;}}
    /**
     * Chức năng: Ánh xạ một dòng kết quả SQL sang {@code Row}, đồng thời tính toán số phút OT và bộ quyền thao tác {@code Capabilities}.
     * Đầu vào: {@code rs} bản ghi SQL, {@code p} tài khoản đang xem.
     * Xử lý & Kết quả: Tính phút dự kiến, phút thực tế qua {@code ledger}, phút công nhận qua {@code recognition}, phút vượt và quyền hành động trên giao diện.
     */
    private Row row(java.sql.ResultSet rs,AuthenticatedAccount p)throws java.sql.SQLException{
        var o=new OvertimeView(rs.getLong("overtime_id"),rs.getLong("employee_id"),rs.getString("request_code"),rs.getObject("requested_start",LocalDateTime.class),rs.getObject("requested_end",LocalDateTime.class),rs.getString("reason"),rs.getString("status"),rs.getObject("processed_by",Long.class),rs.getString("rejection_reason"),rs.getObject("actual_start",LocalDateTime.class),rs.getObject("actual_end",LocalDateTime.class),rs.getInt("actual_break_minutes"),rs.getObject("confirmed_by",Long.class),null,null,null);
        // Xác định quyền sở hữu, trạng thái khóa kỳ lương, quyền vận hành và dấu hiệu OT vượt khung duyệt
        var a=perms.active(p);boolean owner=Objects.equals(a.employeeId(),o.employeeId())&&OvertimeAuthorizationRules.canRegister(a.roleCode());boolean closed=periodLocked(o.actualStart()==null?o.requestedStart():o.actualStart(),o.actualEnd()==null?o.requestedEnd():o.actualEnd());boolean operate=can(p,o,false)&&!closed;boolean overflow=o.actualStart()!=null&&o.actualEnd()!=null&&(o.actualStart().isBefore(o.requestedStart())||o.actualEnd().isAfter(o.requestedEnd()));
        Long requested=null,actual=null,valid=null,excess=null;String warning="";var plan=new OvertimePlanningService(db);
        if("VERIFIED".equals(rs.getString("requested_break_status")))requested=OvertimePlanningService.net(o.requestedStart(),o.requestedEnd(),plan.rests(o.overtimeId())).values().stream().mapToLong(Long::longValue).sum();
        // Tính số phút thực tế, phút được công nhận và phút vượt khung nếu đã ghi nhận giờ vào/ra
        if(o.actualStart()!=null&&o.actualEnd()!=null)try{actual=ledger.netMinutes(o.overtimeId(),o.actualStart(),o.actualEnd(),o.actualBreakMinutes()).values().stream().mapToLong(Long::longValue).sum();var recognized=recognition.recognize(o.overtimeId(),o.actualStart(),o.actualEnd(),o.requestedStart(),o.requestedEnd(),o.actualBreakMinutes());long recognizedTotal=recognized.values().stream().mapToLong(Long::longValue).sum();excess=Math.max(0,actual-recognizedTotal);if(o.status().equals("DA_DUYET")&&o.confirmedBy()!=null&&rs.getObject("confirmed_at")!=null)valid=core.previewConfirmation(p,o.overtimeId()).values().stream().mapToLong(Long::longValue).sum();}catch(ResponseStatusException ex){warning=ex.getReason();}
        boolean reviewed=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.overtime_request_details d JOIN dbo.employee_requests r ON r.request_id=d.request_id WHERE d.overtime_id=? AND r.request_type='OT_VUOT'",Long.class,o.overtimeId())>0;
        var caps=new Capabilities(owner&&has(a,"OVERTIME_REQUEST_CREATE")&&!closed&&o.status().equals("CHO_DUYET"),owner&&has(a,"OVERTIME_REQUEST_CREATE")&&!closed&&o.status().equals("CHO_DUYET"),owner&&!closed&&o.status().equals("DA_DUYET")&&o.actualStart()==null&&now().isBefore(o.requestedStart())&&!pending(o.overtimeId(),"HUY_OT"),operate&&o.status().equals("CHO_DUYET"),operate&&o.status().equals("DA_DUYET")&&o.confirmedBy()==null&&!reviewed&&!core.actualRecorded(o.overtimeId())&&!core.amendmentOpen(o.overtimeId()),
            !closed&&can(p,o,true)&&o.status().equals("DA_DUYET")&&o.confirmedBy()==null&&o.actualStart()!=null&&o.actualEnd()!=null&&!core.amendmentOpen(o.overtimeId()),
            owner&&!closed&&overflow&&!core.amendmentOpen(o.overtimeId())&&o.status().equals("DA_DUYET")&&o.confirmedBy()==null&&!pending(o.overtimeId(),"OT_VUOT"),operate&&o.confirmedBy()!=null&&!reviewed,
            closed?"Kỳ đã khóa":!can(p,o,true)?"Cần người xác nhận độc lập có thẩm quyền":"",operate&&o.status().equals("DA_DUYET")&&o.confirmedBy()==null&&!reviewed&&core.amendmentOpen(o.overtimeId()));
        return new Row(o,rs.getString("employee_code"),rs.getString("full_name"),rs.getString("department_name"),perms.roleOfEmployee(o.employeeId()),rs.getString("work_content"),rs.getString("requested_break_status"),rs.getObject("submitted_at",LocalDateTime.class),rs.getObject("approved_at",LocalDateTime.class),rs.getString("approver"),rs.getString("confirmer"),Base64.getEncoder().encodeToString(rs.getBytes("row_version")),requested,o.status().equals("DA_DUYET")?requested:null,actual,valid,excess,warning,caps);
    }
    private static final String FIELDS="SELECT o.*,e.employee_code,e.full_name,dep.department_name,ap.username approver,cf.username confirmer,COALESCE((SELECT MAX(h.occurred_at) FROM dbo.audit_logs h WHERE h.target_table='overtime_requests' AND h.target_record_key=CONVERT(varchar(30),o.overtime_id) AND h.action='OT_APPROVE'),CASE WHEN o.status='DA_DUYET' THEN o.processed_at END) approved_at ";
    /**
     * Chức năng: Tạo truy vấn SQL lọc danh sách đơn OT đang chờ xử lý theo loại hàng đợi.
     * Đầu vào: {@code p} tài khoản quản lý, {@code kind} loại chờ ({@code approval}: chờ duyệt, {@code actual}: chờ xác nhận giờ).
     * Xử lý & Kết quả: Kết hợp phân quyền {@code scope(p, false)} với điều kiện trạng thái tương ứng, trả về {@code Scope}.
     */
    private Scope pendingScope(AuthenticatedAccount p,String kind) {
        String condition=switch(kind){case "approval"->"o.status='CHO_DUYET'";case "actual"->"o.status='DA_DUYET' AND o.confirmed_by IS NULL";default->throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Loại danh sách chờ không hợp lệ.");};
        var scoped=scope(p,false);
        return new Scope(FROM+scoped.sql()+" AND "+condition,scoped.args());
    }
    /**
     * Chức năng: Đếm số đơn OT đang chờ duyệt hoặc chờ xác nhận giờ trong phạm vi quản lý.
     * Đầu vào / Annotation: {@code @Transactional(readOnly=true)} tối ưu truy vấn chỉ đọc cho màn hình tổng quan.
     * Xử lý & Kết quả: Chạy {@code COUNT_BIG(*)} theo {@code pendingScope} và trả về tổng số bản ghi.
     */
    @Transactional(readOnly=true)
    public long pendingCount(AuthenticatedAccount p,String kind) {
        var pending=pendingScope(p,kind);
        return db.queryForObject("SELECT COUNT_BIG(*) "+pending.sql(),Long.class,pending.args().toArray());
    }
    /**
     * Chức năng: Lấy danh sách phân trang các đơn OT đang chờ duyệt hoặc chờ xác nhận.
     * Đầu vào / Annotation: {@code @Transactional(readOnly=true)}; {@code kind} loại hàng đợi, {@code page} số trang (20 dòng/trang).
     * Xử lý & Kết quả: Đếm tổng số dòng và truy vấn bằng {@code OFFSET/FETCH NEXT}, trả về {@code Search}.
     */
    @Transactional(readOnly=true)
    public Search pending(AuthenticatedAccount p,String kind,int page) {
        if(page<0||page>100000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Phân trang không hợp lệ.");
        var pending=pendingScope(p,kind);
        long total=db.queryForObject("SELECT COUNT_BIG(*) "+pending.sql(),Long.class,pending.args().toArray());
        var args=new ArrayList<Object>(pending.args());args.add(page*20);args.add(20);
        var rows=db.query(FIELDS+pending.sql()+" ORDER BY o.requested_start,o.overtime_id OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",(rs,n)->row(rs,p),args.toArray());
        return new Search(rows,page,(int)((total+19)/20),total,null);
    }
    /**
     * Chức năng: Truy vấn toàn bộ các dòng OT thỏa mãn bộ lọc phục vụ phân trang và thống kê.
     * Đầu vào: {@code p} tài khoản, {@code f} bộ lọc tìm kiếm.
     * Xử lý & Kết quả: Thực thi SQL nối với {@code filter(p, f)} và ánh xạ qua {@code row(rs, p)}.
     */
    private List<Row> all(AuthenticatedAccount p,Filter f){var filter=filter(p,f);return db.query(FIELDS+FROM+filter.sql()+" ORDER BY o.submitted_at DESC,o.overtime_id DESC",(rs,n)->row(rs,p),filter.args().toArray());}
    /**
     * Chức năng: Tính toán các chỉ số thống kê tổng quan từ danh sách dòng OT đã lọc.
     * Đầu vào: {@code rows} danh sách các dòng OT.
     * Xử lý & Kết quả: Đếm số nhân viên, số đơn theo trạng thái, số đơn cần xử lý, tổng phút hợp lệ và đơn chưa chốt phút; trả về {@code Stats}.
     */
    private Stats stats(List<Row> rows){return new Stats(rows.stream().map(r->r.ot().employeeId()).distinct().count(),rows.stream().filter(r->r.ot().status().equals("CHO_DUYET")).count(),rows.stream().filter(r->r.ot().status().equals("DA_DUYET")).count(),rows.stream().filter(r->r.ot().status().equals("TU_CHOI")).count(),rows.stream().filter(this::needsAction).count(),rows.stream().filter(r->r.validMinutes()!=null).mapToLong(Row::validMinutes).sum(),rows.stream().filter(r->r.ot().confirmedBy()!=null&&r.validMinutes()==null).count());}
    /**
     * Chức năng: Xác định một đơn OT có đang cần người quản lý xử lý tiếp hay không.
     * Đầu vào: {@code r} dòng dữ liệu OT.
     * Xử lý & Kết quả: Trả về {@code true} nếu đơn đang {@code CHO_DUYET} hoặc {@code DA_DUYET} nhưng chưa xác nhận giờ thực tế.
     */
    private boolean needsAction(Row r){return r.ot().status().equals("CHO_DUYET")||r.ot().status().equals("DA_DUYET")&&r.ot().confirmedBy()==null;}
    /**
     * Chức năng: Cắt danh sách trong bộ nhớ theo số trang cố định 20 phần tử mỗi trang.
     * Đầu vào: {@code list} danh sách nguồn, {@code page} chỉ số trang (bắt đầu từ 0).
     * Xử lý & Kết quả: Trả về danh sách con an toàn theo biên kích thước của {@code list}.
     */
    private <T>List<T> page(List<T> list,int page){return list.subList((int)Math.min(list.size(),(long)page*20),(int)Math.min(list.size(),((long)page+1)*20));}
    /**
     * Chức năng: Tìm kiếm danh sách đơn OT kèm phân trang và khối thống kê đầu trang.
     * Đầu vào / Annotation: {@code @Transactional(value="scheduleTransactionManager", readOnly=true)} chạy trong transaction manager lịch làm việc ở chế độ chỉ đọc.
     * Xử lý & Kết quả: Gọi {@code all(p, f)}, cắt trang và tính {@code stats}, trả về {@code Search}.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public Search search(AuthenticatedAccount p,Filter f){var rows=all(p,f);return new Search(page(rows,f.page()),f.page(),(rows.size()+19)/20,rows.size(),stats(rows));}
    /**
     * Chức năng: Tổng hợp dữ liệu OT theo từng nhân viên cho màn hình quản lý.
     * Đầu vào / Annotation: {@code @Transactional(value="scheduleTransactionManager", readOnly=true)}; yêu cầu {@code !f.mine()}.
     * Xử lý & Kết quả: Gom nhóm {@code rows} theo {@code employeeId}, tính tổng giờ duyệt/hợp lệ/tồn đọng mỗi nhân viên và trả về {@code EmployeeSearch}.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public EmployeeSearch employees(AuthenticatedAccount p,Filter f){need(!f.mine(),"Danh sách nhân viên là màn hình quản lý.");var rows=all(p,f);Map<Long,List<Row>> grouped=new LinkedHashMap<>();for(var r:rows)grouped.computeIfAbsent(r.ot().employeeId(),k->new ArrayList<>()).add(r);var employees=grouped.entrySet().stream().map(entry->{var list=entry.getValue();var first=list.get(0);var stat=stats(list);String dep=list.stream().map(Row::department).filter(Objects::nonNull).distinct().reduce((a,b)->a+" / "+b).orElse("Chưa xác định");return new Employee(entry.getKey(),first.employeeCode(),first.fullName(),dep,list.size(),stat.pending(),stat.approved(),list.stream().filter(r->r.approvedMinutes()!=null).mapToLong(Row::approvedMinutes).sum(),stat.validMinutes(),list.stream().filter(r->r.ot().status().equals("DA_DUYET")&&r.approvedMinutes()==null||r.ot().confirmedBy()!=null&&r.validMinutes()==null).count(),stat.needsAction(),list.stream().map(r->new RequestTime(r.ot().overtimeId(),r.ot().requestCode(),r.submittedAt(),r.approvedAt())).toList());}).toList();return new EmployeeSearch(page(employees,f.page()),f.page(),(employees.size()+19)/20,employees.size(),stats(rows));}
    /**
     * Chức năng: Truy xuất một dòng OT theo ID sau khi đã kiểm tra quyền đọc qua {@code core.get}.
     * Đầu vào: {@code p} tài khoản đăng nhập, {@code id} mã đơn OT.
     * Xử lý & Kết quả: Nạp bản ghi đầy đủ bằng SQL và ném lỗi 409 nếu không tìm thấy.
     */
    private Row one(AuthenticatedAccount p,long id){var o=core.get(p,id).request();var rows=db.query(FIELDS+FROM+" AND o.overtime_id=?",(rs,n)->row(rs,p),id);need(rows.size()==1,"Không tìm thấy OT.");return rows.get(0);}
    /**
     * Chức năng: Lấy toàn bộ thông tin đối soát chi tiết của một đơn OT (nghỉ giải lao, phân rã theo ngày, ca làm việc, lịch sử audit).
     * Đầu vào / Annotation: {@code @Transactional(value="scheduleTransactionManager", readOnly=true)} bảo đảm đọc nhất quán trên transaction manager lịch.
     * Xử lý & Kết quả: Kết hợp dữ liệu từ {@code core}, {@code OvertimePlanningService}, {@code ledger}, {@code attendance_records}, {@code work_schedules} và {@code audit_logs} trả về {@code Detail}.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public Detail detail(AuthenticatedAccount p,long id){Row row=one(p,id);var o=row.ot();var actual=core.get(p,id).breaks();var plan=new OvertimePlanningService(db).rests(id);Map<LocalDate,Long> recognized=new TreeMap<>(),actualDays=new TreeMap<>();String issue=row.warning();
        if(o.actualStart()!=null&&o.actualEnd()!=null){try{actualDays=ledger.netMinutes(id,o.actualStart(),o.actualEnd(),o.actualBreakMinutes());recognized=core.previewConfirmation(p,id);}catch(ResponseStatusException e){issue=e.getReason();}}
        var requested=OvertimePlanningService.net(o.requestedStart(),o.requestedEnd(),plan);var days=new ArrayList<Day>();var dates=new TreeSet<>(requested.keySet());dates.addAll(actualDays.keySet());for(var date:dates){Long regular=db.queryForObject("SELECT COALESCE(SUM(DATEDIFF_BIG(minute,actual_start,actual_end)-actual_break_minutes),0) FROM dbo.attendance_records WHERE employee_id=? AND invalidated_at IS NULL AND verification_status='DA_XAC_NHAN' AND attendance_result='DI_LAM' AND actual_start>=? AND actual_end<=?",Long.class,o.employeeId(),date.atStartOfDay(),date.plusDays(1).atStartOfDay());Long cross=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.attendance_records WHERE employee_id=? AND invalidated_at IS NULL AND verification_status='DA_XAC_NHAN' AND actual_start<? AND actual_end>? AND (actual_start<? OR actual_end>?)",Long.class,o.employeeId(),date.plusDays(1).atStartOfDay(),date.atStartOfDay(),date.atStartOfDay(),date.plusDays(1).atStartOfDay());days.add(new Day(date,row.requestedMinutes()==null?null:requested.get(date),actualDays.get(date),recognized.get(date),cross!=null&&cross>0?null:regular));}
        var schedules=db.queryForList("SELECT s.schedule_id,s.planned_start,s.planned_end,s.planned_break_minutes,s.break_detail_status,w.shift_code,w.shift_name FROM dbo.work_schedules s LEFT JOIN dbo.work_shifts w ON w.shift_id=s.shift_id WHERE s.employee_id=? AND s.cancelled_at IS NULL AND s.planned_start<? AND s.planned_end>? ORDER BY s.planned_start",o.employeeId(),o.requestedEnd().toLocalDate().plusDays(1).atStartOfDay(),o.requestedStart().toLocalDate().atStartOfDay());
        return new Detail(row,plan,actual,days,schedules,audit("overtime_requests",id),issue);
    }
    /**
     * Chức năng: Truy vấn lịch sử audit liên quan trực tiếp đến đơn OT và các yêu cầu phụ gắn với đơn đó.
     * Đầu vào: {@code table} tên bảng mục tiêu, {@code id} mã bản ghi đơn OT.
     * Xử lý & Kết quả: Đọc {@code audit_logs} join {@code accounts}, sắp xếp mới nhất trước và trả về danh sách {@code Audit}.
     */
    private List<Audit> audit(String table,long id){return db.query("SELECT a.action,u.username,a.occurred_at,a.reason FROM dbo.audit_logs a LEFT JOIN dbo.accounts u ON u.account_id=a.actor_account_id WHERE (a.target_table=? AND a.target_record_key=?) OR (?='overtime_requests' AND a.target_table='employee_requests' AND EXISTS(SELECT 1 FROM dbo.overtime_request_details d WHERE d.overtime_id=? AND CONVERT(varchar(30),d.request_id)=a.target_record_key)) ORDER BY a.occurred_at DESC,a.audit_id DESC",(rs,n)->new Audit(rs.getString(1),rs.getString(2)==null?"Hệ thống":rs.getString(2),rs.getObject(3,LocalDateTime.class),rs.getString(4)),table,Long.toString(id),table,id);}
    /**
     * Chức năng: Lấy danh sách phòng ban nằm trong phạm vi quản lý OT của tài khoản hiện tại.
     * Đầu vào: {@code p} tài khoản đăng nhập (ADMIN hoặc HR).
     * Xử lý & Kết quả: Kiểm tra quyền đọc bảng công; ADMIN thấy toàn bộ phòng ban, HR chỉ thấy phòng ban được phân công trong {@code hr_department_scopes}.
     */
    public List<Map<String,Object>> departments(AuthenticatedAccount p){var a=perms.requirePayrollRead(p);return db.queryForList("SELECT d.department_id departmentId,d.department_name departmentName FROM dbo.departments d WHERE ?='ADMIN' OR EXISTS(SELECT 1 FROM dbo.hr_department_scopes hs WHERE hs.department_id=d.department_id AND hs.hr_account_id=? AND hs.revoked_at IS NULL AND hs.effective_from<=SYSUTCDATETIME() AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME())) ORDER BY departmentName",a.roleCode(),a.accountId());}
    /**
     * Chức năng: Khóa bi quan và kiểm tra phiên bản ({@code row_version}) cùng trạng thái kỳ lương trước khi chỉnh sửa đơn OT.
     * Đầu vào: {@code p} tài khoản thao tác, {@code id} mã đơn OT, {@code version} chuỗi Base64 phiên bản từ client.
     * Xử lý & Kết quả: Chặn thao tác nếu đang có yêu cầu bổ sung OT chờ xử lý, phiên bản cũ hoặc kỳ công/lương đã chốt.
     */
    private void locked(AuthenticatedAccount p,long id,String version){var o=core.get(p,id).request();db.queryForObject("SELECT employee_id FROM dbo.employees WITH(UPDLOCK,HOLDLOCK) WHERE employee_id=?",Long.class,o.employeeId());need(db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.ot_supplement_requests WHERE overtime_id=? AND status='CHO_XU_LY'",Long.class,id)==0,"Đang có yêu cầu bổ sung công OT chờ xử lý.");byte[] current=db.queryForObject("SELECT row_version FROM dbo.overtime_requests WITH(UPDLOCK,HOLDLOCK) WHERE overtime_id=?",byte[].class,id);byte[] expected;try{expected=Base64.getDecoder().decode(version);}catch(Exception e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Thiếu phiên bản OT hợp lệ.");}need(Arrays.equals(current,expected),"Đơn OT đã thay đổi; hãy tải lại.");writable(o.requestedStart(),o.requestedEnd());if(o.actualStart()!=null)writable(o.actualStart(),o.actualEnd()==null?o.requestedEnd():o.actualEnd());}
    /**
     * Chức năng: Kiểm tra hợp lệ dữ liệu đăng ký hoặc chỉnh sửa đơn OT (độ dài lý do, khoảng nghỉ, kỳ lương mở).
     * Đầu vào: {@code body} dữ liệu đăng ký OT.
     * Xử lý & Kết quả: Gọi {@code OvertimePlanningService.validate} và {@code writable}.
     */
    private void registration(Register body){need(body!=null&&body.reason()!=null&&!body.reason().isBlank()&&body.reason().length()<=1000&&(body.workContent()==null||body.workContent().length()<=2000),"Lý do tối đa 1000 ký tự; nội dung công việc tối đa 2000 ký tự.");OvertimePlanningService.validate(body.requestedStart(),body.requestedEnd(),body.breaks());writable(body.requestedStart(),body.requestedEnd());}
    /**
     * Chức năng: Tạo mới đơn đăng ký OT cho nhân viên hiện tại.
     * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")} bọc toàn bộ giao dịch đăng ký.
     * Xử lý & Kết quả: Kiểm tra quyền tự đăng ký, hợp lệ dữ liệu và ủy quyền cho {@code core.register}.
     */
    @Transactional("scheduleTransactionManager") public OvertimeView register(AuthenticatedAccount p,Register body){perms.requireSelfRegistration(p);registration(body);return core.register(p,body);}
    /**
     * Chức năng: Chỉnh sửa nội dung đơn OT đang ở trạng thái chờ duyệt.
     * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")}; {@code version} dùng để chống ghi đè đồng thời.
     * Xử lý & Kết quả: Gọi {@code locked} và {@code registration}, sau đó gọi {@code core.update}.
     */
    @Transactional("scheduleTransactionManager") public OvertimeView edit(AuthenticatedAccount p,long id,String version,Register body){locked(p,id,version);registration(body);return core.update(p,id,body);}
    /**
     * Chức năng: Điều phối các hành động nghiệp vụ trên đơn OT (duyệt, từ chối, hủy, ghi/điều chỉnh giờ thực tế, xác nhận, mở lại).
     * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")}; {@code action} tên thao tác, {@code body} chứa {@code expectedVersion}, lý do và giờ thực tế.
     * Xử lý & Kết quả: Khóa đơn OT theo phiên bản rồi rẽ nhánh sang phương thức tương ứng của {@code core}.
     */
    @Transactional("scheduleTransactionManager") public OvertimeView action(AuthenticatedAccount p,long id,String action,Mutation body){need(body!=null&&(body.reason()==null||body.reason().length()<=1000),"Lý do tối đa 1000 ký tự.");locked(p,id,body.expectedVersion());return switch(action){case "approve"->core.decide(p,id,true,null);case "reject"->core.decide(p,id,false,body.reason());case "cancel"->core.cancel(p,id,body.reason());case "actual"->{need(body.actual()!=null,"Thiếu giờ thực tế.");var data=body.actual();need(data.actualEnd()!=null&&!data.actualEnd().isAfter(now()),"Không ghi nhận giờ OT thực tế trong tương lai.");OvertimePlanningService.validateActual(data.actualStart(),data.actualEnd(),data.breaks());writable(data.actualStart(),data.actualEnd());yield core.recordActual(p,id,data);}case "amend-actual"->{need(body.actual()!=null,"Thiếu giờ điều chỉnh.");OvertimePlanningService.validateActual(body.actual().actualStart(),body.actual().actualEnd(),body.actual().breaks());yield core.amendActual(p,id,body.actual(),body.expectedVersion());}case "confirm"->core.confirm(p,id);case "reopen"->core.reopenConfirmation(p,id,body.reason());default->throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Thao tác OT không hỗ trợ.");};}
    /**
     * Chức năng: Nhân viên gửi yêu cầu hủy đơn OT đã được duyệt trước giờ bắt đầu.
     * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")}.
     * Xử lý & Kết quả: Khóa kiểm tra phiên bản qua {@code locked} rồi chuyển {@code workflows.requestCancellation} tạo yêu cầu {@code HUY_OT}.
     */
    @Transactional("scheduleTransactionManager") public long requestCancellation(AuthenticatedAccount p,long id,String version,String reason){locked(p,id,version);return workflows.requestCancellation(p,id,reason);}
    /**
     * Chức năng: Nhân viên gửi yêu cầu duyệt phần giờ OT làm vượt khung đã đăng ký ban đầu.
     * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")}.
     * Xử lý & Kết quả: Khóa kiểm tra phiên bản qua {@code locked} rồi gọi {@code workflows.requestOverflow} tạo yêu cầu {@code OT_VUOT}.
     */
    @Transactional("scheduleTransactionManager") public long requestOverflow(AuthenticatedAccount p,long id,String version,String reason,List<OvertimeRequestWorkflowService.Window> windows){locked(p,id,version);return workflows.requestOverflow(p,id,reason,windows);}
    /**
     * Chức năng: Lấy hộp thư các yêu cầu hủy OT ({@code HUY_OT}) và OT vượt khung ({@code OT_VUOT}) có phân trang.
     * Đầu vào / Annotation: {@code @Transactional(value="scheduleTransactionManager", readOnly=true)}.
     * Xử lý & Kết quả: Áp dụng bộ lọc phạm vi và loại/trạng thái yêu cầu, gắn cờ {@code canDecide} cho người quản lý và trả về {@code PageResponse<Workflow>}.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public PageResponse<Workflow> inbox(AuthenticatedAccount p,boolean mine,LocalDate from,LocalDate to,String type,String status,int page){var f=new Filter(mine,from,to,null,null,null,null,null,null,page);var filter=filter(p,f);StringBuilder sql=new StringBuilder("SELECT r.*,o.overtime_id,o.employee_id,o.requested_start,CONCAT(e.employee_code,N' - ',e.full_name) employee_label,u.username processor FROM dbo.employee_requests r JOIN dbo.overtime_request_details d ON d.request_id=r.request_id JOIN dbo.overtime_requests o ON o.overtime_id=d.overtime_id JOIN dbo.employees e ON e.employee_id=o.employee_id LEFT JOIN dbo.accounts u ON u.account_id=r.processed_by WHERE r.request_type IN ('HUY_OT','OT_VUOT')").append(filter.sql());var args=new ArrayList<>(filter.args());if(type!=null&&!type.isBlank()){need(Set.of("HUY_OT","OT_VUOT").contains(type),"Loại yêu cầu không hợp lệ.");sql.append(" AND r.request_type=?");args.add(type);}if(status!=null&&!status.isBlank()){need(Set.of("CHO_DUYET","DA_DUYET","TU_CHOI").contains(status),"Trạng thái yêu cầu không hợp lệ.");sql.append(" AND r.status=?");args.add(status);}var list=db.query(sql+" ORDER BY r.submitted_at DESC,r.request_id DESC",(rs,n)->new Workflow(rs.getLong("request_id"),rs.getLong("overtime_id"),rs.getString("request_code"),rs.getString("employee_label"),rs.getString("request_type"),rs.getString("status"),rs.getString("reason"),rs.getObject("submitted_at",LocalDateTime.class),rs.getString("processor"),rs.getObject("processed_at",LocalDateTime.class),rs.getString("rejection_reason"),!mine&&rs.getString("status").equals("CHO_DUYET")&&can(p,core.get(p,rs.getLong("overtime_id")).request(),false),workflows.intervals(p,rs.getLong("request_id"))),args.toArray());return new PageResponse<>(page(list,page),page,20,list.size(),(list.size()+19)/20);}
    /**
     * Chức năng: Phê duyệt hoặc từ chối một yêu cầu luồng phụ ({@code HUY_OT} hoặc {@code OT_VUOT}).
     * Đầu vào / Annotation: {@code @Transactional("scheduleTransactionManager")}.
     * Xử lý & Kết quả: Kiểm tra kỳ lương chưa khóa, gọi {@code workflows.decide} và tính lại xem trước phút công nhận nếu duyệt {@code OT_VUOT}.
     */
    @Transactional("scheduleTransactionManager") public void decideRequest(AuthenticatedAccount p,long id,boolean approve,String reason,List<OvertimeRequestWorkflowService.DecisionWindow> accepted){var rows=db.queryForList("SELECT overtime_id FROM dbo.overtime_request_details WHERE request_id=?",Long.class,id);need(rows.size()==1,"Yêu cầu không tồn tại.");var o=core.get(p,rows.get(0)).request();writable(o.requestedStart(),o.requestedEnd());if(o.actualStart()!=null)writable(o.actualStart(),o.actualEnd()==null?o.requestedEnd():o.actualEnd());workflows.decide(p,id,approve,reason,accepted);if(approve&&"OT_VUOT".equals(db.queryForObject("SELECT request_type FROM dbo.employee_requests WHERE request_id=?",String.class,id)))core.previewConfirmation(p,o.overtimeId());}
}
