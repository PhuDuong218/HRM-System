package com.hrm.service;

import com.hrm.dto.*;
import com.hrm.dto.PayrollStatisticsResponse.Amounts;
import com.hrm.dto.PayrollStatisticsResponse.BatchSummary;
import com.hrm.repository.projection.EmployeeStatisticsRow;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Service tổng hợp báo cáo thống kê theo phạm vi phòng ban của HR trực tiếp bằng câu lệnh SQL.
 * Annotation @Service đăng ký bean nghiệp vụ; sử dụng {@code JdbcTemplate} và {@code PersonnelScopeService}
 * để lọc đúng dữ liệu nhân sự/hợp đồng/công/lương thuộc phòng ban HR được phân công trước khi tính toán.
 */
/** HR aggregates are filtered in the database before counting or exporting. */
@Service
public class HrScopedReportService {
    private final JdbcTemplate db;
    private final PersonnelScopeService scope;
    // Quy đổi 1 giờ = 3.600.000 mili-giây phục vụ tính số giờ nghỉ/tăng ca
    private static final BigDecimal HOUR = BigDecimal.valueOf(3_600_000);
    // Điều kiện SQL dùng chung để kiểm tra phân công phòng ban HR đang có hiệu lực theo giờ UTC
    private static final String GRANT = "EXISTS (SELECT 1 FROM dbo.hr_department_scopes hs WHERE hs.department_id=ea.department_id AND hs.hr_account_id=? AND hs.revoked_at IS NULL AND hs.effective_from<=SYSUTCDATETIME() AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME()))";

    /**
     * Khởi tạo service báo cáo với {@code JdbcTemplate} và {@code PersonnelScopeService}.
     */
    public HrScopedReportService(JdbcTemplate db, PersonnelScopeService scope) { this.db=db; this.scope=scope; }

    /**
     * Chức năng: Lấy ID tài khoản HR hiện tại từ ngữ cảnh bảo mật.
     * Đầu vào: Không có (đọc từ {@code PersonnelScopeService.current()}).
     * Xử lý & Kết quả: Ném {@code AccessDeniedException} nếu không xác định được tài khoản HR hợp lệ; trả về {@code accountId}.
     */
    private long actor() {
        var actor = PersonnelScopeService.current();
        if (actor == null || !"HR".equals(actor.roleCode()) || actor.accountId() == null)
            throw new org.springframework.security.access.AccessDeniedException("Không xác định được phạm vi HR");
        return actor.accountId();
    }

    /**
     * Record nội bộ ánh xạ từng dòng kết quả nhóm thống kê nhân sự theo {@code EmployeeStatisticsRow}.
     */
    private record Group(Long groupId, String groupCode, String groupName, Long employeeCount) implements EmployeeStatisticsRow {
        public Long getGroupId() { return groupId; }
        public String getGroupCode() { return groupCode; }
        public String getGroupName() { return groupName; }
        public Long getEmployeeCount() { return employeeCount; }
    }

    /**
     * Chức năng: Thực thi câu SQL thống kê nhóm nhân sự và ánh xạ thành danh sách {@code EmployeeStatisticsRow}.
     * Đầu vào: Câu truy vấn {@code sql} và mảng tham số {@code args}.
     * Xử lý & Kết quả: Gọi {@code db.query} và trả về danh sách bản ghi {@code Group}.
     */
    private List<EmployeeStatisticsRow> groups(String sql, Object... args) {
        return db.query(sql, (rs,n) -> new Group(rs.getObject(1,Long.class),rs.getString(2),rs.getString(3),rs.getLong(4)),args);
    }

