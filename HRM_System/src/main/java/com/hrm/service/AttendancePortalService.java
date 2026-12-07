package com.hrm.service;

import com.hrm.dto.AttendanceDTOs.*;
import com.hrm.dto.PageResponse;
import com.hrm.security.AuthenticatedAccount;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service trung tâm điều phối toàn bộ nghiệp vụ cổng chấm công (tra cứu bảng công, tự chấm công,
 * nhập/chỉnh sửa/xác nhận công, gửi và duyệt yêu cầu giải trình/bổ sung công).
 * Mọi thông tin danh tính, phạm vi dữ liệu, đồng hồ hệ thống và điều kiện thao tác đều do server kiểm soát.
 * @Service: Đăng ký Spring Service bean tầng nghiệp vụ cổng chấm công.
 */
/** Attendance page API. All identities, scopes, clocks and action eligibility are server-owned. */
@Service
public class AttendancePortalService {
    // Service gửi thông báo chấm công (tiêm tùy chọn nếu module thông báo được bật)
    @org.springframework.beans.factory.annotation.Autowired(required=false) private AttendanceNotifications notifications;
    /**
     * DTO ngữ cảnh màn hình chấm công: vai trò hiện tại, quyền tự chấm/quản lý, giờ server và số ngày hạn gửi yêu cầu.
     */
    public record Context(String role, boolean mine, boolean manage, LocalDateTime serverNow,
            int checkoutRequestDays, int correctionRequestDays) {}
    /**
     * DTO một dòng trên bảng chấm công theo ca làm việc, kèm trạng thái rà soát, bất thường và các cờ quyền thao tác.
     */
    public record Row(long scheduleId, Long attendanceId, long employeeId, String employeeLabel,
            String department, String shift, LocalDate workDate, LocalDateTime plannedStart,
            LocalDateTime plannedEnd, int plannedBreakMinutes, String breakDetailStatus,
            LocalDateTime actualStart, LocalDateTime actualEnd, int actualBreakMinutes,
            String attendanceResult, String verificationStatus, Long createdBy, Long updatedBy,
            Long confirmedBy, LocalDateTime confirmedAt, String correctionReason,
            String source, List<String> anomalies, boolean canEdit, boolean canConfirm,
            boolean canUnconfirm, Long entryRequestId, boolean canMarkAbsent, boolean canRequest, boolean canCheckIn, boolean canCheckOut, String version, String enteredByLabel, String updatedByLabel, String confirmedByLabel, boolean checkInReviewed,boolean checkOutReviewed,boolean canReviewCheckIn,boolean canReviewCheckOut,String checkInReviewer,LocalDateTime checkInReviewedAt,String checkOutReviewer,LocalDateTime checkOutReviewedAt, String supplementRequestStatus, String missingClockToRequest, boolean checkoutSupplementTooEarly) {}
    /**
     * DTO thống kê nhanh số lượng công chờ xác nhận, đã xác nhận, thiếu giờ, cần rà soát và yêu cầu đang mở.
     */
    public record Stats(long waiting, long confirmed, long missing, long review, long openRequests) {}
    /**
     * DTO kết quả tìm kiếm phân trang bảng chấm công kèm dữ liệu thống kê tổng quan.
     */
    public record Search(List<Row> items, int page, int size, long totalElements, int totalPages, Stats stats) {}
    /**
     * DTO biểu diễn khoảng thời gian nghỉ giải lao dự kiến trong ca làm việc.
     */
    public record Break(LocalDateTime start, LocalDateTime end) {}
    /**
     * DTO ghi nhận lịch sử kiểm toán (ai thao tác, hành động gì, lúc nào, lý do).
     */
    public record Audit(String action, String actor, LocalDateTime occurredAt, String reason) {}
    /**
     * DTO chi tiết một ca chấm công: dòng công, danh sách giờ nghỉ, lịch sử audit, trạng thái khóa kỳ công và các yêu cầu liên quan.
     */
    public record Detail(Row row, List<Break> breaks, List<Audit> audit, boolean periodLocked, List<Request> requests) {}
    /**
     * DTO thông tin một yêu cầu giải trình/bổ sung/điều chỉnh chấm công kèm quyền tiếp nhận và xử lý của người xem.
     */
    public record Request(long requestId, String requestCode, String requestType, String status,
            Long attendanceId, long scheduleId, String employeeLabel, LocalDate workDate,
            LocalDateTime originalStart, LocalDateTime originalEnd, int originalBreakMinutes,
            String originalResult, String originalVerification, String originalConfirmer,
            LocalDateTime proposedStart, LocalDateTime proposedEnd, int proposedBreakMinutes,
            String proposedResult, String reason, String sender, LocalDateTime submittedAt,
            LocalDateTime submissionDeadline, String receiver, LocalDateTime receivedAt,
            String processor, LocalDateTime processedAt, String decisionReason, LocalDateTime acceptedEnd,
            boolean canReceive, boolean canDecide, LocalDateTime processingDeadline, LocalDateTime acceptedStart, String adjustmentReason) {}
    /**
     * DTO chi tiết một yêu cầu chấm công kèm trạng thái ca công hiện tại và lịch sử thay đổi.
     */
    public record RequestDetail(Request request, Detail current, List<Audit> audit) {}
    /**
     * DTO đầu vào khi nhân viên gửi đề xuất bổ sung hoặc điều chỉnh chấm công.
     */
    public record Proposal(String type, long attendanceId, LocalDateTime actualStart,
            LocalDateTime actualEnd, int actualBreakMinutes, String attendanceResult, String reason, Long scheduleId) {
        /**
         * Chức năng: Constructor rút gọn giữ tương thích khi không truyền scheduleId (dùng cho yêu cầu gắn với attendanceId có sẵn).
         * Đầu vào: Thông tin loại yêu cầu, mã công, giờ vào/ra, phút nghỉ, kết quả công và lý do.
         * Xử lý & Kết quả: Gọi constructor chính với scheduleId = null.
         */
        public Proposal(String type,long attendanceId,LocalDateTime start,LocalDateTime end,int minutes,String result,String reason){this(type,attendanceId,start,end,minutes,result,reason,null);}
    }
    /**
     * DTO đầu vào khi HR/quản lý phê duyệt hoặc từ chối một yêu cầu chấm công (có thể điều chỉnh lại giờ được chấp thuận).
     */
    public record Decision(boolean approve, LocalDateTime acceptedEnd, String reason,LocalDateTime acceptedStart,String adjustmentReason) {
        /**
         * Chức năng: Constructor rút gọn khi chỉ cần truyền kết quả duyệt, giờ ra chấp nhận và lý do.
         * Đầu vào: approve, end (acceptedEnd), reason.
         * Xử lý & Kết quả: Gọi constructor chính với acceptedStart và adjustmentReason bằng null.
         */
        public Decision(boolean approve,LocalDateTime end,String reason){this(approve,end,reason,null,null);}
    }
    /**
     * Chức năng: Lấy thông tin cấu hình lịch làm việc/ngày nghỉ phục vụ hiển thị hạn xử lý trên giao diện.
     * Đầu vào: p (tài khoản đang đăng nhập).
     * Xử lý & Kết quả: Xác thực tài khoản qua actor(p) và gọi deadlinePolicy.calendarInfo() trả về Map cấu hình.
     */
    public Map<String,Object> calendarInfo(AuthenticatedAccount p){actor(p);return deadlinePolicy.calendarInfo();}
    /**
     * Record nội bộ đại diện người dùng đã xác thực lại từ CSDL (accountId, employeeId, roleCode).
     */
    private record Actor(long id, Long employee, String role) {}
    /**
     * Record nội bộ chứa đoạn SQL lọc phạm vi dữ liệu (WHERE) và danh sách tham số bind tương ứng.
     */
    private record Scope(String sql, List<Object> args) {}
    // Policy tính hạn xử lý theo lịch làm việc/ngày lễ của HR
    @org.springframework.beans.factory.annotation.Autowired
    private AttendancePortalDeadlinePolicy deadlinePolicy;
    private final JdbcTemplate db;
    private final AttendancePermissionService permissions;
    private final AttendanceService attendance;
    private final AttendanceSelfClockService selfClock;
    private final Clock clock;
    private final int checkoutDays;
    private final int correctionDays;
    /**
     * Chức năng: Khởi tạo AttendancePortalService với các dependency truy vấn, phân quyền, nghiệp vụ công và cấu hình hạn nộp yêu cầu.
     * Đầu vào / Annotation: @Qualifier("hrmBusinessClock") chọn đồng hồ nghiệp vụ; @Value đọc số ngày cho phép gửi yêu cầu bổ sung/điều chỉnh (mặc định 7 và 3 ngày).
     * Xử lý & Kết quả: Lưu các dependency và kiểm tra cấu hình số ngày phải >= 1.
     */
    public AttendancePortalService(JdbcTemplate db, AttendancePermissionService permissions,
            AttendanceService attendance, AttendanceSelfClockService selfClock,
            @Qualifier("hrmBusinessClock") Clock clock,
            @Value("${hrm.attendance.checkout-request-days:7}") int checkoutDays,
            @Value("${hrm.attendance.correction-request-days:3}") int correctionDays) {
        this.db=db;this.permissions=permissions;this.attendance=attendance;this.selfClock=selfClock;
        this.clock=clock;this.checkoutDays=checkoutDays;this.correctionDays=correctionDays;
        // Chặn cấu hình hạn gửi yêu cầu nhỏ hơn 1 ngày
        if(checkoutDays<1||correctionDays<1)throw new IllegalArgumentException("Invalid attendance deadline policy");
    }
    /**
     * Chức năng: Tạo ngoại lệ HTTP kèm thông điệp lỗi chuẩn hóa cho API chấm công.
     * Đầu vào: status (mã HTTP), text (thông báo lỗi tiếng Việt).
     * Xử lý & Kết quả: Trả về ResponseStatusException.
     */
    private static ResponseStatusException error(HttpStatus status,String text){return new ResponseStatusException(status,text);}
    /**
     * Chức năng: Lấy thời gian hiện tại phía server theo đồng hồ nghiệp vụ.
     * Đầu vào & Kết quả: Không nhận tham số, trả về LocalDateTime hiện tại.
     */
    private LocalDateTime now(){return LocalDateTime.now(clock);}
    /**
     * Chức năng: Xác thực lại danh tính, trạng thái hoạt động và vai trò của tài khoản từ CSDL (không tin hoàn toàn token cũ).
     * Đầu vào: p (thông tin tài khoản từ lớp bảo mật).
     * Xử lý & Kết quả: Kiểm tra tài khoản active, khớp employeeId/roleCode và thuộc ADMIN/HR/EMPLOYEE; ném 401/403 nếu sai lệch, trả về Actor.
     */
    private Actor actor(AuthenticatedAccount p){
        if(p==null||p.accountId()==null)throw error(HttpStatus.UNAUTHORIZED,"Vui lòng đăng nhập lại.");
        var rows=db.query("""
            SELECT a.account_id,a.employee_id,r.role_code FROM dbo.accounts a JOIN dbo.roles r ON r.role_id=a.role_id
            WHERE a.account_id=? AND a.is_active=1
            """,(rs,n)->new Actor(rs.getLong(1),rs.getObject(2,Long.class),rs.getString(3)),p.accountId());
        // Chặn nếu tài khoản bị khóa hoặc quyền/nhân viên gắn với tài khoản vừa thay đổi so với phiên đăng nhập
        if(rows.size()!=1||!Objects.equals(rows.get(0).employee(),p.employeeId())||!rows.get(0).role().equals(p.roleCode()))
            throw error(HttpStatus.FORBIDDEN,"Quyền tài khoản đã thay đổi.");
        Actor a=rows.get(0);
        // Chỉ ADMIN, HR, EMPLOYEE được vào cổng chấm công; riêng HR và EMPLOYEE bắt buộc phải liên kết hồ sơ nhân viên
        if(!Set.of("ADMIN","HR","EMPLOYEE").contains(a.role())||(!a.role().equals("ADMIN")&&a.employee()==null))
            throw error(HttpStatus.FORBIDDEN,"Tài khoản không có quyền chấm công.");
        return a;
    }
    /**
     * Chức năng: Cung cấp thông tin ngữ cảnh ban đầu cho giao diện cổng chấm công của người dùng.
     * Đầu vào: p (tài khoản đang đăng nhập).
     * Xử lý & Kết quả: Kiểm tra quyền chấm công cá nhân và quyền quản lý công để trả về Context.
     */
    public Context context(AuthenticatedAccount p){Actor a=actor(p);return new Context(a.role(),!a.role().equals("ADMIN"),has(a,AttendancePermissionService.MANAGE),now(),checkoutDays,correctionDays);}
    /**
     * Chức năng: Kiểm tra tài khoản quản lý có được cấp một mã quyền chấm công cụ thể hay không.
     * Đầu vào: a (Actor hiện tại), permission (mã quyền cần kiểm tra).
     * Xử lý & Kết quả: Trả về false ngay nếu là EMPLOYEE; ngược lại truy vấn role_permissions và trả về true nếu có quyền.
     */
    private boolean has(Actor a,String permission){
        if(a.role().equals("EMPLOYEE"))return false;
        Long n=db.queryForObject("""
          SELECT COUNT_BIG(*) FROM dbo.accounts a JOIN dbo.role_permissions rp ON rp.role_id=a.role_id
          JOIN dbo.permissions p ON p.permission_id=rp.permission_id WHERE a.account_id=? AND p.permission_code=?
          """,Long.class,a.id(),permission);return n!=null&&n>0;
    }
    /**
     * Chức năng: Xây dựng điều kiện SQL giới hạn phạm vi dữ liệu chấm công theo chế độ xem cá nhân hoặc quản lý.
     * Đầu vào: a (Actor), mine (true = xem công của bản thân, false = xem công nhân viên thuộc phạm vi quản lý).
     * Xử lý & Kết quả: Chặn ADMIN tự chấm công; nếu xem quản lý thì kiểm tra quyền MANAGE và lọc theo phòng ban HR phụ trách (loại trừ chính HR đó).
     */
    private Scope scope(Actor a, boolean mine){
        if(mine){if(a.role().equals("ADMIN"))throw error(HttpStatus.FORBIDDEN,"ADMIN không chấm công cá nhân.");return new Scope(" AND s.employee_id=?",new ArrayList<>(List.of(a.employee())));}
        permissions.requirePermission(a.id(),AttendancePermissionService.MANAGE);
        if(a.role().equals("ADMIN"))return new Scope("",new ArrayList<>());
        // HR chỉ thấy dữ liệu chấm công của nhân viên khác thuộc phòng ban được phân công quản lý còn hiệu lực
        return new Scope("""
          AND s.employee_id<>?
          AND EXISTS(SELECT 1 FROM dbo.employee_assignments ea JOIN dbo.hr_department_scopes hs ON hs.department_id=ea.department_id
             WHERE ea.employee_id=s.employee_id AND ea.effective_from<=s.work_date AND (ea.effective_to IS NULL OR ea.effective_to>s.work_date)
             AND hs.hr_account_id=? AND hs.revoked_at IS NULL AND hs.effective_from<=SYSUTCDATETIME()
             AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME()))
          """,new ArrayList<>(List.of(a.employee(),a.id())));
    }
    // Mệnh đề FROM/JOIN dùng chung cho truy vấn danh sách và chi tiết ca chấm công (gắn kèm phòng ban tại ngày làm việc)
    private static final String FROM="""
      FROM dbo.work_schedules s JOIN dbo.employees e ON e.employee_id=s.employee_id
      LEFT JOIN dbo.work_shifts w ON w.shift_id=s.shift_id
      LEFT JOIN dbo.attendance_records ar ON ar.schedule_id=s.schedule_id AND ar.invalidated_at IS NULL
      LEFT JOIN dbo.accounts entered_account ON entered_account.account_id=ar.created_by
      LEFT JOIN dbo.accounts updated_account ON updated_account.account_id=ar.updated_by
      LEFT JOIN dbo.accounts confirmed_account ON confirmed_account.account_id=ar.confirmed_by
      OUTER APPLY(SELECT TOP(1) d.department_id,d.department_name FROM dbo.employee_assignments ea
        JOIN dbo.departments d ON d.department_id=ea.department_id WHERE ea.employee_id=s.employee_id
        AND ea.effective_from<=s.work_date AND (ea.effective_to IS NULL OR ea.effective_to>s.work_date)
        ORDER BY ea.effective_from DESC,ea.assignment_id DESC) dep
      WHERE s.cancelled_at IS NULL
      """;
    // Danh sách cột SELECT dùng chung để ánh xạ sang AttendancePortalService.Row
    private static final String FIELDS="""
      SELECT s.schedule_id,ar.attendance_id,s.employee_id,CONCAT(e.employee_code,N' - ',e.full_name) employee_label,
        dep.department_name,CONCAT(w.shift_code,N' - ',w.shift_name) shift_label,s.work_date,s.planned_start,s.planned_end,
        s.planned_break_minutes,s.break_detail_status,ar.actual_start,ar.actual_end,ar.actual_break_minutes,
        ar.attendance_result,ar.verification_status,ar.created_by,ar.updated_by,ar.confirmed_by,ar.confirmed_at,ar.correction_reason,ar.row_version attendance_version,ar.check_in_reviewed_value,ar.check_in_reviewed_at,ar.check_out_reviewed_value,ar.check_out_reviewed_at,
        (SELECT username FROM dbo.accounts WHERE account_id=ar.check_in_reviewed_by) check_in_reviewer,
        (SELECT username FROM dbo.accounts WHERE account_id=ar.check_out_reviewed_by) check_out_reviewer,
        CASE WHEN entered_account.employee_id=ar.employee_id THEN e.full_name COLLATE DATABASE_DEFAULT ELSE entered_account.username COLLATE DATABASE_DEFAULT END entered_by_label,
        updated_account.username updated_by_label,confirmed_account.username confirmed_by_label,
        (SELECT TOP (1) r.status FROM dbo.attendance_portal_requests r
         WHERE r.schedule_id=s.schedule_id AND r.request_type IN ('MISSING_ATTENDANCE','MISSING_CHECKOUT')
         ORDER BY r.submitted_at DESC,r.request_id DESC) supplement_request_status
      """;
    /**
     * Chức năng: Kiểm tra ngày làm việc có nằm trong kỳ công/bảng lương đã khóa, đã công bố hoặc đã chốt hay không.
     * Đầu vào: date (ngày làm việc cần kiểm tra).
     * Xử lý & Kết quả: Truy vấn payroll_periods và payroll_batches với HOLDLOCK; trả về true nếu kỳ đã bị khóa.
     */
    private boolean locked(LocalDate date){Long n=db.queryForObject("""
        SELECT COUNT_BIG(*) FROM dbo.payroll_periods p WITH(HOLDLOCK) JOIN dbo.payroll_batches b WITH(HOLDLOCK) ON b.period_id=p.period_id
        WHERE p.period_start<=? AND p.period_end>=? AND (b.locked_at IS NOT NULL OR b.published_at IS NOT NULL OR b.status='DA_CHOT')
        """,Long.class,date,date);return n==null||n>0;}
    /**
     * Chức năng: Kiểm tra bản ghi công có từng được tạo hoặc chỉnh sửa bởi một tài khoản cụ thể hay không (phục vụ kiểm tra độc lập HR).
     * Đầu vào: id (mã bản ghi công), actor (ID tài khoản cần kiểm tra).
     * Xử lý & Kết quả: Đếm log trong audit_logs theo các action tạo/sửa/áp dụng yêu cầu công; trả về true nếu có vết chỉnh sửa.
     */
    private boolean editedBy(long id,long actor){Long n=db.queryForObject("""
        SELECT COUNT_BIG(*) FROM dbo.audit_logs WHERE target_table='attendance_records' AND target_record_key=?
        AND actor_account_id=? AND action IN ('ATTENDANCE_CREATE','ATTENDANCE_CORRECT','ATTENDANCE_CORRECTION_APPLIED','ATTENDANCE_PORTAL_REQUEST_APPLIED')
        """,Long.class,Long.toString(id),actor);return n==null||n>0;}
    /**
     * Chức năng: Kiểm tra bản ghi công có đang gắn với yêu cầu giải trình/điều chỉnh chưa kết thúc hay không.
     * Đầu vào: id (mã bản ghi công).
     * Xử lý & Kết quả: Đếm yêu cầu ở trạng thái CHO_XU_LY hoặc DANG_XU_LY; trả về true nếu có yêu cầu đang mở.
     */
    private boolean open(long id){Long n=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.attendance_portal_requests WHERE attendance_id=? AND status IN ('CHO_XU_LY','DANG_XU_LY')",Long.class,id);return n==null||n>0;}
    /**
     * Chức năng: Ánh xạ một dòng ResultSet thành DTO Row, đồng thời tính toán các bất thường và toàn bộ cờ quyền thao tác trên server.
     * Đầu vào: rs (ResultSet), a (Actor đang xem), mine (chế độ cá nhân hay quản lý).
     * Xử lý & Kết quả: Tính các bất thường (VANG, THIEU_VAO, THIEU_RA, DI_MUON, VE_SOM, NGOAI_LICH, CHONG_LAN), kiểm tra khóa kỳ lương, tính độc lập của HR và trả về Row.
     */
    private Row map(java.sql.ResultSet rs,Actor a,boolean mine)throws java.sql.SQLException{
        long sid=rs.getLong("schedule_id"); Long id=rs.getObject("attendance_id",Long.class);
        LocalDate date=rs.getDate("work_date").toLocalDate();LocalDateTime ps=rs.getObject("planned_start",LocalDateTime.class),pe=rs.getObject("planned_end",LocalDateTime.class);
        LocalDateTime ai=rs.getObject("actual_start",LocalDateTime.class),ao=rs.getObject("actual_end",LocalDateTime.class);
        String result=rs.getString("attendance_result"),verification=rs.getString("verification_status");
        Long creator=rs.getObject("created_by",Long.class),updater=rs.getObject("updated_by",Long.class),confirmer=rs.getObject("confirmed_by",Long.class);
        var anomalies=new ArrayList<String>();
        // Phân tích các bất thường chấm công dựa trên giờ kế hoạch, giờ thực tế và thời điểm hiện tại
        if("VANG".equals(result))anomalies.add("VANG");
        else {if(ai==null&&now().isAfter(pe))anomalies.add("THIEU_VAO");if(ai!=null&&ao==null&&now().isAfter(pe.plusHours(2)))anomalies.add("THIEU_RA");
          if(ai!=null&&ai.isAfter(ps.plusMinutes(15)))anomalies.add("DI_MUON");if(ao!=null&&ao.isBefore(pe))anomalies.add("VE_SOM");
          if(ai!=null&&ai.isBefore(ps)||ao!=null&&ao.isAfter(pe))anomalies.add("NGOAI_LICH");}
        boolean periodLocked=locked(date),pending=openSchedule(sid);
        boolean access=!mine; if(access)try{permissions.requireAttendanceAccess(a.id(),rs.getLong("employee_id"),date,AttendancePermissionService.MANAGE);}catch(ResponseStatusException ex){if(ex.getStatusCode()!=HttpStatus.FORBIDDEN)throw ex;access=false;}
        // Phát hiện trùng lặp khoảng thời gian làm việc với bản ghi công hợp lệ khác của cùng nhân viên
        if(ai!=null&&ao!=null&&Boolean.TRUE.equals(db.queryForObject("SELECT CASE WHEN EXISTS(SELECT 1 FROM dbo.attendance_records a WHERE a.employee_id=? AND a.attendance_id<>? AND a.invalidated_at IS NULL AND a.actual_start<? AND a.actual_end>?) THEN CAST(1 AS bit) ELSE CAST(0 AS bit) END",Boolean.class,rs.getLong("employee_id"),id,ao,ai)))anomalies.add("CHONG_LAN");
        // Nguyên tắc kiểm soát chéo: HR không được tự xác nhận công do chính mình tạo hoặc từng chỉnh sửa
        boolean independent=!a.role().equals("HR")||(creator!=null&&!Objects.equals(creator,a.id())&&!Objects.equals(updater,a.id())&&!editedBy(id==null?0:id,a.id()));
        boolean inReviewed=ai!=null&&ai.equals(rs.getObject("check_in_reviewed_value",LocalDateTime.class))&&rs.getObject("check_in_reviewed_at")!=null;
        boolean outReviewed=ao!=null&&ao.equals(rs.getObject("check_out_reviewed_value",LocalDateTime.class))&&rs.getObject("check_out_reviewed_at")!=null;
        boolean reviewAccess=access&&id!=null&&!periodLocked&&!pending&&independent&&has(a,AttendancePermissionService.CONFIRM)&&"CHUA_XAC_NHAN".equals(verification);
        boolean canConfirm=access&&id!=null&&!periodLocked&&!pending&&independent&&has(a,AttendancePermissionService.CONFIRM)
          &&"CHUA_XAC_NHAN".equals(verification)&&("VANG".equals(result)||ai!=null&&ao!=null&&inReviewed&&outReviewed);
        boolean canUnconfirm=access&&id!=null&&!periodLocked&&!pending&&has(a,AttendancePermissionService.UNCONFIRM)&&"DA_XAC_NHAN".equals(verification)
          &&(!a.role().equals("HR")||!Objects.equals(confirmer,a.id()));
        boolean request=mine&&!periodLocked&&!pending&&((id==null&&now().isAfter(pe)&&!now().isAfter(deadline(pe.toLocalDate(),"MISSING_ATTENDANCE"))))||mine&&id!=null&&!periodLocked&&!pending&&(("CHUA_XAC_NHAN".equals(verification)&&(ao!=null||ai==null&&now().isAfter(pe))&&!now().isBefore(ps)&&!now().isAfter(deadline(pe.toLocalDate(),"UNCONFIRMED_CORRECTION")))
          ||("CHUA_XAC_NHAN".equals(verification)&&ai!=null&&ao==null&&now().isAfter(pe)&&!now().isAfter(deadline(pe.toLocalDate(),"MISSING_CHECKOUT"))));
        Long entryRequestId=null;
        // Nếu ca chưa có công nhưng nhân viên đã gửi yêu cầu MISSING_ATTENDANCE, gắn sẵn requestId để quản lý mở xử lý nhanh
        if(access&&id==null&&has(a,AttendancePermissionService.CONFIRM)&&!Objects.equals(a.employee(),rs.getLong("employee_id"))){
            var requestIds=db.queryForList("SELECT TOP(1) request_id FROM dbo.attendance_portal_requests WHERE schedule_id=? AND request_type='MISSING_ATTENDANCE' AND submitted_by<>? AND (status='CHO_XU_LY' OR status='DANG_XU_LY' AND received_by=?) ORDER BY request_id DESC",Long.class,sid,a.id(),a.id());
            if(!requestIds.isEmpty())entryRequestId=requestIds.get(0);
        }
        String source=id==null?"—":Boolean.TRUE.equals(db.queryForObject("SELECT CASE WHEN EXISTS(SELECT 1 FROM dbo.audit_logs WHERE target_table='attendance_records' AND target_record_key=? AND action='ATTENDANCE_SELF_CHECK_IN') THEN CAST(1 AS bit) ELSE CAST(0 AS bit) END",Boolean.class,Long.toString(id)))?"Tự chấm công":"Nhập thủ công / dữ liệu cũ";
        return new Row(sid,id,rs.getLong("employee_id"),rs.getString("employee_label"),rs.getString("department_name"),rs.getString("shift_label"),date,ps,pe,rs.getInt("planned_break_minutes"),rs.getString("break_detail_status"),ai,ao,rs.getInt("actual_break_minutes"),result,verification,creator,updater,confirmer,rs.getObject("confirmed_at",LocalDateTime.class),rs.getString("correction_reason"),source,anomalies,
          access&&!periodLocked&&!pending&&id!=null&&"CHUA_XAC_NHAN".equals(verification),canConfirm,canUnconfirm,entryRequestId,access&&(id==null||!"VANG".equals(result)&&"CHUA_XAC_NHAN".equals(verification)&&(ai==null||ao==null))&&!periodLocked&&!pending&&now().isAfter(deadline(pe.toLocalDate(),"MISSING_ATTENDANCE")),request,
          mine&&id==null&&AttendanceClockPolicy.checkIn(ps,pe,now()).allowed(),mine&&ai!=null&&ao==null&&"CHUA_XAC_NHAN".equals(verification)&&AttendanceClockPolicy.checkOut(ps,pe,ai,now()).allowed(),rs.getBytes("attendance_version")==null?null:Base64.getEncoder().encodeToString(rs.getBytes("attendance_version")),rs.getString("entered_by_label"),rs.getString("updated_by_label"),rs.getString("confirmed_by_label"),inReviewed,outReviewed,reviewAccess&&ai!=null&&!inReviewed,reviewAccess&&ao!=null&&!outReviewed,rs.getString("check_in_reviewer"),rs.getObject("check_in_reviewed_at",LocalDateTime.class),rs.getString("check_out_reviewer"),rs.getObject("check_out_reviewed_at",LocalDateTime.class),mine?rs.getString("supplement_request_status"):null,
          access&&!periodLocked&&!pending?missingClockToRequest(id,verification,result,ai,ao,pe):null,
          mine&&!periodLocked&&!pending&&ao==null&&(id==null||"CHUA_XAC_NHAN".equals(verification))
            &&!now().isBefore(ps)&&!now().isAfter(pe));
    }
    /**
     * Chức năng: Xác định loại mốc công còn thiếu của ca làm việc (BOTH, IN, OUT) để quản lý gửi nhắc nhở bổ sung.
     * Đầu vào: id (mã công), verification (trạng thái xác nhận), result (kết quả công), start/end (giờ thực tế), plannedEnd (giờ kết thúc ca).
     * Xử lý & Kết quả: Chỉ tính khi ca đã kết thúc và còn trong hạn giải trình; trả về BOTH, IN, OUT hoặc null nếu không cần nhắc.
     */
    private String missingClockToRequest(Long id, String verification, String result,
            LocalDateTime start, LocalDateTime end, LocalDateTime plannedEnd) {
        if (now().isBefore(plannedEnd) || now().isAfter(deadline(plannedEnd.toLocalDate(), "MISSING_ATTENDANCE"))) {
            return null;
        }
        if (id == null) return "BOTH";
        if (!"CHUA_XAC_NHAN".equals(verification) || !"DI_LAM".equals(result)) return null;
        if (start == null) return end == null ? "BOTH" : "IN";
        return end == null && now().isAfter(plannedEnd) ? "OUT" : null;
    }

    /**
     * Chức năng: Gửi thông báo nhắc nhân viên bổ sung chấm công (vào/ra) cho ca bị thiếu giờ còn trong hạn giải trình.
     * Đầu vào / Annotation: principal (tài khoản quản lý), scheduleId (mã ca làm việc); @Transactional("scheduleTransactionManager") bảo toàn khóa và gửi thông báo.
     * Xử lý & Kết quả: Khóa nhân viên, kiểm tra quyền MANAGE và điều kiện thiếu công rồi gọi notifications.remindMissingClock.
     */
    @Transactional("scheduleTransactionManager")
    public void remindMissingClock(AuthenticatedAccount principal, long scheduleId) {
        Actor manager = actor(principal);
        Row row = detail(principal, false, scheduleId).row();
        employeeLock(row.employeeId());
        row = detail(principal, false, scheduleId).row();
        permissions.requireAttendanceAccess(manager.id(), row.employeeId(), row.workDate(), AttendancePermissionService.MANAGE);
        String missing = row.missingClockToRequest();
        // Chỉ gửi nhắc khi ca vẫn còn thiếu giờ và nằm trong thời hạn bổ sung
        if (missing == null) {
            throw error(HttpStatus.CONFLICT, "Ca không còn đủ điều kiện gửi nhắc bổ sung công.");
        }
        if (notifications == null) {
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "Chưa bật thông báo chấm công.");
        }
        notifications.remindMissingClock(row.scheduleId(), row.employeeId(), manager.id(), missing,
            deadline(row.plannedEnd().toLocalDate(), "MISSING_ATTENDANCE"));
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của khoảng ngày tìm kiếm (tối đa 366 ngày) và chỉ số trang.
     * Đầu vào: from, to (khoảng ngày), page (số trang >= 0 và <= 100000).
     * Xử lý & Kết quả: Ném 400 Bad Request nếu thiếu ngày, ngày kết thúc trước ngày bắt đầu hoặc vượt quá 366 ngày.
     */
    private void range(LocalDate from,LocalDate to,int page){if(from==null||to==null||to.isBefore(from)||to.isAfter(from.plusDays(366))||page<0||page>100000)throw error(HttpStatus.BAD_REQUEST,"Khoảng ngày tối đa 366 ngày, phân trang phải hợp lệ.");}
    /**
     * Chức năng: Tạo phạm vi truy vấn SQL các bản ghi công đang ở trạng thái CHUA_XAC_NHAN thuộc quyền quản lý.
     * Đầu vào: p (tài khoản đang đăng nhập).
     * Xử lý & Kết quả: Ghép điều kiện scope(actor(p), false) với lọc verification_status = 'CHUA_XAC_NHAN'.
     */
    private Scope pendingScope(AuthenticatedAccount p) {
        Scope scoped=scope(actor(p),false);
        return new Scope(FROM+scoped.sql()+" AND ar.verification_status='CHUA_XAC_NHAN'",scoped.args());
    }
    /**
     * Chức năng: Đếm tổng số bản ghi chấm công đang chờ xác nhận trong phạm vi quản lý.
     * Đầu vào / Annotation: p (tài khoản quản lý); @Transactional(..., readOnly=true) tối ưu cho truy vấn chỉ đọc.
     * Xử lý & Kết quả: Thực thi COUNT_BIG trên pendingScope và trả về số lượng.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public long pendingCount(AuthenticatedAccount p) {
        var pending=pendingScope(p);
        return db.queryForObject("SELECT COUNT_BIG(*) "+pending.sql(),Long.class,pending.args().toArray());
    }
    /**
     * Chức năng: Lấy danh sách phân trang các bản ghi chấm công đang chờ xác nhận (mỗi trang 20 dòng).
     * Đầu vào / Annotation: p (tài khoản quản lý), page (chỉ số trang); @Transactional(..., readOnly=true).
     * Xử lý & Kết quả: Kiểm tra page hợp lệ, đếm tổng và truy vấn OFFSET/FETCH rồi ánh xạ sang Search.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public Search pending(AuthenticatedAccount p,int page) {
        if(page<0||page>100000)throw error(HttpStatus.BAD_REQUEST,"Phân trang không hợp lệ.");
        var a=actor(p);var pending=pendingScope(p);
        long total=db.queryForObject("SELECT COUNT_BIG(*) "+pending.sql(),Long.class,pending.args().toArray());
        var args=new ArrayList<Object>(pending.args());args.add(page*20);args.add(20);
        var rows=db.query(FIELDS+pending.sql()+" ORDER BY s.work_date,s.schedule_id OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",(rs,n)->map(rs,a,false),args.toArray());
        return new Search(rows,page,20,total,(int)((total+19)/20),null);
    }
    /**
     * Chức năng: Tìm kiếm bảng chấm công mặc định (20 dòng/trang, có kèm thống kê, không lọc theo employeeId).
     * Đầu vào / Annotation: @Transactional(..., readOnly=true); các tiêu chí lọc thời gian, từ khóa, phòng ban, trạng thái, bất thường.
     * Xử lý & Kết quả: Ủy quyền sang hàm search đầy đủ.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public Search search(AuthenticatedAccount p,boolean mine,LocalDate from,LocalDate to,String q,Long department,String verification,String anomaly,int page){
        return search(p,mine,from,to,q,department,null,verification,anomaly,page,20,true);
    }
    /**
     * Chức năng: Tìm kiếm bảng chấm công có tùy chỉnh kích thước trang và mã nhân viên (luôn kèm thống kê).
     * Đầu vào / Annotation: @Transactional(..., readOnly=true); bổ sung employeeId và size.
     * Xử lý & Kết quả: Ủy quyền sang hàm search đầy đủ với includeStats = true.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public Search search(AuthenticatedAccount p,boolean mine,LocalDate from,LocalDate to,String q,Long department,Long employeeId,String verification,String anomaly,int page,int size){
        return search(p,mine,from,to,q,department,employeeId,verification,anomaly,page,size,true);
    }
    /**
     * Chức năng: Tìm kiếm, lọc và phân trang dữ liệu chấm công theo nhiều tiêu chí, kèm tính toán thống kê tổng hợp.
     * Đầu vào / Annotation: p (tài khoản), mine (cá nhân/quản lý), from/to (ngày), q (mã/tên NV không dấu), department, employeeId, verification, anomaly, page/size, includeStats; @Transactional(..., readOnly=true).
     * Xử lý & Kết quả: Kiểm tra phạm vi quyền và bộ lọc, chuẩn hóa từ khóa tiếng Việt không dấu để tìm LIKE, phân trang OFFSET/FETCH và tổng hợp Stats nếu cần.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public Search search(AuthenticatedAccount p,boolean mine,LocalDate from,LocalDate to,String q,Long department,Long employeeId,String verification,String anomaly,int page,int size,boolean includeStats){
        Actor a=actor(p);range(from,to,page);Scope scope=scope(a,mine);
        int pageSize=Math.max(1,Math.min(size,100));
        StringBuilder where=new StringBuilder(FROM).append(scope.sql()).append(" AND s.work_date BETWEEN ? AND ?");
        List<Object> args=new ArrayList<>(scope.args());args.add(from);args.add(to);
        if(employeeId!=null){if(employeeId<=0)throw error(HttpStatus.BAD_REQUEST,"Nhân viên không hợp lệ.");where.append(" AND s.employee_id=?");args.add(employeeId);}
        // Chuẩn hóa từ khóa tìm kiếm tiếng Việt (bỏ dấu, đổi đ->d, escape ký tự wildcard SQL) trước khi so khớp LIKE không phân biệt hoa thường
        if(q!=null&&!q.isBlank()){if(q.length()>200||q.trim().matches("-\\d+(\\.\\d+)?"))throw error(HttpStatus.BAD_REQUEST,"Mã hoặc tên nhân viên không hợp lệ.");String normalized=java.text.Normalizer.normalize(q.trim().replaceAll("\\s+"," ").replace('—','-').replace('–','-'),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","").replace('đ','d').replace('Đ','D');String text="%"+normalized.replace("[","[[]").replace("%","[%]").replace("_","[_]")+"%";where.append(" AND (e.employee_code COLLATE Latin1_General_100_CI_AI LIKE ? OR REPLACE(REPLACE(CONCAT(e.employee_code,N' - ',e.full_name),N'đ',N'd'),N'Đ',N'D') COLLATE Latin1_General_100_CI_AI LIKE ?)");args.add(text);args.add(text);}
        if(department!=null){if(department<=0)throw error(HttpStatus.BAD_REQUEST,"Phòng ban không hợp lệ.");where.append(" AND dep.department_id=?");args.add(department);}
        if(verification!=null&&!verification.isBlank()){if(!Set.of("CHUA_XAC_NHAN","DA_XAC_NHAN","CHUA_CO_CONG","CHUA_HOAN_TAT").contains(verification))throw error(HttpStatus.BAD_REQUEST,"Trạng thái không hợp lệ.");if(verification.equals("CHUA_CO_CONG"))where.append(" AND ar.attendance_id IS NULL");else if(verification.equals("CHUA_HOAN_TAT"))where.append(" AND (ar.attendance_id IS NULL OR ar.verification_status='CHUA_XAC_NHAN')");else {where.append(" AND ar.verification_status=?");args.add(verification);}}
        String late="ar.actual_start>DATEADD(minute,15,s.planned_start)",early="ar.actual_end<s.planned_end",mi="ar.actual_start IS NULL AND s.planned_end<?",mo="ar.actual_start IS NOT NULL AND ar.actual_end IS NULL AND DATEADD(hour,2,s.planned_end)<?";
        if(anomaly!=null&&!anomaly.isBlank()){switch(anomaly){case "DI_MUON"->where.append(" AND ").append(late);case "VE_SOM"->where.append(" AND ").append(early);case "VANG"->where.append(" AND ar.attendance_result='VANG'");case "THIEU_GIO"->{where.append(" AND ( (").append(mi).append(") OR (").append(mo).append(")) AND (ar.attendance_result IS NULL OR ar.attendance_result<>'VANG')");args.add(now());args.add(now());}default->throw error(HttpStatus.BAD_REQUEST,"Bất thường không hợp lệ.");}}
        Long count=db.queryForObject("SELECT COUNT_BIG(*) "+where,Long.class,args.toArray());long total=count==null?0:count;
        List<Object> paged=new ArrayList<>(args);paged.add(page*pageSize);paged.add(pageSize);
        List<Row> items=db.query(FIELDS+where+" ORDER BY s.work_date DESC,s.schedule_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",(rs,n)->map(rs,a,mine),paged.toArray());
        Stats stats=null;
        // Chỉ chạy truy vấn tổng hợp Stats khi giao diện yêu cầu (tránh tốn chi phí ở các lời gọi phụ)
        if(includeStats){
            List<Object> statArgs=new ArrayList<>();statArgs.add(now());statArgs.add(now());statArgs.addAll(args);
            stats=db.queryForObject("""
              SELECT COALESCE(SUM(CASE WHEN ar.verification_status='CHUA_XAC_NHAN' THEN CAST(1 AS bigint) ELSE 0 END),0),
              COALESCE(SUM(CASE WHEN ar.verification_status='DA_XAC_NHAN' THEN CAST(1 AS bigint) ELSE 0 END),0),
              COALESCE(SUM(CASE WHEN (ar.attendance_result IS NULL OR ar.attendance_result<>'VANG') AND
                ((ar.actual_start IS NULL AND s.planned_end<?) OR (ar.actual_start IS NOT NULL AND ar.actual_end IS NULL AND DATEADD(hour,2,s.planned_end)<?)) THEN CAST(1 AS bigint) ELSE 0 END),0),
              COALESCE(SUM(CASE WHEN ar.actual_start>DATEADD(minute,15,s.planned_start) OR ar.actual_end<s.planned_end OR ar.attendance_result='VANG' THEN CAST(1 AS bigint) ELSE 0 END),0)
              """+where,(rs,n)->new Stats(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getLong(4),openCount(a,mine)),statArgs.toArray());
        }
        return new Search(items,page,pageSize,total,(int)((total+pageSize-1)/pageSize),stats);
    }
    /**
     * Chức năng: Lấy danh sách lịch sử kiểm toán (audit_logs) của một bản ghi bảng bất kỳ.
     * Đầu vào: table (tên bảng mục tiêu), id (khóa bản ghi mục tiêu).
     * Xử lý & Kết quả: Truy vấn dbo.audit_logs kết hợp tên tài khoản thực hiện, sắp xếp mới nhất trước.
     */
    private List<Audit> auditList(String table,long id){return db.query("""
        SELECT a.action,COALESCE(u.username,N'Hệ thống'),a.occurred_at,a.reason FROM dbo.audit_logs a
        LEFT JOIN dbo.accounts u ON u.account_id=a.actor_account_id WHERE a.target_table=? AND a.target_record_key=? ORDER BY a.occurred_at DESC,a.audit_id DESC
        """,(rs,n)->new Audit(rs.getString(1),rs.getString(2),rs.getObject(3,LocalDateTime.class),rs.getString(4)),table,Long.toString(id));}
    /**
     * Chức năng: Xem chi tiết một ca chấm công gồm thông tin công, giờ nghỉ giải lao, lịch sử audit và các yêu cầu liên quan.
     * Đầu vào / Annotation: p (tài khoản), mine (chế độ cá nhân/quản lý), scheduleId (mã ca); @Transactional(..., readOnly=true).
     * Xử lý & Kết quả: Kiểm tra phạm vi xem hợp lệ, tải breaks, related requests, gộp lịch sử audit theo thời gian giảm dần và trả về Detail.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public Detail detail(AuthenticatedAccount p,boolean mine,long scheduleId){Actor a=actor(p);Scope scope=scope(a,mine);List<Object> args=new ArrayList<>(scope.args());args.add(scheduleId);
        var rows=db.query(FIELDS+FROM+scope.sql()+" AND s.schedule_id=?",(rs,n)->map(rs,a,mine),args.toArray());if(rows.size()!=1)throw error(HttpStatus.NOT_FOUND,"Không tìm thấy lịch trong phạm vi được xem.");Row row=rows.get(0);
        var breaks=db.query("SELECT break_start,break_end FROM dbo.work_schedule_breaks WHERE schedule_id=? AND superseded_at IS NULL ORDER BY break_start",(rs,n)->new Break(rs.getObject(1,LocalDateTime.class),rs.getObject(2,LocalDateTime.class)),scheduleId);
        var related=db.query(REQUEST_FIELDS+REQUEST_FROM+" AND s.schedule_id=? ORDER BY r.submitted_at DESC,r.request_id DESC",(rs,n)->mapRequest(rs,a),scheduleId);
        var history=new ArrayList<Audit>();
        if(row.attendanceId()!=null)history.addAll(auditList("attendance_records",row.attendanceId()));
        for(Request request:related)history.addAll(auditList("attendance_portal_requests",request.requestId()));
        history.sort(Comparator.comparing(Audit::occurredAt).reversed());
        return new Detail(row,breaks,history,locked(row.workDate()),related);
    }
    /**
     * Chức năng: Lấy danh sách phòng ban thuộc phạm vi quản lý chấm công của tài khoản hiện tại (dùng cho bộ lọc giao diện).
     * Đầu vào: p (tài khoản ADMIN hoặc HR có quyền MANAGE).
     * Xử lý & Kết quả: ADMIN thấy toàn bộ phòng ban; HR chỉ thấy phòng ban đang được phân công quản lý còn hiệu lực.
     */
    public List<Map<String,Object>> departments(AuthenticatedAccount p){Actor a=actor(p);scope(a,false);return db.queryForList("""
        SELECT DISTINCT d.department_id departmentId,d.department_name departmentName FROM dbo.departments d
        WHERE ?='ADMIN' OR EXISTS(SELECT 1 FROM dbo.hr_department_scopes h WHERE h.department_id=d.department_id AND h.hr_account_id=? AND h.revoked_at IS NULL
          AND h.effective_from<=SYSUTCDATETIME() AND (h.effective_to IS NULL OR h.effective_to>SYSUTCDATETIME())) ORDER BY departmentName
        """,a.role(),a.id());}
    /**
     * Chức năng: Đặt khóa ghi mức giao dịch trên dòng nhân viên (UPDLOCK, HOLDLOCK) để tuần tự hóa các thao tác công của nhân viên đó.
     * Đầu vào: id (mã nhân viên).
     * Xử lý & Kết quả: Truy vấn khóa trên dbo.employees.
     */
    private void employeeLock(long id){db.queryForObject("SELECT employee_id FROM dbo.employees WITH(UPDLOCK,HOLDLOCK) WHERE employee_id=?",Long.class,id);}
    /**
     * Chức năng: Đặt khóa ghi trên bản ghi chấm công còn hiệu lực để chống xung đột cập nhật đồng thời.
     * Đầu vào: id (mã bản ghi công).
     * Xử lý & Kết quả: Khóa dòng trên dbo.attendance_records; ném 404 nếu bản ghi đã bị vô hiệu hóa.
     */
    private void attendanceLock(long id){var ids=db.queryForList("SELECT attendance_id FROM dbo.attendance_records WITH(UPDLOCK,HOLDLOCK) WHERE attendance_id=? AND invalidated_at IS NULL",Long.class,id);if(ids.size()!=1)throw error(HttpStatus.NOT_FOUND,"Bản ghi công không còn hiệu lực.");}
    /**
     * Chức năng: Kiểm tra ngày công có còn được phép ghi/chỉnh sửa hay không (chưa bị khóa kỳ công/bảng lương).
     * Đầu vào: date (ngày làm việc).
     * Xử lý & Kết quả: Gọi locked(date) và ném 409 Conflict nếu kỳ công/lương đã chốt hoặc công bố.
     */
    private void writable(LocalDate date){if(locked(date))throw error(HttpStatus.CONFLICT,"Kỳ công/lương đã khóa hoặc công bố; không thể thay đổi.");}
    /**
     * Chức năng: Kiểm tra lý do bắt buộc (không rỗng và tối đa 1000 ký tự) cho các thao tác điều chỉnh/hủy xác nhận/từ chối.
     * Đầu vào: reason (chuỗi lý do).
     * Xử lý & Kết quả: Ném 400 Bad Request nếu vi phạm.
     */
    private static void reason(String reason){if(reason==null||reason.isBlank()||reason.length()>1000)throw error(HttpStatus.BAD_REQUEST,"Lý do bắt buộc, tối đa 1000 ký tự.");}
    /**
     * Chức năng: Kiểm tra tính hợp lệ của khoảng giờ chấm công thực tế, phút nghỉ, kỳ công khóa và chống chồng lấn ca.
     * Đầu vào: employee (mã NV), excluded (mã công đang sửa để loại trừ), start/end (giờ vào/ra), breaks (phút nghỉ), result (DI_LAM/VANG).
     * Xử lý & Kết quả: Kiểm tra quy tắc VANG/DI_LAM, không nhập giờ tương lai, giờ ra sau giờ vào, không đi qua kỳ lương đã khóa và không chồng lấn bản ghi khác.
     */
    private void interval(long employee,long excluded,LocalDateTime start,LocalDateTime end,int breaks,String result){
        if(!Set.of("DI_LAM","VANG").contains(result==null?"":result)||breaks<0)throw error(HttpStatus.BAD_REQUEST,"Kết quả công hoặc phút nghỉ không hợp lệ.");
        // Nếu kết quả là VANG thì không được nhập giờ vào/ra hoặc phút nghỉ giải lao
        if(result.equals("VANG")){if(start!=null||end!=null||breaks!=0)throw error(HttpStatus.BAD_REQUEST,"Công vắng không có giờ vào/ra hoặc phút nghỉ.");return;}
        // Đảm bảo giờ hợp lệ: giờ ra sau giờ vào, tổng thời lượng >= phút nghỉ và không vượt thời điểm hiện tại
        if(start==null||end!=null&&!end.isAfter(start)||end==null&&breaks!=0||end!=null&&Duration.between(start,end).toMinutes()<breaks||start.isAfter(now())||end!=null&&end.isAfter(now()))throw error(HttpStatus.BAD_REQUEST,"Giờ vào/ra hoặc phút nghỉ không hợp lệ; không nhập giờ tương lai.");
        Long closed=db.queryForObject("""
          SELECT COUNT_BIG(*) FROM dbo.payroll_periods p WITH(HOLDLOCK) JOIN dbo.payroll_batches b WITH(HOLDLOCK) ON b.period_id=p.period_id
          WHERE p.period_start<=? AND p.period_end>=? AND (b.locked_at IS NOT NULL OR b.published_at IS NOT NULL OR b.status='DA_CHOT')
          """,Long.class,end==null?start.toLocalDate():end.minusNanos(1).toLocalDate(),start.toLocalDate());
        if(closed==null||closed>0)throw error(HttpStatus.CONFLICT,"Khoảng giờ thực tế đi qua kỳ công/lương đã khóa.");
        // Chống chồng lấn khoảng thời gian thực tế với bản ghi chấm công khác của cùng nhân viên
        if(end!=null){Long n=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.attendance_records WITH(UPDLOCK,HOLDLOCK) WHERE employee_id=? AND attendance_id<>? AND invalidated_at IS NULL AND actual_start<? AND actual_end>?",Long.class,employee,excluded,end,start);if(n==null||n>0)throw error(HttpStatus.CONFLICT,"Giờ công chồng lấn bản ghi khác.");}
    }
    /**
     * Chức năng: Quản lý/HR nhập công thủ công cho một ca làm việc chưa có bản ghi công.
     * Đầu vào / Annotation: p (tài khoản quản lý), body (AttendanceInput); @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Kiểm tra quyền chỉnh sửa ca, ca đã bắt đầu, kỳ công chưa khóa và khoảng giờ hợp lệ rồi gọi attendance.createManual.
     */
    @Transactional("scheduleTransactionManager")
    public AttendanceView manual(AuthenticatedAccount p,AttendanceInput body){Actor a=actor(p);if(body==null||body.employeeId()==null||body.scheduleId()==null||body.workDate()==null||body.employeeId()<=0||body.scheduleId()<=0)throw error(HttpStatus.BAD_REQUEST,"Phải chọn lịch làm việc.");reason(body.correctionReason());employeeLock(body.employeeId());var d=detail(p,false,body.scheduleId());if(!d.row().canEdit()||d.row().attendanceId()!=null)throw error(HttpStatus.CONFLICT,"Lịch đã có công hoặc không cho nhập công.");if(d.row().plannedStart().isAfter(now()))throw error(HttpStatus.CONFLICT,"Ca chưa bắt đầu.");writable(body.workDate());interval(body.employeeId(),0,body.actualStart(),body.actualEnd(),body.actualBreakMinutes(),body.attendanceResult());return attendance.createManual(body,a.id());}
    /**
     * Chức năng: Kiểm tra khóa lạc quan (optimistic locking) bằng cách so sánh row_version Base64 từ client với DB.
     * Đầu vào: id (mã bản ghi công), version (chuỗi row_version Base64).
     * Xử lý & Kết quả: Giải mã Base64 và đối chiếu row_version hiện tại trong DB; ném 409 Conflict nếu dữ liệu đã bị người khác sửa.
     */
    private void checkVersion(long id,String version){
        byte[] expected;
        try{expected=Base64.getDecoder().decode(version);}catch(Exception ex){throw error(HttpStatus.BAD_REQUEST,"Phiên bản công không hợp lệ.");}
        byte[] current=db.queryForObject("SELECT row_version FROM dbo.attendance_records WHERE attendance_id=?",byte[].class,id);
        if(!Arrays.equals(expected,current))throw error(HttpStatus.CONFLICT,"Công đã được người khác thay đổi. Hãy tải lại trước khi thao tác.");
    }
    /**
     * Chức năng: Chỉnh sửa bản ghi chấm công có kiểm tra row_version (chống ghi đè đồng thời).
     * Đầu vào / Annotation: p (quản lý), id (mã công), body (nội dung sửa), version (row_version Base64); @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Kiểm tra quyền MANAGE, khóa nhân viên/công, đối chiếu version rồi gọi hàm correct.
     */
    @Transactional("scheduleTransactionManager")
    public AttendanceView correctVersioned(AuthenticatedAccount p,long id,AttendanceCorrection body,String version){Actor a=actor(p);AttendanceView old=attendance.get(id);permissions.requireAttendanceAccess(a.id(),old.employeeId(),old.workDate(),AttendancePermissionService.MANAGE);detail(p,false,old.scheduleId());employeeLock(old.employeeId());attendanceLock(id);checkVersion(id,version);return correct(p,id,body);}
    /**
     * Chức năng: Xác nhận hoặc hủy xác nhận bản ghi chấm công có kiểm tra row_version.
     * Đầu vào / Annotation: p (quản lý), id (mã công), confirm (true=xác nhận, false=hủy xác nhận), why (lý do hủy), version; @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Kiểm tra quyền CONFIRM/UNCONFIRM, khóa bản ghi, đối chiếu version rồi gọi hàm verify.
     */
    @Transactional("scheduleTransactionManager")
    public AttendanceView verifyVersioned(AuthenticatedAccount p,long id,boolean confirm,String why,String version){Actor a=actor(p);AttendanceView old=attendance.get(id);permissions.requireAttendanceAccess(a.id(),old.employeeId(),old.workDate(),confirm?AttendancePermissionService.CONFIRM:AttendancePermissionService.UNCONFIRM);detail(p,false,old.scheduleId());employeeLock(old.employeeId());attendanceLock(id);checkVersion(id,version);return verify(p,id,confirm,why);}
    /**
     * Chức năng: Cập nhật/điều chỉnh thông tin giờ công thực tế của bản ghi chấm công.
     * Đầu vào / Annotation: p (quản lý), id (mã công), body (AttendanceCorrection); @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Khóa nhân viên và bản ghi công, kiểm tra quyền MANAGE, kiểm tra không có yêu cầu mở và khoảng giờ hợp lệ rồi gọi attendance.correct.
     */
    @Transactional("scheduleTransactionManager")
    public AttendanceView correct(AuthenticatedAccount p,long id,AttendanceCorrection body){Actor a=actor(p);AttendanceView original=attendance.get(id);employeeLock(original.employeeId());attendanceLock(id);original=attendance.get(id);permissions.requireAttendanceAccess(a.id(),original.employeeId(),original.workDate(),AttendancePermissionService.MANAGE);if(body==null)throw error(HttpStatus.BAD_REQUEST,"Thiếu nội dung chỉnh sửa.");reason(body.correctionReason());writable(original.workDate());detail(p,false,original.scheduleId());if(open(id))throw error(HttpStatus.CONFLICT,"Bản ghi đang có yêu cầu điều chỉnh.");interval(original.employeeId(),id,body.actualStart(),body.actualEnd(),body.actualBreakMinutes(),body.attendanceResult());return attendance.correct(id,body,a.id());}
    /**
     * Chức năng: Thực hiện xác nhận (chốt công hợp lệ) hoặc hủy xác nhận bản ghi chấm công.
     * Đầu vào / Annotation: p (quản lý), id (mã công), confirm (true/false), why (lý do bắt buộc khi hủy xác nhận); @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Kiểm tra quyền và tính độc lập (HR không tự xác nhận công do mình tạo/sửa), kiểm tra không có yêu cầu đang mở rồi gọi attendance.confirm hoặc attendance.unconfirm.
     */
    @Transactional("scheduleTransactionManager")
    public AttendanceView verify(AuthenticatedAccount p,long id,boolean confirm,String why){Actor a=actor(p);AttendanceView current=attendance.get(id);employeeLock(current.employeeId());attendanceLock(id);current=attendance.get(id);permissions.requireAttendanceAccess(a.id(),current.employeeId(),current.workDate(),confirm?AttendancePermissionService.CONFIRM:AttendancePermissionService.UNCONFIRM);detail(p,false,current.scheduleId());writable(current.workDate());if(open(id))throw error(HttpStatus.CONFLICT,"Công đang có yêu cầu điều chỉnh chưa kết thúc.");if(confirm){if(a.role().equals("HR")&&editedBy(id,a.id()))throw error(HttpStatus.FORBIDDEN,"HR không được xác nhận bản ghi từng do mình nhập hoặc sửa.");interval(current.employeeId(),id,current.actualStart(),current.actualEnd(),current.actualBreakMinutes(),current.attendanceResult());return attendance.confirm(id,a.id());}reason(why);return attendance.unconfirm(id,why,a.id());}
    /**
     * Chức năng: Nhân viên/HR tự chấm công vào (check-in) hoặc ra (check-out) qua cổng chấm công.
     * Đầu vào / Annotation: p (tài khoản đang đăng nhập), scheduleId (mã ca), checkIn (true=check-in, false=check-out); @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Chặn ADMIN tự chấm công, kiểm tra quyền sở hữu ca và kỳ công chưa khóa, rồi gọi selfClock.checkIn hoặc selfClock.checkOut.
     */
    @Transactional("scheduleTransactionManager")
    public AttendanceSelfClockService.ClockEvent clock(AuthenticatedAccount p,long scheduleId,boolean checkIn){Actor a=actor(p);if(a.role().equals("ADMIN"))throw error(HttpStatus.FORBIDDEN,"ADMIN không chấm công cá nhân.");var d=detail(p,true,scheduleId);employeeLock(d.row().employeeId());writable(d.row().workDate());return checkIn?selfClock.checkIn(a.id(),scheduleId):selfClock.checkOut(a.id(),scheduleId);}
    /**
     * Chức năng: Tính mốc hạn chót cuối ngày (23:59:59) cho phép gửi yêu cầu chấm công theo từng loại yêu cầu.
     * Đầu vào: date (ngày mốc), type (loại yêu cầu).
     * Xử lý & Kết quả: Cộng correctionDays nếu là CONFIRMED_CORRECTION, ngược lại cộng checkoutDays.
     */
    private LocalDateTime deadline(LocalDate date,String type){return date.plusDays(!type.equals("CONFIRMED_CORRECTION")?checkoutDays:correctionDays).atTime(23,59,59);}
    /**
     * Chức năng: Ghi nhật ký audit cho các bước xử lý yêu cầu chấm công và phát sự kiện thông báo tương ứng.
     * Đầu vào: actor (ID tài khoản), id (mã yêu cầu), action (mã hành động), why (lý do).
     * Xử lý & Kết quả: Chèn bản ghi vào dbo.audit_logs và gọi notifications.publish nếu module thông báo được bật.
     */
    private void audit(long actor,long id,String action,String why){db.update("INSERT dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason) VALUES(?,?,'attendance_portal_requests',?,?)",actor,action,Long.toString(id),why);if(notifications!=null){String event=switch(action){case "ATTENDANCE_REQUEST_SUBMITTED"->"SUBMITTED";case "ATTENDANCE_REQUEST_RECEIVED"->"RECEIVED";case "ATTENDANCE_REQUEST_APPROVED"->"APPROVED";case "ATTENDANCE_REQUEST_REJECTED"->"REJECTED";default->null;};if(event!=null)notifications.publish(id,event,actor);}}
    /**
     * Chức năng: Lấy phạm vi dữ liệu SQL cho truy vấn yêu cầu chấm công (tái sử dụng scope theo cá nhân hoặc quản lý).
     * Đầu vào: a (Actor), mine (true=yêu cầu của tôi, false=yêu cầu thuộc phạm vi quản lý).
     * Xử lý & Kết quả: Gọi scope(a, mine) trả về Scope.
     */
    private Scope requestScope(Actor a,boolean mine){return scope(a,mine);}
    // Mệnh đề FROM/JOIN dùng chung cho các truy vấn danh sách và chi tiết yêu cầu chấm công
    private static final String REQUEST_FROM="""
      FROM dbo.attendance_portal_requests r LEFT JOIN dbo.attendance_records ar ON ar.attendance_id=r.attendance_id
      JOIN dbo.work_schedules s ON s.schedule_id=r.schedule_id JOIN dbo.employees e ON e.employee_id=s.employee_id
      LEFT JOIN dbo.accounts sender ON sender.account_id=r.submitted_by LEFT JOIN dbo.accounts receiver ON receiver.account_id=r.received_by
      LEFT JOIN dbo.accounts processor ON processor.account_id=r.processed_by LEFT JOIN dbo.accounts confirmer ON confirmer.account_id=r.original_confirmed_by
      WHERE 1=1
      """;
    /**
     * Chức năng: Đếm số yêu cầu giải trình/bổ sung công đang mở (CHO_XU_LY hoặc DANG_XU_LY) trong phạm vi của người dùng.
     * Đầu vào: a (Actor), mine (cá nhân hay quản lý).
     * Xử lý & Kết quả: Thực thi COUNT_BIG trên REQUEST_FROM kết hợp requestScope.
     */
    private long openCount(Actor a,boolean mine){Scope s=requestScope(a,mine);Long n=db.queryForObject("SELECT COUNT_BIG(*) "+REQUEST_FROM+s.sql()+" AND r.status IN ('CHO_XU_LY','DANG_XU_LY')",Long.class,s.args().toArray());return n==null?0:n;}
    /**
     * Chức năng: Kiểm tra một tài khoản quản lý có đủ thẩm quyền độc lập để tiếp nhận/xử lý yêu cầu của nhân viên mục tiêu hay không.
     * Đầu vào: a (Actor quản lý), target (employeeId của nhân viên gửi), date (ngày công), sender (accountId người gửi).
     * Xử lý & Kết quả: Chặn tự duyệt yêu cầu của mình, chặn HR duyệt yêu cầu của HR khác và kiểm tra đủ cả quyền MANAGE lẫn CONFIRM trên phòng ban của nhân viên.
     */
    private boolean requestManager(Actor a,long target,LocalDate date,long sender){if(a.role().equals("HR")&&Boolean.TRUE.equals(db.queryForObject("SELECT CASE WHEN EXISTS(SELECT 1 FROM dbo.accounts a JOIN dbo.roles r ON r.role_id=a.role_id WHERE a.employee_id=? AND a.is_active=1 AND r.role_code='HR') THEN CAST(1 AS bit) ELSE CAST(0 AS bit) END",Boolean.class,target)))return false;if(a.id()==sender||Objects.equals(a.employee(),target))return false;try{permissions.requireAttendanceAccess(a.id(),target,date,AttendancePermissionService.MANAGE);permissions.requireAttendanceAccess(a.id(),target,date,AttendancePermissionService.CONFIRM);return true;}catch(ResponseStatusException e){if(e.getStatusCode()==HttpStatus.FORBIDDEN)return false;throw e;}}
    /**
     * Chức năng: Ánh xạ một dòng ResultSet yêu cầu chấm công sang DTO Request, tính toán cờ canReceive và canDecide theo người xem.
     * Đầu vào: rs (ResultSet), a (Actor đang xem).
     * Xử lý & Kết quả: Kiểm tra quyền xử lý độc lập (HR không duyệt yêu cầu trên bản ghi công từng do mình sửa/xác nhận), tính hạn xử lý mặc định và trả về Request.
     */
    private Request mapRequest(java.sql.ResultSet rs,Actor a)throws java.sql.SQLException{
        String state=rs.getString("status");boolean can=requestManager(a,rs.getLong("employee_id"),rs.getDate("work_date").toLocalDate(),rs.getLong("submitted_by"));
        // Đảm bảo tính độc lập: HR không được xử lý yêu cầu liên quan đến bản ghi công do chính mình từng chỉnh sửa hoặc xác nhận
        if(a.role().equals("HR")&&(editedBy(rs.getLong("attendance_id"),a.id())||Objects.equals(rs.getObject("original_confirmed_by",Long.class),a.id())&&"DA_XAC_NHAN".equals(rs.getString("original_verification"))))can=false;
        return new Request(rs.getLong("request_id"),rs.getString("request_code"),rs.getString("request_type"),state,rs.getObject("attendance_id",Long.class),rs.getLong("schedule_id"),rs.getString("employee_label"),rs.getDate("work_date").toLocalDate(),rs.getObject("original_start",LocalDateTime.class),rs.getObject("original_end",LocalDateTime.class),rs.getInt("original_break_minutes"),rs.getString("original_result"),rs.getString("original_verification"),rs.getString("confirmer_name"),rs.getObject("proposed_start",LocalDateTime.class),rs.getObject("proposed_end",LocalDateTime.class),rs.getInt("proposed_break_minutes"),rs.getString("proposed_result"),rs.getString("reason"),rs.getString("sender_name"),rs.getObject("submitted_at",LocalDateTime.class),rs.getObject("submission_deadline",LocalDateTime.class),rs.getString("receiver_name"),rs.getObject("received_at",LocalDateTime.class),rs.getString("processor_name"),rs.getObject("processed_at",LocalDateTime.class),rs.getString("decision_reason"),rs.getObject("accepted_end",LocalDateTime.class),can&&state.equals("CHO_XU_LY"),can&&state.equals("DANG_XU_LY")&&Objects.equals(rs.getObject("received_by",Long.class),a.id()),rs.getObject("processing_deadline",LocalDateTime.class)!=null?rs.getObject("processing_deadline",LocalDateTime.class):rs.getDate("work_date").toLocalDate().plusMonths(1).withDayOfMonth(5).atTime(23,59,59),rs.getObject("accepted_start",LocalDateTime.class),rs.getString("adjustment_reason"));
    }
    // Danh sách cột SELECT dùng chung để ánh xạ sang AttendancePortalService.Request
    private static final String REQUEST_FIELDS="SELECT r.*,s.schedule_id,s.work_date,s.employee_id,CONCAT(e.employee_code,N' - ',e.full_name) employee_label,sender.username sender_name,receiver.username receiver_name,processor.username processor_name,confirmer.username confirmer_name ";
    /**
     * Chức năng: Tra cứu danh sách yêu cầu giải trình/bổ sung/điều chỉnh công có phân trang (20 dòng/trang).
     * Đầu vào / Annotation: p (tài khoản), mine (cá nhân/quản lý), from/to (khoảng ngày), type (loại yêu cầu), status (trạng thái hoặc nhóm ACTIVE/HISTORY), page; @Transactional(..., readOnly=true).
     * Xử lý & Kết quả: Lọc theo requestScope, kiểm tra loại/trạng thái hợp lệ, phân trang và ánh xạ sang PageResponse<Request>.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public PageResponse<Request> requests(AuthenticatedAccount p,boolean mine,LocalDate from,LocalDate to,String type,String status,int page){Actor a=actor(p);range(from,to,page);Scope scope=requestScope(a,mine);StringBuilder sql=new StringBuilder(REQUEST_FROM).append(scope.sql()).append(" AND s.work_date BETWEEN ? AND ?");var args=new ArrayList<Object>(scope.args());args.add(from);args.add(to);
        if(type!=null&&!type.isBlank()){if(!Set.of("MISSING_CHECKOUT","CONFIRMED_CORRECTION","MISSING_ATTENDANCE","UNCONFIRMED_CORRECTION").contains(type))throw error(HttpStatus.BAD_REQUEST,"Loại yêu cầu không hợp lệ.");sql.append(" AND r.request_type=?");args.add(type);}if(status!=null&&!status.isBlank()){if(status.equals("ACTIVE"))sql.append(" AND r.status IN ('CHO_XU_LY','DANG_XU_LY')");else if(status.equals("HISTORY"))sql.append(" AND r.status IN ('DA_CHAP_NHAN','TU_CHOI')");else if(Set.of("CHO_XU_LY","DANG_XU_LY","DA_CHAP_NHAN","TU_CHOI").contains(status)){sql.append(" AND r.status=?");args.add(status);}else throw error(HttpStatus.BAD_REQUEST,"Trạng thái yêu cầu không hợp lệ.");}
        Long count=db.queryForObject("SELECT COUNT_BIG(*) "+sql,Long.class,args.toArray());long total=count==null?0:count;args.add(page*20);args.add(20);var items=db.query(REQUEST_FIELDS+sql+" ORDER BY r.submitted_at DESC,r.request_id DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",(rs,n)->mapRequest(rs,a),args.toArray());return new PageResponse<>(items,page,20,total,(int)((total+19)/20));}
    /**
     * Chức năng: Xem chi tiết một yêu cầu chấm công kèm thông tin ca công hiện tại và lịch sử thay đổi.
     * Đầu vào / Annotation: p (tài khoản), mine (chế độ cá nhân/quản lý), id (mã yêu cầu); @Transactional(..., readOnly=true).
     * Xử lý & Kết quả: Kiểm tra yêu cầu thuộc phạm vi xem, tải chi tiết ca và danh sách audit của yêu cầu, trả về RequestDetail.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public RequestDetail request(AuthenticatedAccount p,boolean mine,long id){Actor a=actor(p);Scope scope=requestScope(a,mine);var args=new ArrayList<>(scope.args());args.add(id);var list=db.query(REQUEST_FIELDS+REQUEST_FROM+scope.sql()+" AND r.request_id=?",(rs,n)->mapRequest(rs,a),args.toArray());if(list.size()!=1)throw error(HttpStatus.NOT_FOUND,"Yêu cầu không tồn tại trong phạm vi.");Request r=list.get(0);return new RequestDetail(r,detail(p,mine,r.scheduleId()),auditList("attendance_portal_requests",id));}
    /**
     * Chức năng: Nhân viên/HR gửi yêu cầu bổ sung công, bổ sung check-out hoặc điều chỉnh công chưa xác nhận cho bản thân.
     * Đầu vào / Annotation: p (tài khoản gửi), body (Proposal chứa loại yêu cầu, giờ đề xuất và lý do); @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Kiểm tra quyền sở hữu bản ghi công, trạng thái công khớp loại yêu cầu, còn trong hạn gửi, khoảng giờ hợp lệ; lưu bản chụp gốc (original_version) và ghi audit, trả về request_id.
     */
    @Transactional("scheduleTransactionManager")
    public long submit(AuthenticatedAccount p,Proposal body){Actor a=actor(p);if(body==null)throw error(HttpStatus.BAD_REQUEST,"Thiếu đề xuất.");if(a.role().equals("ADMIN"))throw error(HttpStatus.FORBIDDEN,"ADMIN không gửi yêu cầu công cá nhân.");reason(body.reason());if("MISSING_ATTENDANCE".equals(body.type()))return submitMissing(p,a,body);AttendanceView original=attendance.get(body.attendanceId());if(!Objects.equals(a.employee(),original.employeeId()))throw error(HttpStatus.FORBIDDEN,"Chỉ gửi yêu cầu cho công của mình.");employeeLock(original.employeeId());attendanceLock(original.attendanceId());original=attendance.get(original.attendanceId());if("DA_XAC_NHAN".equals(original.verificationStatus()))throw error(HttpStatus.CONFLICT,"Công đã được xác nhận.");var d=detail(p,true,original.scheduleId());if(!d.row().canRequest())throw error(HttpStatus.CONFLICT,"Công không đủ điều kiện gửi yêu cầu hoặc đã hết hạn.");
        boolean missing="MISSING_CHECKOUT".equals(body.type()),unconfirmed="UNCONFIRMED_CORRECTION".equals(body.type());if(!missing&&!unconfirmed&&!"CONFIRMED_CORRECTION".equals(body.type()))throw error(HttpStatus.BAD_REQUEST,"Loại yêu cầu không hợp lệ.");
        // Đảm bảo loại yêu cầu khớp chặt chẽ với trạng thái giờ vào/ra và trạng thái xác nhận hiện tại của bản ghi công
        if(missing&&(!"CHUA_XAC_NHAN".equals(original.verificationStatus())||original.actualStart()==null||original.actualEnd()!=null||!Objects.equals(body.actualStart(),original.actualStart())||!"DI_LAM".equals(body.attendanceResult()))||unconfirmed&&!"CHUA_XAC_NHAN".equals(original.verificationStatus())||!missing&&!unconfirmed&&!"DA_XAC_NHAN".equals(original.verificationStatus()))throw error(HttpStatus.CONFLICT,"Loại yêu cầu không khớp trạng thái công.");
        if (original.actualStart()!=null && original.actualEnd()==null && !missing) {
            throw error(HttpStatus.BAD_REQUEST, "Chọn bổ sung check-out và giữ nguyên giờ vào đã ghi nhận.");
        }
        if (original.actualStart()==null && original.actualEnd()!=null
                && (!Objects.equals(body.actualEnd(),original.actualEnd()) || !"DI_LAM".equals(body.attendanceResult()))) {
            throw error(HttpStatus.BAD_REQUEST, "Bổ sung check-in phải giữ nguyên giờ ra đã ghi nhận.");
        }
        if(body.actualEnd()==null&&"DI_LAM".equals(body.attendanceResult()))throw error(HttpStatus.BAD_REQUEST,"Đề xuất đi làm phải có giờ ra.");
        LocalDateTime limit=deadline(!body.type().equals("CONFIRMED_CORRECTION")?d.row().plannedEnd().toLocalDate():original.workDate(),body.type());if(now().isAfter(limit))throw error(HttpStatus.CONFLICT,"Đã hết hạn gửi loại yêu cầu này.");writable(original.workDate());interval(original.employeeId(),original.attendanceId(),body.actualStart(),body.actualEnd(),body.actualBreakMinutes(),body.attendanceResult());
        Long id=db.queryForObject("""
          INSERT dbo.attendance_portal_requests(schedule_id,attendance_id,request_code,request_type,proposed_start,proposed_end,proposed_break_minutes,proposed_result,
           original_version,original_start,original_end,original_break_minutes,original_result,original_verification,original_confirmed_by,reason,submitted_by,submission_deadline)
          OUTPUT INSERTED.request_id SELECT schedule_id,attendance_id,?,?, ?,?,?,?,row_version,actual_start,actual_end,actual_break_minutes,attendance_result,verification_status,confirmed_by,?,?,?
          FROM dbo.attendance_records WHERE attendance_id=? AND invalidated_at IS NULL
          """,Long.class,"ATT-"+UUID.randomUUID().toString().substring(0,18),body.type(),body.actualStart(),body.actualEnd(),body.actualBreakMinutes(),body.attendanceResult(),body.reason().trim(),a.id(),limit,original.attendanceId());
        audit(a.id(),id,"ATTENDANCE_REQUEST_SUBMITTED",body.reason().trim());return id;}
    /**
     * Chức năng: Quản lý/HR tiếp nhận xử lý một yêu cầu đang ở trạng thái CHO_XU_LY.
     * Đầu vào / Annotation: p (tài khoản tiếp nhận), id (mã yêu cầu); @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Khóa nhân viên và yêu cầu, kiểm tra cờ canReceive, cập nhật trạng thái sang DANG_XU_LY kèm processing_deadline và ghi audit.
     */
    @Transactional("scheduleTransactionManager")
    public void receive(AuthenticatedAccount p,long id){Actor a=actor(p);RequestDetail d=request(p,false,id);employeeLock(d.current().row().employeeId());requestLock(id);d=request(p,false,id);if(!d.request().canReceive())throw error(HttpStatus.FORBIDDEN,"Không được tiếp nhận yêu cầu này hoặc trạng thái đã thay đổi.");Integer n=db.queryForObject("DECLARE @changed TABLE(id bigint); UPDATE dbo.attendance_portal_requests SET status='DANG_XU_LY',received_by=?,received_at=SYSUTCDATETIME(),processing_deadline=? OUTPUT INSERTED.request_id INTO @changed WHERE request_id=? AND status='CHO_XU_LY'; SELECT COUNT(*) FROM @changed",Integer.class,a.id(),processingDeadline(d.request().workDate()),id);if(n==null||n!=1)throw error(HttpStatus.CONFLICT,"Yêu cầu vừa được tiếp nhận.");audit(a.id(),id,"ATTENDANCE_REQUEST_RECEIVED","Tiếp nhận xử lý");}
    /**
     * Chức năng: Tính hạn chót xử lý yêu cầu bằng cách lấy mốc sớm hơn giữa SLA (ngày làm việc) và ngày khóa sổ lương tháng kế tiếp (mùng 5).
     * Đầu vào: workDate (ngày làm việc của yêu cầu).
     * Xử lý & Kết quả: So sánh SLA từ deadlinePolicy với ngày 5 tháng sau và trả về mốc thời gian sớm hơn.
     */
    private LocalDateTime processingDeadline(LocalDate workDate){
        LocalDateTime payrollCutoff=workDate.plusMonths(1).withDayOfMonth(5).atTime(23,59,59);
        LocalDateTime sla=deadlinePolicy==null?null:deadlinePolicy.processingDeadline(now().toLocalDate());
        return sla!=null&&sla.isBefore(payrollCutoff)?sla:payrollCutoff;
    }
    /**
     * Chức năng: Đặt khóa ghi mức giao dịch trên bản ghi yêu cầu chấm công để chống tiếp nhận/duyệt đồng thời.
     * Đầu vào: id (mã yêu cầu).
     * Xử lý & Kết quả: Truy vấn dbo.attendance_portal_requests với UPDLOCK, HOLDLOCK.
     */
    private void requestLock(long id){db.queryForObject("SELECT request_id FROM dbo.attendance_portal_requests WITH(UPDLOCK,HOLDLOCK) WHERE request_id=?",Long.class,id);}
    /**
     * Chức năng: Người tiếp nhận ra quyết định phê duyệt hoặc từ chối yêu cầu chấm công đang ở trạng thái DANG_XU_LY.
     * Đầu vào / Annotation: p (tài khoản xử lý), id (mã yêu cầu), body (Decision); @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Kiểm tra quyền canDecide; nếu duyệt thì đối chiếu row_version gốc, kiểm tra không xung đột tăng ca đã xác nhận, áp dụng giờ mới vào attendance_records, tự động xác nhận công và ghi audit; nếu từ chối thì yêu cầu lý do và cập nhật TU_CHOI.
     */
    @Transactional("scheduleTransactionManager")
    public void decide(AuthenticatedAccount p,long id,Decision body){Actor a=actor(p);if(body==null)throw error(HttpStatus.BAD_REQUEST,"Thiếu quyết định.");RequestDetail d=request(p,false,id);employeeLock(d.current().row().employeeId());if(d.request().attendanceId()!=null)attendanceLock(d.request().attendanceId());requestLock(id);d=request(p,false,id);Request r=d.request();if(!r.canDecide())throw error(HttpStatus.FORBIDDEN,"Chỉ người tiếp nhận độc lập có quyền hoàn tất yêu cầu đang xử lý.");
        if(!body.approve())reason(body.reason());
        if(body.approve()&&r.requestType().equals("MISSING_ATTENDANCE")){
          approveMissing(p,a,r,body);
        }else if(body.approve()){
          // Kiểm tra row_version gốc để tránh áp dụng đề xuất lên bản ghi công đã bị thay đổi từ lúc gửi yêu cầu
          byte[] version=db.queryForObject("SELECT row_version FROM dbo.attendance_records WHERE attendance_id=?",byte[].class,r.attendanceId());byte[] expected=db.queryForObject("SELECT original_version FROM dbo.attendance_portal_requests WHERE request_id=?",byte[].class,id);if(!Arrays.equals(version,expected))throw error(HttpStatus.CONFLICT,"Công gốc đã thay đổi từ lúc gửi yêu cầu; chưa áp dụng đề xuất.");
          writable(r.workDate());validateDecisionTimes(r,body);LocalDateTime end=acceptedEnd(r,body);LocalDateTime acceptedStart=acceptedStart(r,body);
          interval(d.current().row().employeeId(),r.attendanceId(),acceptedStart,end,r.proposedBreakMinutes(),r.proposedResult());
          // Không cho tự động sửa công nếu ngày đó đã có đơn tăng ca được xác nhận (tránh sai lệch đối soát công - OT)
          Long ot=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.overtime_requests WITH(HOLDLOCK) WHERE employee_id=? AND confirmed_at IS NOT NULL AND requested_start<? AND requested_end>?",Long.class,d.current().row().employeeId(),r.workDate().plusDays(1).atStartOfDay(),r.workDate().atStartOfDay());if(ot==null||ot>0)throw error(HttpStatus.CONFLICT,"Có tăng ca đã xác nhận; cần đối soát riêng trước khi sửa công.");
          String before=snapshot(r.attendanceId());
          // Nếu công gốc từng được xác nhận, phải hủy xác nhận trước khi ghi đè giờ mới
          if("DA_XAC_NHAN".equals(r.originalVerification())){
            permissions.requireAttendanceAccess(a.id(),d.current().row().employeeId(),r.workDate(),AttendancePermissionService.UNCONFIRM);
            db.update("UPDATE dbo.attendance_records SET verification_status='CHUA_XAC_NHAN',confirmed_by=NULL,confirmed_at=NULL WHERE attendance_id=? AND row_version=?",r.attendanceId(),expected);
            recordWorkflowAudit(a,r.attendanceId(),"ATTENDANCE_UNCONFIRM",r.reason(),before,snapshot(r.attendanceId()));
            expected=db.queryForObject("SELECT row_version FROM dbo.attendance_records WHERE attendance_id=?",byte[].class,r.attendanceId());
          }
          String correctionBefore=snapshot(r.attendanceId());Integer n=db.queryForObject("DECLARE @changed TABLE(id bigint); UPDATE dbo.attendance_records SET actual_start=?,actual_end=?,actual_break_minutes=?,attendance_result=?,correction_reason=?,updated_by=?,updated_at=SYSUTCDATETIME() OUTPUT INSERTED.attendance_id INTO @changed WHERE attendance_id=? AND invalidated_at IS NULL AND row_version=?; SELECT COUNT(*) FROM @changed",Integer.class,acceptedStart,end,r.proposedBreakMinutes(),r.proposedResult(),r.reason(),a.id(),r.attendanceId(),expected);if(n==null||n!=1)throw error(HttpStatus.CONFLICT,"Công bị thay đổi đồng thời.");
          recordWorkflowAudit(a,r.attendanceId(),"ATTENDANCE_CORRECT",r.reason(),correctionBefore,snapshot(r.attendanceId()));
          confirmApproved(r.attendanceId(),a,r.reason());
          saveDecisionTimes(r,body);
          db.update("UPDATE dbo.attendance_portal_requests SET status='DA_CHAP_NHAN',processed_by=?,processed_at=SYSUTCDATETIME(),decision_reason=?,accepted_end=? WHERE request_id=? AND status='DANG_XU_LY'",a.id(),body.reason(),end,id);
        }else db.update("UPDATE dbo.attendance_portal_requests SET status='TU_CHOI',processed_by=?,processed_at=SYSUTCDATETIME(),decision_reason=? WHERE request_id=? AND status='DANG_XU_LY'",a.id(),body.reason().trim(),id);
        audit(a.id(),id,body.approve()?"ATTENDANCE_REQUEST_APPROVED":"ATTENDANCE_REQUEST_REJECTED",body.reason());
    }

    /**
     * Chức năng: Kiểm tra ca làm việc có đang tồn tại yêu cầu bổ sung/điều chỉnh công chưa kết thúc hay không.
     * Đầu vào: scheduleId (mã ca làm việc).
     * Xử lý & Kết quả: Đếm yêu cầu ở trạng thái CHO_XU_LY hoặc DANG_XU_LY theo schedule_id.
     */
    private boolean openSchedule(long scheduleId){
        Long n=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.attendance_portal_requests WHERE schedule_id=? AND status IN ('CHO_XU_LY','DANG_XU_LY')",Long.class,scheduleId);
        return n==null||n>0;
    }
    /**
     * Chức năng: Xử lý riêng luồng nhân viên gửi yêu cầu bổ sung công cho ca chưa có bản ghi chấm công (MISSING_ATTENDANCE).
     * Đầu vào: p (tài khoản), actor (Actor), body (Proposal chứa scheduleId, giờ vào/ra thực tế và lý do).
     * Xử lý & Kết quả: Khóa nhân viên và lịch, kiểm tra điều kiện canRequest, validate giờ làm việc, chèn yêu cầu MISSING_ATTENDANCE và ghi audit, trả về request_id.
     */
    private long submitMissing(AuthenticatedAccount p,Actor actor,Proposal body){
        if(body.scheduleId()==null||body.scheduleId()<=0)throw error(HttpStatus.BAD_REQUEST,"Phải chọn lịch làm việc.");
        employeeLock(actor.employee());
        db.queryForObject("SELECT schedule_id FROM dbo.work_schedules WITH(UPDLOCK,HOLDLOCK) WHERE schedule_id=?",Long.class,body.scheduleId());
        Row row=detail(p,true,body.scheduleId()).row();
        if(row.attendanceId()!=null||!row.canRequest())throw error(HttpStatus.CONFLICT,"Lịch đã có công, có yêu cầu đang mở, chưa bắt đầu hoặc đã hết hạn.");
        if(!"DI_LAM".equals(body.attendanceResult())||body.actualStart()==null||body.actualEnd()==null)throw error(HttpStatus.BAD_REQUEST,"Bổ sung công phải nhập đủ giờ vào và giờ ra thực tế.");
        interval(row.employeeId(),0,body.actualStart(),body.actualEnd(),body.actualBreakMinutes(),body.attendanceResult());
        Long id=db.queryForObject("""
          INSERT dbo.attendance_portal_requests(schedule_id,request_code,request_type,proposed_start,proposed_end,proposed_break_minutes,proposed_result,
            original_break_minutes,original_result,original_verification,reason,submitted_by,submission_deadline)
          OUTPUT INSERTED.request_id VALUES(?,?,'MISSING_ATTENDANCE',?,?,?,'DI_LAM',0,'DI_LAM','CHUA_CO_CONG',?,?,?)
          """,Long.class,row.scheduleId(),"ATT-"+UUID.randomUUID().toString().substring(0,18),body.actualStart(),body.actualEnd(),body.actualBreakMinutes(),body.reason().trim(),actor.id(),deadline(row.plannedEnd().toLocalDate(),body.type()));
        audit(actor.id(),id,"ATTENDANCE_REQUEST_SUBMITTED",body.reason().trim());
        return id;
    }
    /**
     * Chức năng: Phê duyệt yêu cầu bổ sung công (MISSING_ATTENDANCE) bằng cách tạo mới bản ghi chấm công và xác nhận ngay.
     * Đầu vào: p (tài khoản), actor (người duyệt), request (yêu cầu), body (Decision).
     * Xử lý & Kết quả: Kiểm tra ca chưa phát sinh công trong lúc chờ duyệt, validate giờ chấp nhận và kỳ công mở, gọi attendance.createApprovedRequest, cập nhật trạng thái DA_CHAP_NHAN, xác nhận công và ghi audit.
     */
    private void approveMissing(AuthenticatedAccount p,Actor actor,Request request,Decision body){
        Row current=detail(p,false,request.scheduleId()).row();
        // Chống ghi đè nếu trong lúc chờ duyệt đã có bản ghi công khác phát sinh cho ca này
        if(current.attendanceId()!=null)throw error(HttpStatus.CONFLICT,"Lịch đã phát sinh công sau khi gửi yêu cầu; không ghi đè.");
        validateDecisionTimes(request,body);
        writable(request.workDate());
        interval(current.employeeId(),0,acceptedStart(request,body),acceptedEnd(request,body),request.proposedBreakMinutes(),request.proposedResult());
        AttendanceView created=attendance.createApprovedRequest(new AttendanceInput(current.employeeId(),request.scheduleId(),request.workDate(),acceptedStart(request,body),acceptedEnd(request,body),request.proposedBreakMinutes(),request.proposedResult(),request.reason()),actor.id(),request.requestId());
        db.update("UPDATE dbo.attendance_portal_requests SET attendance_id=?,status='DA_CHAP_NHAN',processed_by=?,processed_at=SYSUTCDATETIME(),decision_reason=?,accepted_end=? WHERE request_id=? AND status='DANG_XU_LY'",created.attendanceId(),actor.id(),body.reason(),acceptedEnd(request,body),request.requestId());
        confirmApproved(created.attendanceId(),actor,request.reason());
        saveDecisionTimes(request,body);
        db.update("INSERT dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason,after_data_json) VALUES(?,'ATTENDANCE_PORTAL_REQUEST_APPLIED','attendance_records',?,?,?)",actor.id(),Long.toString(created.attendanceId()),request.reason(),snapshot(created.attendanceId()));
    }


    /**
     * Chức năng: Lấy giờ vào được chấp thuận cuối cùng (dùng giờ người duyệt điều chỉnh nếu có, ngược lại lấy giờ nhân viên đề xuất).
     * Đầu vào: r (Request), body (Decision).
     * Xử lý & Kết quả: Trả về LocalDateTime giờ vào cuối cùng.
     */
    private LocalDateTime acceptedStart(Request r,Decision body){return body.acceptedStart()==null?r.proposedStart():body.acceptedStart();}
    /**
     * Chức năng: Lấy giờ ra được chấp thuận cuối cùng (dùng giờ người duyệt điều chỉnh nếu có, ngược lại lấy giờ nhân viên đề xuất).
     * Đầu vào: r (Request), body (Decision).
     * Xử lý & Kết quả: Trả về LocalDateTime giờ ra cuối cùng.
     */
    private LocalDateTime acceptedEnd(Request r,Decision body){return body.acceptedEnd()==null?r.proposedEnd():body.acceptedEnd();}
    /**
     * Chức năng: Kiểm tra tính hợp lệ khi người duyệt điều chỉnh giờ được chấp thuận so với giờ đề xuất hoặc loại yêu cầu.
     * Đầu vào: r (Request), body (Decision).
     * Xử lý & Kết quả: Bắt buộc nhập adjustmentReason nếu sửa khác giờ đề xuất; không cho phép thay đổi mốc giờ đã check-in/check-out hợp lệ trước đó.
     */
    private void validateDecisionTimes(Request r,Decision body){
        if(!Objects.equals(acceptedStart(r,body),r.proposedStart())||!Objects.equals(acceptedEnd(r,body),r.proposedEnd()))reason(body.adjustmentReason());
        if(r.requestType().equals("MISSING_CHECKOUT")&&!Objects.equals(acceptedStart(r,body),r.originalStart()))throw error(HttpStatus.BAD_REQUEST,"Bổ sung check-out phải giữ nguyên giờ vào.");
        if ("DI_LAM".equals(r.proposedResult()) && r.originalStart()==null && r.originalEnd()!=null
                && !Objects.equals(acceptedEnd(r,body),r.originalEnd())) {
            throw error(HttpStatus.BAD_REQUEST,"Bổ sung check-in phải giữ nguyên giờ ra đã ghi nhận.");
        }
    }
    /**
     * Chức năng: Lưu lại mốc giờ vào được chấp thuận và lý do điều chỉnh giờ (nếu người duyệt có chỉnh lại) vào bản ghi yêu cầu.
     * Đầu vào: r (Request), body (Decision).
     * Xử lý & Kết quả: Cập nhật accepted_start và adjustment_reason trên dbo.attendance_portal_requests.
     */
    private void saveDecisionTimes(Request r,Decision body){db.update("UPDATE dbo.attendance_portal_requests SET accepted_start=?,adjustment_reason=? WHERE request_id=?",acceptedStart(r,body),body.adjustmentReason(),r.requestId());}
    /**
     * Chức năng: Ghi nhật ký audit kèm dữ liệu snapshot trước/sau cho bản ghi chấm công và đẩy thông báo biến động công.
     * Đầu vào: actor (Actor), attendanceId (mã công), action (mã hành động), why (lý do), before/after (JSON snapshot).
     * Xử lý & Kết quả: Chèn dbo.audit_logs và gọi notifications.publishRecord nếu có.
     */
    private void recordWorkflowAudit(Actor actor,long attendanceId,String action,String why,String before,String after){db.update("INSERT dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason,before_data_json,after_data_json) VALUES(?,?,'attendance_records',?,?,?,?)",actor.id(),action,Long.toString(attendanceId),why,before,after);if(notifications!=null)notifications.publishRecord(attendanceId,action,actor.id());}
    /**
     * Chức năng: Tự động xác nhận (DA_XAC_NHAN) và đánh dấu đã rà soát cả giờ vào/ra cho bản ghi công vừa được duyệt từ yêu cầu.
     * Đầu vào: id (mã bản ghi công), actor (người duyệt độc lập), why (lý do).
     * Xử lý & Kết quả: Cập nhật verification_status và dấu vết review check-in/check-out trên attendance_records, rồi ghi audit ATTENDANCE_CONFIRM.
     */
    private void confirmApproved(long id,Actor actor,String why){
        // The request reviewer was authorized and checked for independence before any writes.
        String before=snapshot(id);
        Integer n=db.queryForObject("DECLARE @changed TABLE(id bigint); UPDATE dbo.attendance_records SET verification_status='DA_XAC_NHAN',confirmed_by=?,confirmed_at=SYSUTCDATETIME(),updated_by=?,updated_at=SYSUTCDATETIME(),check_in_reviewed_by=?,check_in_reviewed_at=SYSUTCDATETIME(),check_in_reviewed_value=actual_start,check_out_reviewed_by=?,check_out_reviewed_at=SYSUTCDATETIME(),check_out_reviewed_value=actual_end OUTPUT INSERTED.attendance_id INTO @changed WHERE attendance_id=? AND verification_status='CHUA_XAC_NHAN' AND invalidated_at IS NULL; SELECT COUNT(*) FROM @changed",Integer.class,actor.id(),actor.id(),actor.id(),actor.id(),id);
        if(n==null||n!=1)throw error(HttpStatus.CONFLICT,"Trạng thái công đã thay đổi.");
        recordWorkflowAudit(actor,id,"ATTENDANCE_CONFIRM",why,before,snapshot(id));
    }
    /**
     * Chức năng: Quản lý/HR ghi nhận VANG cho ca làm việc khi đã quá hạn giải trình và không còn yêu cầu mở.
     * Đầu vào / Annotation: p (quản lý), scheduleId (mã ca), why (lý do bắt buộc); @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Kiểm tra cờ canMarkAbsent; nếu đã có bản ghi công thiếu giờ chưa xác nhận thì cập nhật thành VANG và ghi audit, ngược lại tạo mới bản ghi công VANG qua attendance.createManual.
     */
    @Transactional("scheduleTransactionManager")
    public AttendanceView markAbsent(AuthenticatedAccount p,long scheduleId,String why){
        Actor actor=actor(p);reason(why);Row row=detail(p,false,scheduleId).row();employeeLock(row.employeeId());row=detail(p,false,scheduleId).row();
        // Chỉ cho phép đánh dấu vắng sau khi đã hết hạn nhân viên giải trình và không còn yêu cầu đang mở
        if(!row.canMarkAbsent())throw error(HttpStatus.CONFLICT,"Chỉ ghi nhận vắng sau hạn giải trình và không có yêu cầu đang mở.");
        if(row.attendanceId()!=null){
            attendanceLock(row.attendanceId());writable(row.workDate());String before=snapshot(row.attendanceId());
            db.update("UPDATE dbo.attendance_records SET actual_start=NULL,actual_end=NULL,actual_break_minutes=0,attendance_result='VANG',correction_reason=?,updated_by=?,updated_at=SYSUTCDATETIME(),check_in_reviewed_by=NULL,check_in_reviewed_at=NULL,check_in_reviewed_value=NULL,check_out_reviewed_by=NULL,check_out_reviewed_at=NULL,check_out_reviewed_value=NULL WHERE attendance_id=? AND verification_status='CHUA_XAC_NHAN' AND invalidated_at IS NULL",why.trim(),actor.id(),row.attendanceId());
            recordWorkflowAudit(actor,row.attendanceId(),"ATTENDANCE_CORRECT",why.trim(),before,snapshot(row.attendanceId()));
            return attendance.get(row.attendanceId());
        }
        return attendance.createManual(new AttendanceInput(row.employeeId(),scheduleId,row.workDate(),null,null,0,"VANG",why),actor.id());
    }
    /**
     * Chức năng: Chụp toàn bộ dữ liệu hiện tại của một bản ghi chấm công dưới dạng JSON để lưu vào nhật ký audit.
     * Đầu vào: id (mã bản ghi công).
     * Xử lý & Kết quả: Dùng cú pháp FOR JSON PATH, WITHOUT_ARRAY_WRAPPER của SQL Server để xuất chuỗi JSON một dòng.
     */
    private String snapshot(long id){return db.queryForObject("SELECT (SELECT * FROM dbo.attendance_records WHERE attendance_id=? FOR JSON PATH,WITHOUT_ARRAY_WRAPPER)",String.class,id);}
}

