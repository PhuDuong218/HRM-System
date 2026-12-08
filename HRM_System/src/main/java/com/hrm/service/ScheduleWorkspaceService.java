package com.hrm.service;

import com.hrm.dto.DetailedWorkTimeDTOs.ScheduleWithBreaks;
import com.hrm.dto.PageResponse;
import com.hrm.dto.WorkTimeDTOs.*;
import com.hrm.security.AuthenticatedAccount;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Service điều phối không gian quản lý lịch làm việc (chỉ tích hợp nghiệp vụ lịch, không mở các API task cũ).
 * Đánh dấu @Service để Spring Boot quản lý bean, tổng hợp tìm kiếm nhân viên, ca mẫu, tra cứu lịch sử và lưu lịch theo ca.
 */
/** Schedule-only integration; does not enable unrelated task APIs. */
@Service
public class ScheduleWorkspaceService {
    /** DTO tùy chọn nhân viên hiển thị trên bộ lọc/chọn nhân viên xếp lịch (mã nhân viên, họ tên). */
    public record EmployeeOption(long employeeId, String employeeCode, String fullName) {}
    /** DTO tùy chọn ca mẫu kèm cờ breaksVerified xác nhận tổng phút nghỉ khớp với cấu hình ca. */
    public record ShiftOption(ShiftView shift, boolean breaksVerified) {}
    /** DTO ngữ cảnh quyền của người dùng hiện tại: quyền quản lý lịch, quyền tự gửi lịch cá nhân và mã nhân viên. */
    public record Context(boolean canManage, boolean canSubmitOwn, Long employeeId) {}
    /** DTO dữ liệu đầu vào khi tạo mới hoặc cập nhật lịch làm việc theo ca mẫu và ngày làm việc. */
    public record SaveInput(Long employeeId, Long shiftId, LocalDate workDate, String note) {}
    /** DTO một dòng lịch hiển thị trên bảng quản lý, kèm nhãn nhân viên, nhãn ca, trạng thái khoảng nghỉ và trạng thái hủy/khóa. */
    public record Row(ScheduleView schedule, String employeeLabel, String shiftLabel, String breakDetailStatus,String state,String cancellationReason) {}
    /** DTO nội bộ gom nhãn hiển thị và trạng thái mới nhất từ audit_logs cho từng lịch làm việc. */
    private record Label(long id, String employee, String shift, String status,String state,String cancellationReason) {}
    @org.springframework.beans.factory.annotation.Autowired(required=false) private DepartmentWorkspaceAccess headAccess;
    private final JdbcTemplate db;
    private final WorkShiftService shifts;
    private final WorkScheduleService schedules;
    private final ScheduleQueryService queries;
    private final ScheduleWritePermissionService permissions;
    private final DetailedWorkTimeService detailed;
    private final JsonMapper json;

    /**
     * Khởi tạo service với JdbcTemplate và các service chuyên trách ca làm, lịch làm việc, truy vấn, phân quyền và khoảng nghỉ chi tiết.
     */
    public ScheduleWorkspaceService(JdbcTemplate db, WorkShiftService shifts, WorkScheduleService schedules,
            ScheduleQueryService queries, ScheduleWritePermissionService permissions, DetailedWorkTimeService detailed,
            JsonMapper json) {
        this.db=db; this.shifts=shifts; this.schedules=schedules; this.queries=queries;
        this.permissions=permissions; this.detailed=detailed; this.json=json;
    }