    /**
     * Chức năng: Thống kê cơ cấu nhân sự thuộc phạm vi quản lý của HR tại thời điểm {@code today}.
     * Đầu vào: Ngày mốc {@code today} dùng để xác định phân công phòng ban/chức vụ đang hiệu lực.
     * Xử lý & Kết quả: Sinh điều kiện lọc phạm vi từ {@code scope.sqlEmployees}, truy vấn 4 chiều thống kê
     * (phòng ban, chức vụ, trạng thái làm việc, trình độ chính) và trả về {@code EmployeeStatisticsResponse}.
     */
    public EmployeeStatisticsResponse employees(LocalDate today) {
        actor();
        String employees = scope.sqlEmployees("e.employee_id");
        // CTE lấy phân công hiệu lực mới nhất của mỗi nhân viên tại ngày báo cáo
        String assignment = """
            WITH effective AS (SELECT ea.employee_id,ea.department_id,ea.position_id,
             ROW_NUMBER() OVER (PARTITION BY ea.employee_id ORDER BY ea.effective_from DESC,ea.assignment_id DESC) rn
             FROM dbo.employee_assignments ea WHERE ea.effective_from<=? AND (ea.effective_to IS NULL OR ea.effective_to>?))
            """;
        var departments=groups(assignment+"SELECT d.department_id,COALESCE(d.department_code,'CHUA_PHAN_CONG'),COALESCE(d.department_name,N'Chưa có phân công hiệu lực'),COUNT(DISTINCT e.employee_id) FROM dbo.employees e LEFT JOIN effective a ON a.employee_id=e.employee_id AND a.rn=1 LEFT JOIN dbo.departments d ON d.department_id=a.department_id WHERE "+employees+" GROUP BY d.department_id,d.department_code,d.department_name ORDER BY d.department_name",today,today);
        var positions=groups(assignment+"SELECT p.position_id,COALESCE(p.position_code,'CHUA_PHAN_CONG'),COALESCE(p.position_name,N'Chưa có phân công hiệu lực'),COUNT(DISTINCT e.employee_id) FROM dbo.employees e LEFT JOIN effective a ON a.employee_id=e.employee_id AND a.rn=1 LEFT JOIN dbo.positions p ON p.position_id=a.position_id WHERE "+employees+" GROUP BY p.position_id,p.position_code,p.position_name ORDER BY p.position_name",today,today);
        var statuses=groups("SELECT CAST(NULL AS bigint),e.employment_status,e.employment_status,COUNT(DISTINCT e.employee_id) FROM dbo.employees e WHERE "+employees+" GROUP BY e.employment_status ORDER BY e.employment_status");
        var qualifications=groups("SELECT q.qualification_level_id,q.level_code,q.level_name,COUNT(DISTINCT e.employee_id) FROM dbo.employees e JOIN dbo.employee_qualifications eq ON eq.employee_id=e.employee_id AND eq.is_primary=1 JOIN dbo.qualification_levels q ON q.qualification_level_id=eq.qualification_level_id WHERE "+employees+" GROUP BY q.qualification_level_id,q.level_code,q.level_name ORDER BY q.level_name");
        return new EmployeeStatisticsResponse(departments,positions,statuses,qualifications);
    }

