package com.hrm.service;

import com.hrm.security.AuthenticatedAccount;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service tổng hợp báo cáo công đã được xác nhận theo khoảng ngày (chế độ chỉ đọc).
 * Chỉ tính các bản ghi chấm công ở trạng thái ĐÃ XÁC NHẬN và chưa bị hủy hiệu lực;
 * các ca qua đêm thiếu chi tiết giờ nghỉ sẽ được đánh dấu là chưa phân giải (unresolved).
 */
/**
 * Read-only summary: only active, confirmed, non-invalidated attendance.
 * Cross-midnight attendance carrying only an aggregate break count is reported
 * as unresolved, never assigned arbitrary daily hours.
 */
@Service
public class ConfirmedAttendancePeriodService {
    /**
     * DTO bất biến biểu diễn tổng hợp chấm công của một nhân viên trong một ngày làm việc
     * (số lượt đi làm, vắng, tổng số phút thực tế, số bản ghi chưa phân giải và thông tin nhân sự).
     */
    public record EmployeeDay(long employeeId, LocalDate workDate, long presentRecords,
            long absentRecords, long netMinutes, long unresolvedRecords, String employeeCode, String employeeName, String department) {
    }

    /**
     * DTO bất biến đại diện cho kết quả báo cáo công trong cả kỳ (từ ngày - đến ngày),
     * gồm danh sách chi tiết từng ngày-nhân viên, tổng số phút làm việc và tổng bản ghi chưa phân giải.
     */
    public record PeriodSummary(LocalDate from, LocalDate to, List<EmployeeDay> days,
            long netMinutes, long unresolvedRecords) {
    }

    // Tiêm thành phần kiểm tra phạm vi dữ liệu dành cho trưởng bộ phận
    @org.springframework.beans.factory.annotation.Autowired private DepartmentWorkspaceAccess headAccess;
    private final JdbcTemplate db;
    private final AttendanceActualBreakService actualBreaks;

    /**
     * Khởi tạo service với JdbcTemplate truy vấn chấm công và AttendanceActualBreakService lấy chi tiết giờ nghỉ đã xác minh.
     */
    public ConfirmedAttendancePeriodService(JdbcTemplate db,AttendanceActualBreakService actualBreaks) {
        this.actualBreaks=actualBreaks;
        this.db = db;
    }

    /**
     * Chức năng: Tổng hợp báo cáo công theo kỳ cho ADMIN hoặc HR (theo phạm vi phòng ban HR quản lý).
     * Annotation: @Transactional(readOnly=true) trên scheduleTransactionManager tối ưu truy vấn đọc.
     * Xử lý & Kết quả: Ủy quyền cho summarizeInternal với chế độ quản lý và trả về PeriodSummary.
     */
    @org.springframework.transaction.annotation.Transactional(value="scheduleTransactionManager",readOnly=true)
    public PeriodSummary summarize(AuthenticatedAccount principal, LocalDate from, LocalDate to,
            Long employeeFilter) {
        return summarizeInternal(principal, from, to, employeeFilter, false);
    }

    /**
     * Chức năng: Tổng hợp báo cáo công cá nhân của chính nhân viên hoặc HR đang đăng nhập.
     * Annotation: @Transactional(readOnly=true) trên scheduleTransactionManager.
     * Xử lý & Kết quả: Gọi summarizeInternal với cờ mine = true để giới hạn theo employeeId của người dùng.
     */
    @org.springframework.transaction.annotation.Transactional(value="scheduleTransactionManager",readOnly=true)
    public PeriodSummary summarizeMine(AuthenticatedAccount principal, LocalDate from, LocalDate to) {
        return summarizeInternal(principal, from, to, null, true);
    }