    /**
     * Chức năng: Kiểm tra đăng nhập và xác định ngữ cảnh quyền thao tác trong không gian quản lý lịch.
     * Đầu vào: Thông tin tài khoản đang xác thực (AuthenticatedAccount).
     * Xử lý & Kết quả: Đối chiếu vai trò thực tế trong bảng accounts/roles (chỉ cho phép ADMIN hoặc HR); trả về Context quyền quản lý.
     */
    public Context context(AuthenticatedAccount actor) {
        // Từ chối nếu phiên đăng nhập thiếu thông tin tài khoản hoặc vai trò
        if (actor == null || actor.accountId() == null || actor.roleCode() == null)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Yêu cầu đăng nhập");
        var roles = db.query("""
                SELECT r.role_code,a.employee_id FROM dbo.accounts a
                JOIN dbo.roles r ON r.role_id=a.role_id WHERE a.account_id=? AND a.is_active=1
                """, (rs,n) -> new Object[]{rs.getString(1),rs.getObject(2,Long.class)}, actor.accountId());
        // Chặn khi vai trò/nhân viên trong token không khớp CSDL hoặc không thuộc ADMIN/HR
        if (roles.size()!=1 || !Objects.equals(roles.get(0)[0],actor.roleCode())
                || !Objects.equals(roles.get(0)[1],actor.employeeId())
                || !Set.of("ADMIN","HR").contains(actor.roleCode()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền quản lý lịch");
        return new Context(true,"HR".equals(actor.roleCode()) && actor.employeeId()!=null,actor.employeeId());
    }

    /**
     * Chức năng: Tìm kiếm danh sách nhân viên đang làm việc để gán lịch làm việc tại ngày chỉ định.
     * Đầu vào: Tài khoản thao tác, từ khóa tìm kiếm (query) và ngày áp dụng (date, mặc định hôm nay theo giờ Việt Nam).
     * Xử lý & Kết quả: Chuẩn hóa từ khóa không dấu, truy vấn tối đa 50 nhân viên hợp lệ (HR bị giới hạn theo phạm vi phòng ban phụ trách) và trả về List<EmployeeOption>.
     */
    public List<EmployeeOption> employees(AuthenticatedAccount actor, String query, LocalDate date) {
        context(actor);
        String q=query==null ? "" : query.trim();
        // Kiểm tra độ dài từ khóa và chặn chuỗi dạng số âm bất thường
        if (q.length()>200 || q.matches("-\\d+(\\.\\d+)?"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nhân viên không hợp lệ");
        LocalDate on=date==null ? LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) : date;
        // Bỏ dấu tiếng Việt và escape ký tự wildcard LIKE trước khi tìm kiếm trong SQL Server
        q=java.text.Normalizer.normalize(q,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "").replace('đ','d').replace('Đ','D');
        String term="%"+q.replace("[","[[]").replace("%","[%]").replace("_","[_]")+"%";
        StringBuilder sql=new StringBuilder("""
                SELECT TOP (50) e.employee_id,e.employee_code,e.full_name FROM dbo.employees e
                WHERE e.employment_status='DANG_LAM' AND e.termination_date IS NULL
                  AND e.hire_date<=? AND REPLACE(REPLACE(CONCAT(e.employee_code,N' - ',e.full_name),N'đ',N'd'),N'Đ',N'D') COLLATE Latin1_General_100_CI_AI LIKE ?
                """);
        List<Object> args=new ArrayList<>(List.of(on,term));
        // Nếu người thao tác là HR, chỉ lấy nhân viên thuộc phòng ban còn hiệu lực phân quyền quản lý
        if ("HR".equals(actor.roleCode())) {
            sql.append("""
                    AND EXISTS(SELECT 1 FROM dbo.employee_assignments ea
                        JOIN dbo.hr_department_scopes hs ON hs.department_id=ea.department_id
                        WHERE ea.employee_id=e.employee_id AND ea.effective_from<=?
                          AND (ea.effective_to IS NULL OR ea.effective_to>?)
                          AND hs.hr_account_id=? AND hs.revoked_at IS NULL
                          AND hs.effective_from<=SYSUTCDATETIME()
                          AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME()))
                    """);
            args.add(on);args.add(on);args.add(actor.accountId());
        }
        sql.append(" ORDER BY e.employee_code,e.employee_id");
        return db.query(sql.toString(),(rs,n)->new EmployeeOption(rs.getLong(1),rs.getString(2),rs.getString(3)),args.toArray());
    }

    /**
     * Chức năng: Lấy danh sách ca mẫu kèm trạng thái đối soát tổng thời gian nghỉ.
     * Đầu vào: Tài khoản thao tác (actor).
     * Xử lý & Kết quả: Gọi WorkShiftService và DetailedWorkTimeService để tính tổng phút nghỉ từng ca, trả về List<ShiftOption>.
     */
    public List<ShiftOption> shifts(AuthenticatedAccount actor) {
        context(actor);
        return shifts.list().stream().map(s -> {
            var breaks=detailed.shiftBreaks(s.shiftId());
            long total=breaks.stream().mapToLong(b->b.endMinute()-b.startMinute()).sum();
            return new ShiftOption(s,total==s.breakMinutes());
        }).toList();
    }

    /**
     * Chức năng: Tìm kiếm phân trang lịch làm việc thuộc phạm vi quản lý (sắp xếp mặc định giảm dần).
     * Đầu vào: Tài khoản thao tác, bộ lọc nhân viên, phòng ban, ca, khoảng ngày và số trang.
     * Xử lý & Kết quả: Ủy quyền cho searchRows và trả về PageResponse<Row>.
     */
    public PageResponse<Row> search(AuthenticatedAccount actor, Long employee, Long department, Long shift,
            LocalDate from, LocalDate to, int page) {
        return searchRows(actor,employee,department,shift,from,to,page,false,"desc");
    }
    /**
     * Chức năng: Xem lịch làm việc cá nhân của tài khoản HR đang đăng nhập (sắp xếp mặc định giảm dần).
     * Đầu vào: Tài khoản HR, bộ lọc ca, khoảng ngày và số trang.
     * Xử lý & Kết quả: Kiểm tra đúng vai trò HR rồi gọi searchRows ở chế độ mine=true, trả về PageResponse<Row>.
     */
    public PageResponse<Row> mine(AuthenticatedAccount actor,Long shift,LocalDate from,LocalDate to,int page){
        context(actor);if(!"HR".equals(actor.roleCode()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Chỉ HR xem lịch cá nhân trên giao diện này.");
        return searchRows(actor,null,null,shift,from,to,page,true,"desc");
    }
    /**
     * Chức năng: Tìm kiếm phân trang lịch làm việc có chỉ định chiều sắp xếp.
     * Đầu vào: Tài khoản thao tác, các tiêu chí lọc, số trang và hướng sắp xếp (sort).
     * Xử lý & Kết quả: Gọi searchRows với cờ mine=false và trả về PageResponse<Row>.
     */
    public PageResponse<Row> searchSorted(AuthenticatedAccount actor,Long employee,Long department,Long shift,LocalDate from,LocalDate to,int page,String sort){return searchRows(actor,employee,department,shift,from,to,page,false,sort);}
    /**
     * Chức năng: Xem lịch cá nhân của HR có chỉ định chiều sắp xếp.
     * Đầu vào: Tài khoản HR, bộ lọc ca, khoảng ngày, số trang và hướng sắp xếp (sort).
     * Xử lý & Kết quả: Kiểm tra quyền HR và gọi searchRows với cờ mine=true, trả về PageResponse<Row>.
     */
    public PageResponse<Row> mineSorted(AuthenticatedAccount actor,Long shift,LocalDate from,LocalDate to,int page,String sort){context(actor);if(!"HR".equals(actor.roleCode()))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Chỉ HR xem lịch cá nhân.");return searchRows(actor,null,null,shift,from,to,page,true,sort);}
    /**
     * Chức năng: Hàm dùng chung truy vấn lịch làm việc và ghép thêm nhãn nhân viên, nhãn ca, trạng thái khóa/hủy.
     * Đầu vào: Tài khoản thao tác, bộ lọc tìm kiếm, phân trang, cờ xem lịch cá nhân (mine) và chiều sắp xếp.
     * Xử lý & Kết quả: Gọi ScheduleQueryService.search lấy danh sách gốc, sau đó truy vấn bổ sung bảng employees, work_shifts và audit_logs (OUTER APPLY) để ghép thành PageResponse<Row>.
     */
    private PageResponse<Row> searchRows(AuthenticatedAccount actor,Long employee,Long department,Long shift,LocalDate from,LocalDate to,int page,boolean mine,String sort){
        context(actor);
        var result=queries.search(actor,employee,department,shift,from,to,page,mine,sort);
        if (result.items().isEmpty()) return new PageResponse<>(List.of(),result.page(),result.size(),result.totalElements(),result.totalPages());
        var ids=result.items().stream().map(ScheduleView::scheduleId).toList();
        String markers=String.join(",",Collections.nCopies(ids.size(),"?"));
        // Truy vấn bổ sung nhãn hiển thị và trạng thái khóa/hủy mới nhất từ audit_logs bằng OUTER APPLY
        var labels=db.query("""
                SELECT s.schedule_id,CONCAT(e.employee_code,N' - ',e.full_name),
                       CONCAT(w.shift_code,N' - ',w.shift_name),s.break_detail_status,
                       CASE WHEN s.cancelled_at IS NOT NULL OR latest_state.action='WORK_SCHEDULE_CANCELLED' THEN 'CANCELLED'
                            WHEN latest_state.action='WORK_SCHEDULE_EDIT_LOCKED' THEN 'EDIT_LOCKED' ELSE 'ACTIVE' END,s.cancellation_reason
                FROM dbo.work_schedules s JOIN dbo.employees e ON e.employee_id=s.employee_id
                LEFT JOIN dbo.work_shifts w ON w.shift_id=s.shift_id
                OUTER APPLY(SELECT TOP(1) a.action FROM dbo.audit_logs a
                    WHERE a.target_table='work_schedules' AND a.target_record_key=CONVERT(varchar(30),s.schedule_id)
                      AND a.action IN ('WORK_SCHEDULE_EDIT_LOCKED','WORK_SCHEDULE_EDIT_UNLOCKED','WORK_SCHEDULE_CANCELLED')
                    ORDER BY a.occurred_at DESC,a.audit_id DESC) latest_state
                WHERE s.schedule_id IN (
                """+markers+")",(rs,n)->new Label(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6)),ids.toArray());
        Map<Long,Label> byId=new HashMap<>(); labels.forEach(l->byId.put(l.id(),l));
        var rows=result.items().stream().map(s->{
            Label l=byId.get(s.scheduleId());
            return new Row(s,l==null ? Long.toString(s.employeeId()):l.employee(),l==null?"":l.shift(),l==null?"LEGACY_UNVERIFIED":l.status(),l==null?"UNKNOWN":l.state(),l==null?null:l.cancellationReason());
        }).toList();
        return new PageResponse<>(rows,result.page(),result.size(),result.totalElements(),result.totalPages());
    }

    /** DTO bản ghi lịch sử thay đổi lịch làm việc (hành động, người thực hiện, thời điểm, lý do và dữ liệu trước/sau). */
    public record History(long id,String action,String actor,java.time.OffsetDateTime occurredAt,String reason,String beforeJson,String afterJson) {}
    /**
     * Chức năng: Xem lịch sử thao tác (tạo, sửa, khóa, mở khóa, hủy) của một lịch làm việc.
     * Đầu vào: Tài khoản thao tác, mã lịch (id); dùng @Transactional(readOnly=true) trên scheduleTransactionManager.
     * Xử lý & Kết quả: Kiểm tra quyền xem lịch qua ScheduleQueryService.getAuthorized rồi truy vấn audit_logs, trả về List<History>.
     */
    @Transactional(value="scheduleTransactionManager",readOnly=true)
    public List<History> history(AuthenticatedAccount actor,long id) {
        context(actor);
        queries.getAuthorized(actor,id);
        return db.query("""
                SELECT h.audit_id,h.action,COALESCE(a.username,N'Hệ thống'),h.occurred_at,h.reason,h.before_data_json,h.after_data_json
                FROM dbo.audit_logs h LEFT JOIN dbo.accounts a ON a.account_id=h.actor_account_id
                WHERE h.target_table='work_schedules' AND h.target_record_key=?
                  AND h.action IN ('WORK_SCHEDULE_CREATE','WORK_SCHEDULE_UPDATE','WORK_SCHEDULE_EDIT_LOCKED','WORK_SCHEDULE_EDIT_UNLOCKED','WORK_SCHEDULE_CANCELLED')
                ORDER BY h.occurred_at DESC,h.audit_id DESC
                """,(rs,n)->new History(rs.getLong(1),rs.getString(2),rs.getString(3),
                  rs.getObject(4,LocalDateTime.class).atOffset(ZoneOffset.UTC),rs.getString(5),rs.getString(6),rs.getString(7)),Long.toString(id));
    }

    /**
     * Chức năng: Kiểm tra dữ liệu đầu vào và chuyển đổi SaveInput thành ScheduleInput dựa trên thông tin ca mẫu.
     * Đầu vào: Dữ liệu SaveInput từ client.
     * Xử lý & Kết quả: Khóa đọc ca mẫu (WITH HOLDLOCK), kiểm tra ca đang hoạt động qua WorkShiftService.get và tính plannedStart/plannedEnd, trả về ScheduleInput.
     */
    private ScheduleInput input(SaveInput body) {
        // Kiểm tra tính hợp lệ của nhân viên, ca mẫu, ngày làm việc và độ dài ghi chú
        if (body==null || body.employeeId()==null || body.employeeId()<=0 || body.shiftId()==null || body.shiftId()<=0
                || body.workDate()==null || (body.note()!=null && body.note().length()>1000))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nhân viên, ca hoặc ngày làm không hợp lệ");
        db.query("SELECT shift_id FROM dbo.work_shifts WITH(HOLDLOCK) WHERE shift_id=?",(rs,n)->rs.getLong(1),body.shiftId());
        ShiftView shift=shifts.get(body.shiftId());
        // Không cho phép xếp lịch vào ca mẫu đã bị khóa
        if (!shift.active()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Ca đã bị khóa");
        return new ScheduleInput(body.employeeId(),body.shiftId(),body.workDate().atTime(shift.startTime()),
                body.workDate().plusDays(shift.endDayOffset()).atTime(shift.endTime()),shift.breakMinutes(),body.note());
    }

    /**
     * Chức năng: Tạo mới hoặc cập nhật lịch làm việc theo mẫu ca và ghi nhật ký kiểm toán.
     * Đầu vào: Tài khoản thao tác, mã lịch (id, null nếu tạo mới) và SaveInput; chạy trong @Transactional("scheduleTransactionManager").
     * Xử lý & Kết quả: Kiểm tra quyền tạo/sửa qua ScheduleWritePermissionService, chặn sửa nếu lịch đã phát sinh chấm công, lưu qua DetailedWorkTimeService và ghi audit_logs; trả về ScheduleView.
     */
    @Transactional("scheduleTransactionManager")
    public ScheduleView save(AuthenticatedAccount actor, Long id, SaveInput body) {
        // Cho phép trưởng phòng (EMPLOYEE có headAccess) hoặc ADMIN/HR truy cập luồng lưu lịch
        if(actor!=null&&"EMPLOYEE".equals(actor.roleCode())&&headAccess!=null)headAccess.departments(actor);else context(actor);
        ScheduleInput input=input(body);
        if (id==null) permissions.requireCreate(actor,input.employeeId(),input.plannedStart());
        else {
            if (id<=0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Lịch không hợp lệ");
            // Khóa dòng lịch cần cập nhật (UPDLOCK, HOLDLOCK) để tránh xung đột đồng thời
            db.query("SELECT schedule_id FROM dbo.work_schedules WITH(UPDLOCK,HOLDLOCK) WHERE schedule_id=?",(rs,n)->rs.getLong(1),id);
            permissions.requireUpdate(actor,schedules.get(id),input);
            Long count=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.attendance_records WITH(HOLDLOCK) WHERE schedule_id=?",Long.class,id);
            // Chặn chỉnh sửa trực tiếp nếu lịch đã có bản ghi chấm công (phải đi luồng đơn đổi lịch)
            if (count!=null && count>0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Lịch đã có chấm công; cần dùng quy trình đổi lịch");
        }
        ScheduleView before=id==null?null:schedules.get(id);
        var request=new ScheduleWithBreaks(input,List.of());
        ScheduleView saved=id==null ? detailed.createSchedule(actor,request) : detailed.updateSchedule(actor,id,request);
        db.update("""
                INSERT INTO dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason,before_data_json,after_data_json)
                VALUES(?,?,'work_schedules',?,?,?,?)
                """,actor.accountId(),id==null?"WORK_SCHEDULE_CREATE":"WORK_SCHEDULE_UPDATE",Long.toString(saved.scheduleId()),
                "Lưu lịch theo mẫu ca và khoảng nghỉ chi tiết",before==null?null:json.writeValueAsString(before),json.writeValueAsString(saved));
        return saved;
    }
}