    /**
     * Chức năng: Thống kê số lượng hợp đồng lao động đã ký trong phạm vi HR theo kỳ báo cáo.
     * Đầu vào: Khoảng kỳ {@code from}-{@code to}, ngày mốc {@code date}, số ngày cảnh báo sắp hết hạn {@code days} và {@code department} (tùy chọn).
     * Xử lý & Kết quả: Kiểm tra quyền trên phòng ban lọc (nếu có), truy vấn tổng hợp hợp đồng {@code DA_KY} giao với phân công HR
     * qua {@code db.queryForObject} và trả về {@code ContractStatisticsResponse}.
     */
    public ContractStatisticsResponse contracts(LocalDate from, LocalDate to, LocalDate date, int days, Long department) {
        long hr=actor();
        if (department!=null) scope.department(department);
        String departmentFilter=department==null?"":" AND ea.department_id=?";
        List<Object> args=new ArrayList<>(List.of(date,date,date,days,date,to,from,hr,to,from));
        if(department!=null) args.add(department);
        return db.queryForObject("""
            SELECT COUNT(c.contract_id),COALESCE(SUM(CASE WHEN c.start_date<=? AND (c.end_date IS NULL OR c.end_date>=?) THEN 1 ELSE 0 END),0),
              COALESCE(SUM(CASE WHEN c.end_date>=? AND c.end_date<=DATEADD(day,?,CAST(? AS date)) THEN 1 ELSE 0 END),0)
            FROM dbo.contracts c WHERE c.status='DA_KY' AND c.start_date<=? AND (c.end_date IS NULL OR c.end_date>=?)
              AND EXISTS(SELECT 1 FROM dbo.employee_assignments ea WHERE ea.employee_id=c.employee_id AND
            """+GRANT+" AND ea.effective_from<=? AND (ea.effective_to IS NULL OR ea.effective_to>?) AND (c.end_date IS NULL OR ea.effective_from<=c.end_date) AND (ea.effective_to IS NULL OR ea.effective_to>c.start_date)"+departmentFilter+")",
            (rs,n)->new ContractStatisticsResponse(from,to,date,department,days,rs.getLong(1),rs.getLong(2),rs.getLong(3)),args.toArray());
    }

    /** Record trung gian lưu một đoạn thời gian nghỉ phép/tăng ca đã cắt theo phân công và thời gian nghỉ giải lao. */
    private record Segment(long id, LocalDateTime start, LocalDateTime end, LocalDateTime originalStart, LocalDateTime originalEnd, int breaks) {}
    /** Record trung gian lưu tổng số đơn duy nhất và tổng số giờ quy đổi. */
    private record Totals(long count, BigDecimal hours) {}
    /**
     * Chức năng: Tính tổng số đơn và tổng số giờ thực tế (đã trừ phút nghỉ giải lao) giao với phân công HR trong khoảng {@code from}-{@code to}.
     * Đầu vào: Thông tin bảng/cột nguồn, điều kiện lọc {@code predicate}, ID HR và khoảng thời gian {@code from}-{@code to}.
     * Xử lý & Kết quả: Truy vấn các đoạn giao với {@code employee_assignments} thuộc phạm vi HR, phân bổ tỷ lệ thời gian theo phần giao và trả về {@code Totals}.
     */
    private Totals segments(String source, String id, String employee, String start, String end, String breaks, String predicate, long hr, LocalDateTime from, LocalDateTime to) {
        String sql="SELECT "+id+",CASE WHEN "+start+"<CAST(ea.effective_from AS datetime2) THEN CAST(ea.effective_from AS datetime2) ELSE "+start+" END,"
            +"CASE WHEN ea.effective_to IS NOT NULL AND "+end+">CAST(ea.effective_to AS datetime2) THEN CAST(ea.effective_to AS datetime2) ELSE "+end+" END,"
            +start+","+end+","+breaks+" FROM "+source+" JOIN dbo.employee_assignments ea ON ea.employee_id="+employee
            +" AND CAST(ea.effective_from AS datetime2)<"+end+" AND (ea.effective_to IS NULL OR CAST(ea.effective_to AS datetime2)>"+start+") WHERE "+predicate
            +" AND "+start+"<? AND "+end+">? AND "+GRANT;
        List<Segment> rows=db.query(sql,(rs,n)->new Segment(rs.getLong(1),rs.getObject(2,LocalDateTime.class),rs.getObject(3,LocalDateTime.class),rs.getObject(4,LocalDateTime.class),rs.getObject(5,LocalDateTime.class),rs.getInt(6)),to,from,hr);
        Set<Long> ids=new HashSet<>(); BigDecimal millis=BigDecimal.ZERO;
        // Tính phần giao thực tế với kỳ báo cáo và trừ tỷ lệ thời gian nghỉ giải lao
        for(Segment s:rows){
            LocalDateTime a=s.start().isBefore(from)?from:s.start(), b=s.end().isAfter(to)?to:s.end();
            if(!a.isBefore(b)) continue;
            long overlap=Duration.between(a,b).toMillis(), full=Duration.between(s.originalStart(),s.originalEnd()).toMillis();
            if(full<=0) continue;
            ids.add(s.id());
            BigDecimal net=BigDecimal.valueOf(full).subtract(BigDecimal.valueOf(s.breaks()).multiply(BigDecimal.valueOf(60_000))).max(BigDecimal.ZERO);
            millis=millis.add(net.multiply(BigDecimal.valueOf(overlap)).divide(BigDecimal.valueOf(full),MathContext.DECIMAL128));
        }
        return new Totals(ids.size(),millis.divide(HOUR,4,RoundingMode.HALF_UP));
    }