    /**
     * Chức năng: Tổng hợp báo cáo công cho các phòng ban mà trưởng bộ phận đang phụ trách.
     * Annotation: @Transactional(readOnly=true) trên scheduleTransactionManager.
     * Xử lý & Kết quả: Xác nhận danh sách phòng ban quản lý qua DepartmentWorkspaceAccess trước khi gọi summarizeInternal.
     */
    @org.springframework.transaction.annotation.Transactional(value="scheduleTransactionManager",readOnly=true)
    public PeriodSummary summarizeDepartment(AuthenticatedAccount p,LocalDate from,LocalDate to,Long employee){headAccess.departments(p);return summarizeInternal(p,from,to,employee,false,true);}
    /**
     * Chức năng: Hàm nạp chồng nội bộ chuyển tiếp về hàm xử lý chính với departmentHead = false.
     */
    private PeriodSummary summarizeInternal(AuthenticatedAccount p,LocalDate from,LocalDate to,Long employee,boolean mine){return summarizeInternal(p,from,to,employee,mine,false);}
    /**
     * Chức năng: Thực hiện xác thực quyền, truy vấn dữ liệu chấm công đã xác nhận và phân bổ phút làm việc theo từng ngày.
     * Đầu vào: Thông tin người dùng, khoảng ngày from-to, bộ lọc nhân viên và cờ phân biệt chế độ xem.
     * Xử lý & Kết quả: Kiểm tra kỳ hợp lệ (tối đa 366 ngày), đối chiếu vai trò/quyền ATTENDANCE_MANAGE,
     * tính giờ công thực tế qua AttendanceDayAllocation (tính cả ca qua đêm) và trả về PeriodSummary.
     */
    private PeriodSummary summarizeInternal(AuthenticatedAccount principal, LocalDate from, LocalDate to,
            Long employeeFilter, boolean mine, boolean departmentHead) {
        if (principal == null || principal.accountId() == null || principal.accountId() <= 0)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        // Giới hạn khoảng thời gian báo cáo hợp lệ và không vượt quá 366 ngày để tránh quá tải
        if (from == null || to == null || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 366)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid period");
        if (employeeFilter != null && employeeFilter <= 0)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid employee");
        var actors = db.query("""
                SELECT a.account_id,a.employee_id,r.role_code FROM dbo.accounts a
                JOIN dbo.roles r ON r.role_id=a.role_id
                WHERE a.account_id=? AND a.is_active=1
                """, (rs, n) -> new Object[] { rs.getLong(1), rs.getObject(2, Long.class), rs.getString(3) },
                principal.accountId());
        // Đối chiếu tài khoản, nhân viên và vai trò hiện hành trong DB với thông tin trên JWT
        if (actors.size() != 1 || !Objects.equals(actors.get(0)[1], principal.employeeId())
                || !Objects.equals(actors.get(0)[2], principal.roleCode()))
            deny();
        String role = (String) actors.get(0)[2];
        if (mine) {
            if ((!"EMPLOYEE".equals(role) && !"HR".equals(role)) || principal.employeeId() == null || principal.employeeId() <= 0) deny();
            employeeFilter = principal.employeeId();
        }
        if (!mine && !departmentHead && !"ADMIN".equals(role) && !"HR".equals(role))
            deny();
        // Chế độ quản lý toàn cục yêu cầu tài khoản phải có quyền ATTENDANCE_MANAGE
        if (!mine && !departmentHead) {
        Long granted = db.queryForObject("""
                SELECT COUNT_BIG(*) FROM dbo.accounts a JOIN dbo.role_permissions rp ON rp.role_id=a.role_id
                JOIN dbo.permissions p ON p.permission_id=rp.permission_id
                WHERE a.account_id=? AND a.is_active=1 AND p.permission_code='ATTENDANCE_MANAGE'
                """, Long.class, principal.accountId());
        if (granted == null || granted != 1L)
            deny();
        }
        // Truy vấn các bản ghi công đã xác nhận, chưa bị hủy, bao gồm cả ca qua đêm giao với khoảng [from, to]
        StringBuilder query = new StringBuilder("""
                SELECT a.employee_id,a.work_date,a.attendance_result,a.actual_start,a.actual_end,
                       a.actual_break_minutes,e.employee_code,e.full_name,
                       (SELECT TOP(1) d.department_name FROM dbo.employee_assignments ea
                        JOIN dbo.departments d ON d.department_id=ea.department_id
                        WHERE ea.employee_id=a.employee_id AND ea.effective_from<=a.work_date
                          AND (ea.effective_to IS NULL OR ea.effective_to>a.work_date)
                        ORDER BY ea.effective_from DESC,ea.department_id) department_name,a.attendance_id
                FROM dbo.attendance_records a JOIN dbo.employees e ON e.employee_id=a.employee_id
                WHERE (a.work_date BETWEEN ? AND ? OR (a.actual_start<? AND a.actual_end>?))
                  AND a.verification_status='DA_XAC_NHAN'
                  AND a.invalidated_at IS NULL
                """);
        List<Object> parameters = new ArrayList<>();
        parameters.add(from);
        parameters.add(to);
        parameters.add(to.plusDays(1).atStartOfDay());
        parameters.add(from.atStartOfDay());
        if (employeeFilter != null) {
            query.append(" AND a.employee_id=?");
            parameters.add(employeeFilter);
        }
        // Nếu là HR thì giới hạn chỉ đọc công nhân viên thuộc các phòng ban được phân công quản lý còn hiệu lực
        if (!mine && !departmentHead && "HR".equals(role)) {
            query.append("""
                    AND EXISTS (
                      SELECT 1 FROM dbo.employee_assignments ea
                      JOIN dbo.hr_department_scopes hs ON hs.department_id=ea.department_id
                      WHERE ea.employee_id=a.employee_id AND ea.effective_from<=a.work_date
                        AND (ea.effective_to IS NULL OR ea.effective_to>a.work_date)
                        AND hs.hr_account_id=? AND hs.revoked_at IS NULL
                        AND hs.effective_from<=SYSUTCDATETIME()
                        AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME())
                    )
                    """);
            parameters.add(principal.accountId());
        }
        if(departmentHead)query.append(" AND "+headAccess.predicate(principal,"a.employee_id","a.work_date"));
        query.append(" ORDER BY a.employee_id,a.work_date,a.actual_start");
        record Line(long employeeId, LocalDate date, String result, LocalDateTime start,
                LocalDateTime end, Integer breaks, String code, String name, String department,long attendanceId) {
        }
        var rows = db.query(query.toString(), (rs, n) -> new Line(rs.getLong(1), rs.getDate(2).toLocalDate(),
                rs.getString(3), rs.getObject(4, LocalDateTime.class), rs.getObject(5, LocalDateTime.class),
                rs.getObject(6, Integer.class), rs.getString(7), rs.getString(8), rs.getString(9),rs.getLong(10)),
                parameters.toArray());
        record Key(long employee, LocalDate date) {
        }
        class Total {
            long present, absent, net, unresolved; String code, name, department;
        }
        java.util.Map<Key, Total> totals = new java.util.LinkedHashMap<>();
        // Tải trước chi tiết giờ nghỉ đã xác minh theo lô để tính chính xác phút làm việc cho ca qua đêm
        var verifiedBreaks=actualBreaks.verifiedMany(rows.stream().map(line->new AttendanceActualBreakService.Source(line.attendanceId(),line.start(),line.end(),line.breaks())).toList());
        for (Line line : rows) {
            java.util.function.Function<LocalDate,Total> at=day->{var t=totals.computeIfAbsent(new Key(line.employeeId(),day),k->new Total());t.code=line.code();t.name=line.name();t.department=line.department();return t;};
            boolean anchored=!line.date().isBefore(from)&&!line.date().isAfter(to);
            LocalDate unresolvedDay=anchored?line.date():line.start()==null?from:line.start().toLocalDate().isBefore(from)?from:line.start().toLocalDate();
            if("VANG".equals(line.result())){if(anchored)at.apply(line.date()).absent++;continue;}
            if(!"DI_LAM".equals(line.result())){at.apply(unresolvedDay).unresolved++;continue;}
            if(anchored)at.apply(line.date()).present++;
            // Phân bổ số phút làm việc ròng sang từng ngày dương lịch; nếu dữ liệu ca bị lỗi/thiếu thì tính vào unresolved
            try {
                var details=verifiedBreaks.get(line.attendanceId());
                var allocation=AttendanceDayAllocation.allocate(line.start(),line.end(),line.breaks(),details);
                allocation.forEach((day,minutes)->{if(!day.isBefore(from)&&!day.isAfter(to))at.apply(day).net+=minutes;});
            } catch(ResponseStatusException ex) {at.apply(unresolvedDay).unresolved++;}
        }
        List<EmployeeDay> days = new ArrayList<>();
        long net = 0, unresolved = 0;
        for (var entry : totals.entrySet()) {
            var k = entry.getKey();
            var t = entry.getValue();
            days.add(new EmployeeDay(k.employee(), k.date(), t.present, t.absent, t.net, t.unresolved, t.code, t.name, t.department));
            net += t.net;
            unresolved += t.unresolved;
        }
        return new PeriodSummary(from, to, List.copyOf(days), net, unresolved);
    }

    /**
     * Chức năng: Ném ngoại lệ HTTP 403 Forbidden khi người dùng không đủ thẩm quyền xem báo cáo công.
     */
    private static void deny() {
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Attendance report denied");
    }
}