    /**
     * Chức năng: Thống kê chấm công, nghỉ phép và tăng ca trong khoảng {@code from}-{@code to} thuộc phạm vi HR.
     * Đầu vào: Khoảng ngày {@code from}-{@code to} và cờ {@code invalidationColumn} cho biết DB có cột {@code invalidated_at} hay không.
     * Xử lý & Kết quả: Đếm số công {@code DI_LAM}/{@code VANG} đã xác nhận, tính tổng giờ nghỉ phép đã duyệt và tăng ca đã xác nhận qua {@code segments},
     * trả về {@code WorkStatisticsResponse}.
     */
    public WorkStatisticsResponse work(LocalDate from, LocalDate to, boolean invalidationColumn) {
        long hr=actor();
        String invalid=invalidationColumn?" AND ar.invalidated_at IS NULL":"";
        long[] attendance=db.queryForObject("""
            SELECT COALESCE(SUM(CASE WHEN ar.attendance_result='DI_LAM' THEN CAST(1 AS bigint) ELSE 0 END),0),
                   COALESCE(SUM(CASE WHEN ar.attendance_result='VANG' THEN CAST(1 AS bigint) ELSE 0 END),0)
            FROM dbo.attendance_records ar WHERE ar.work_date BETWEEN ? AND ? AND ar.verification_status='DA_XAC_NHAN'
             AND ar.confirmed_by IS NOT NULL AND ar.confirmed_at IS NOT NULL
            """+invalid+" AND EXISTS(SELECT 1 FROM dbo.employee_assignments ea WHERE ea.employee_id=ar.employee_id AND ea.effective_from<=ar.work_date AND (ea.effective_to IS NULL OR ea.effective_to>ar.work_date) AND "+GRANT+")",
            (rs,n)->new long[]{rs.getLong(1),rs.getLong(2)},from,to,hr);
        LocalDateTime start=from.atStartOfDay(),end=to.plusDays(1).atStartOfDay();
        Totals leave=segments("dbo.employee_requests er JOIN dbo.leave_request_details ld ON ld.request_id=er.request_id","er.request_id","er.employee_id","ld.leave_start","ld.leave_end","0","er.request_type='NGHI_PHEP' AND er.status='DA_DUYET' AND ld.leave_end>ld.leave_start",hr,start,end);
        Totals overtime=segments("dbo.overtime_requests o","o.overtime_id","o.employee_id","o.actual_start","o.actual_end","o.actual_break_minutes","o.status='DA_DUYET' AND o.confirmed_by IS NOT NULL AND o.confirmed_at IS NOT NULL AND o.actual_end>o.actual_start",hr,start,end);
        return new WorkStatisticsResponse(from,to,attendance[0],attendance[1],leave.count(),leave.hours(),overtime.count(),overtime.hours());
    }

    /**
     * Chức năng: Thống kê tổng hợp quỹ lương các kỳ lương đã chốt trong khoảng {@code from}-{@code to} thuộc phạm vi HR.
     * Đầu vào: Ngày bắt đầu kỳ {@code from} và ngày kết thúc kỳ {@code to}.
     * Xử lý & Kết quả: Truy vấn các đợt lương {@code DA_CHOT} có phiên bản cao nhất mỗi kỳ theo phạm vi phân công nhân viên của HR,
     * cộng dồn tổng thu nhập, phụ cấp, thưởng, khấu trừ và trả về {@code PayrollStatisticsResponse}.
     */
    public PayrollStatisticsResponse payroll(LocalDate from, LocalDate to) {
        long hr=actor();
        List<BatchSummary> batches=db.query("""
            SELECT pp.period_id,pp.period_code,pp.period_start,pp.period_end,pb.batch_id,pb.version_no,COUNT(DISTINCT pd.employee_id),
             SUM(CASE WHEN pl.direction_snapshot='ADD' THEN pl.amount ELSE 0 END),
             SUM(CASE WHEN pl.direction_snapshot='ADD' AND pl.component_code_snapshot IN ('PHU_CAP','PHU_CAP_DU_AN') THEN pl.amount ELSE 0 END),
             SUM(CASE WHEN pl.direction_snapshot='ADD' AND pl.component_code_snapshot='THUONG' THEN pl.amount ELSE 0 END),
             SUM(CASE WHEN pl.direction_snapshot='DEDUCT' THEN pl.amount ELSE 0 END)
            FROM dbo.payroll_periods pp JOIN dbo.payroll_batches pb ON pb.period_id=pp.period_id
            JOIN dbo.payroll_details pd ON pd.batch_id=pb.batch_id JOIN dbo.payroll_lines pl ON pl.payroll_detail_id=pd.payroll_detail_id
            WHERE pp.period_start>=? AND pp.period_end<=? AND pb.status='DA_CHOT' AND pb.locked_by IS NOT NULL AND pb.locked_at IS NOT NULL
              AND NOT EXISTS(SELECT 1 FROM dbo.payroll_batches newer WHERE newer.period_id=pb.period_id AND newer.status='DA_CHOT' AND newer.locked_by IS NOT NULL AND newer.locked_at IS NOT NULL AND newer.version_no>pb.version_no)
              AND EXISTS(SELECT 1 FROM dbo.employee_assignments ea WHERE ea.employee_id=pd.employee_id
                  AND ea.effective_from<=pp.period_start AND (ea.effective_to IS NULL OR ea.effective_to>pp.period_end) AND
            """+GRANT+") GROUP BY pp.period_id,pp.period_code,pp.period_start,pp.period_end,pb.batch_id,pb.version_no ORDER BY pp.period_start,pp.period_id",
            (rs,n)->new BatchSummary(rs.getLong(1),rs.getString(2),rs.getDate(3).toLocalDate(),rs.getDate(4).toLocalDate(),rs.getLong(5),rs.getInt(6),rs.getLong(7),amounts(rs.getBigDecimal(8),rs.getBigDecimal(9),rs.getBigDecimal(10),rs.getBigDecimal(11))),from,to,hr);
        BigDecimal gross=BigDecimal.ZERO,allowances=BigDecimal.ZERO,bonuses=BigDecimal.ZERO,deductions=BigDecimal.ZERO;long count=0;
        for(var batch:batches){var a=batch.totals();gross=gross.add(a.grossPayroll());allowances=allowances.add(a.allowances());bonuses=bonuses.add(a.bonuses());deductions=deductions.add(a.deductions());count+=batch.employeeCount();}
        return new PayrollStatisticsResponse(from,to,batches.size(),count,amounts(gross,allowances,bonuses,deductions),List.copyOf(batches));
    }
    /**
     * Chức năng: Đóng gói các thành phần tiền lương và tự tính thực nhận ({@code gross - deductions}).
     * Đầu vào: Tổng thu nhập gộp, phụ cấp, thưởng và các khoản khấu trừ.
     * Xử lý & Kết quả: Trả về đối tượng {@code Amounts}.
     */
    private static Amounts amounts(BigDecimal gross,BigDecimal allowances,BigDecimal bonuses,BigDecimal deductions){return new Amounts(gross,allowances,bonuses,deductions,gross.subtract(deductions));}
}
