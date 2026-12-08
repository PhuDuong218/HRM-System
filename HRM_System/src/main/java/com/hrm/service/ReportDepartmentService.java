package com.hrm.service;

import com.hrm.dto.EmployeeStatisticsResponse;
import com.hrm.dto.PayrollStatisticsResponse;
import com.hrm.dto.WorkStatisticsResponse;
import com.hrm.dto.PageResponse;
import com.hrm.repository.projection.EmployeeStatisticsRow;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service tính toán báo cáo thống kê chuyên sâu theo phòng ban (nhân sự, biến động, hợp đồng, chấm công/nghỉ phép/OT và bảng lương).
 * Đánh dấu @Service và @Transactional(readOnly = true) để tối ưu hiệu năng truy vấn chỉ đọc qua NamedParameterJdbcTemplate.
 */
/** Read-only report calculations for a selected department. */
@Service
@Transactional(readOnly = true)
public class ReportDepartmentService {
    private final NamedParameterJdbcTemplate db;
    /**
     * Chức năng: Khởi tạo ReportDepartmentService với NamedParameterJdbcTemplate.
     * Đầu vào: db - đối tượng thực thi truy vấn SQL tham số đặt tên.
     * Xử lý & Kết quả: Lưu dependency để dùng cho các báo cáo phòng ban.
     */
    public ReportDepartmentService(NamedParameterJdbcTemplate db) { this.db = db; }

    /** Record nội bộ ánh xạ kết quả thống kê theo từng nhóm (phòng ban, chức vụ, trạng thái, trình độ). */
    private record Group(Long groupId, String groupCode, String groupName, Long employeeCount) implements EmployeeStatisticsRow {
        public Long getGroupId() { return groupId; }
        public String getGroupCode() { return groupCode; }
        public String getGroupName() { return groupName; }
        public Long getEmployeeCount() { return employeeCount; }
    }
    private static final String CURRENT = """
        WITH effective AS (SELECT ea.employee_id,ea.department_id,ea.position_id,
          ROW_NUMBER() OVER(PARTITION BY ea.employee_id ORDER BY ea.effective_from DESC,ea.assignment_id DESC) rn
          FROM dbo.employee_assignments ea WHERE ea.effective_from<=:today AND (ea.effective_to IS NULL OR ea.effective_to>:today))
        """;
    /**
     * Chức năng: Thực thi câu SQL thống kê nhóm nhân sự và ánh xạ về danh sách EmployeeStatisticsRow.
     * Đầu vào: sql - chuỗi truy vấn SQL; p - tham số truy vấn.
     * Xử lý & Kết quả: Gọi NamedParameterJdbcTemplate.query và trả về danh sách các nhóm thống kê.
     */
    private List<EmployeeStatisticsRow> groups(String sql, MapSqlParameterSource p) {
        return db.query(sql,p,(r,n)->new Group(r.getObject(1,Long.class),r.getString(2),r.getString(3),r.getLong(4)));
    }
    /**
     * Chức năng: Thống kê cơ cấu nhân sự đang thuộc một phòng ban cụ thể theo chức vụ, trạng thái làm việc và trình độ chính.
     * Đầu vào: departmentId - ID phòng ban cần thống kê.
     * Xử lý & Kết quả: Kiểm tra ID phòng ban, truy vấn phân công hiệu lực tại ngày hiện tại (giờ VN) và trả về EmployeeStatisticsResponse.
     */
    public EmployeeStatisticsResponse employees(long departmentId) {
        requireDepartment(departmentId);
        var p = new MapSqlParameterSource("department",departmentId).addValue("today",LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        // Giới hạn phạm vi nhân viên có phân công hiệu lực mới nhất (rn=1) tại phòng ban được chọn
        String base=" FROM dbo.employees e JOIN effective a ON a.employee_id=e.employee_id AND a.rn=1 AND a.department_id=:department ";
        var departments=groups(CURRENT+"SELECT d.department_id,d.department_code,d.department_name,COUNT(DISTINCT e.employee_id)"+base+"JOIN dbo.departments d ON d.department_id=a.department_id GROUP BY d.department_id,d.department_code,d.department_name",p);
        var positions=groups(CURRENT+"SELECT pos.position_id,COALESCE(pos.position_code,'CHUA_PHAN_CONG'),COALESCE(pos.position_name,N'Chưa có chức vụ'),COUNT(DISTINCT e.employee_id)"+base+"LEFT JOIN dbo.positions pos ON pos.position_id=a.position_id GROUP BY pos.position_id,pos.position_code,pos.position_name",p);
        var statuses=groups(CURRENT+"SELECT CAST(NULL AS bigint),e.employment_status,e.employment_status,COUNT(DISTINCT e.employee_id)"+base+"GROUP BY e.employment_status",p);
        var qualifications=groups(CURRENT+"SELECT q.qualification_level_id,q.level_code,q.level_name,COUNT(DISTINCT e.employee_id)"+base+"JOIN dbo.employee_qualifications eq ON eq.employee_id=e.employee_id AND eq.is_primary=1 JOIN dbo.qualification_levels q ON q.qualification_level_id=eq.qualification_level_id GROUP BY q.qualification_level_id,q.level_code,q.level_name",p);
        return new EmployeeStatisticsResponse(departments,positions,statuses,qualifications);
    }

    /** Record DTO đại diện cho thông tin chi tiết một nhân viên trong danh sách drill-down của báo cáo. */
    public record EmployeeDetail(long employeeId, String employeeCode, String employeeName,
            String departmentName, String positionName, String employmentStatus, LocalDate hireDate) {}

    /**
     * Chức năng: Lấy danh sách phân trang chi tiết nhân viên khi người dùng click vào một nhóm thống kê.
     * Đầu vào: groupBy (kiểu nhóm), groupId, groupCode, department (lọc phòng ban tùy chọn), page, size.
     * Xử lý & Kết quả: Validate phân trang và tiêu chí nhóm, truy vấn COUNT + OFFSET/FETCH và trả về PageResponse<EmployeeDetail>.
     */
    public PageResponse<EmployeeDetail> employeeDetails(String groupBy, Long groupId, String groupCode,
            Long department, int page, int size) {
        validatePage(page, size);
        if (department != null) requireDepartment(department);
        if (groupId != null && groupId < 1) throw new IllegalArgumentException("Nhóm nhân sự không hợp lệ");
        // Xây dựng điều kiện lọc động tương ứng với chiều thống kê được chọn trên biểu đồ
        String condition = switch (groupBy) {
            case "department" -> groupId == null ? "d.department_id IS NULL" : "d.department_id=:groupId";
            case "position" -> groupId == null ? "pos.position_id IS NULL" : "pos.position_id=:groupId";
            case "status" -> {
                if (!List.of("DANG_LAM", "DA_NGHI").contains(groupCode == null ? "" : groupCode))
                    throw new IllegalArgumentException("Trạng thái nhân sự không hợp lệ");
                yield "e.employment_status=:groupCode";
            }
            case "qualification" -> {
                if (groupId == null) throw new IllegalArgumentException("Thiếu nhóm trình độ");
                yield "EXISTS(SELECT 1 FROM dbo.employee_qualifications eq JOIN dbo.qualification_levels q ON q.qualification_level_id=eq.qualification_level_id WHERE eq.employee_id=e.employee_id AND eq.is_primary=1 AND q.qualification_level_id=:groupId)";
            }
            default -> throw new IllegalArgumentException("Cách nhóm nhân sự không hợp lệ");
        };
        var p = new MapSqlParameterSource("today", LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")))
                .addValue("groupId", groupId).addValue("groupCode", groupCode).addValue("department", department)
                .addValue("offset", (long) page * size).addValue("size", size);
        String base = """
            FROM dbo.employees e LEFT JOIN effective a ON a.employee_id=e.employee_id AND a.rn=1
            LEFT JOIN dbo.departments d ON d.department_id=a.department_id
            LEFT JOIN dbo.positions pos ON pos.position_id=a.position_id
            WHERE
            """ + condition + (department == null ? "" : " AND a.department_id=:department");
        long total = db.queryForObject(CURRENT + "SELECT COUNT(*) " + base, p, Long.class);
        var rows = db.query(CURRENT + "SELECT e.employee_id,e.employee_code,e.full_name,d.department_name,pos.position_name,e.employment_status,e.hire_date "
                + base + " ORDER BY e.employee_code,e.employee_id OFFSET :offset ROWS FETCH NEXT :size ROWS ONLY", p,
                (r,n) -> new EmployeeDetail(r.getLong(1), r.getString(2), r.getString(3), r.getString(4),
                        r.getString(5), r.getString(6), r.getDate(7).toLocalDate()));
        return new PageResponse<>(rows, page, size, total, totalPages(total, size));
    }

    /** Record DTO tổng hợp các khoản lương của một nhân viên trong một đợt bảng lương đã chốt. */
    public record PayrollEmployee(long payrollDetailId, long employeeId, String employeeCode,
            String employeeName, PayrollStatisticsResponse.Amounts totals) {}
    /** Record DTO biểu diễn từng dòng khoản cộng/trừ chi tiết trong phiếu lương của nhân viên. */
    public record PayrollLine(long lineId, String componentCode, String componentName, String direction,
            BigDecimal amount, String explanation) {}

    /**
     * Chức năng: Tạo mệnh đề FROM/WHERE cố định phạm vi bảng lương đã chốt (DA_CHOT) theo đợt và phòng ban.
     * Đầu vào: department - ID phòng ban lọc (null nếu lấy toàn công ty).
     * Xử lý & Kết quả: Ghép chuỗi SQL đảm bảo chỉ lấy batch đã khóa trong khoảng kỳ lương và thuộc phòng ban (nếu có).
     */
    // Use the selected immutable batch, never switch to another version while opening details.
    private String payrollScope(Long department) {
        return """
            FROM dbo.payroll_periods pp JOIN dbo.payroll_batches pb ON pb.period_id=pp.period_id
            JOIN dbo.payroll_details pd ON pd.batch_id=pb.batch_id
            JOIN dbo.payroll_lines pl ON pl.payroll_detail_id=pd.payroll_detail_id
            JOIN dbo.employees e ON e.employee_id=pd.employee_id
            WHERE pb.batch_id=:batchId AND pb.status='DA_CHOT' AND pb.locked_by IS NOT NULL AND pb.locked_at IS NOT NULL
              AND pp.period_start>=:fromDate AND pp.period_end<=:toDate
            """ + (department == null ? "" : """
              AND EXISTS(SELECT 1 FROM dbo.employee_assignments ea WHERE ea.employee_id=pd.employee_id
                AND ea.department_id=:department AND ea.effective_from<=pp.period_start
                AND (ea.effective_to IS NULL OR ea.effective_to>pp.period_end))
            """);
    }

    /**
     * Chức năng: Kiểm tra và đóng gói bộ tham số dùng chung cho các truy vấn chi tiết bảng lương.
     * Đầu vào: from, to (khoảng ngày), batchId (ID đợt bảng lương), department (ID phòng ban tùy chọn).
     * Xử lý & Kết quả: Validate ngày, batchId, department và trả về MapSqlParameterSource.
     */
    private MapSqlParameterSource payrollDetailParams(LocalDate from, LocalDate to, long batchId, Long department) {
        validatePayrollDates(from, to);
        if (batchId < 1) throw new IllegalArgumentException("ID bảng lương phải lớn hơn 0");
        if (department != null) requireDepartment(department);
        return params(from, to, department).addValue("batchId", batchId);
    }

    /**
     * Chức năng: Lấy danh sách phân trang tổng hợp lương từng nhân viên trong một đợt bảng lương đã chốt.
     * Đầu vào: from, to, batchId, department (tùy chọn), page, size.
     * Xử lý & Kết quả: Tính tổng thu nhập, phụ cấp, thưởng, khấu trừ trên các payroll_lines và trả về PageResponse<PayrollEmployee>.
     */
    public PageResponse<PayrollEmployee> payrollEmployees(LocalDate from, LocalDate to, long batchId,
            Long department, int page, int size) {
        validatePage(page, size);
        var p = payrollDetailParams(from, to, batchId, department)
                .addValue("offset", (long) page * size).addValue("size", size);
        String base = payrollScope(department);
        long total = db.queryForObject("SELECT COUNT(DISTINCT pd.payroll_detail_id) " + base, p, Long.class);
        // Tổng hợp từng nhóm khoản lương (thu nhập, phụ cấp, thưởng, khấu trừ) từ snapshot đã chốt
        var rows = db.query("""
            SELECT pd.payroll_detail_id,pd.employee_id,e.employee_code,e.full_name,
              SUM(CASE WHEN pl.direction_snapshot='ADD' THEN pl.amount ELSE 0 END),
              SUM(CASE WHEN pl.direction_snapshot='ADD' AND pl.component_code_snapshot IN ('PHU_CAP','PHU_CAP_DU_AN') THEN pl.amount ELSE 0 END),
              SUM(CASE WHEN pl.direction_snapshot='ADD' AND pl.component_code_snapshot='THUONG' THEN pl.amount ELSE 0 END),
              SUM(CASE WHEN pl.direction_snapshot='DEDUCT' THEN pl.amount ELSE 0 END)
            """ + base + " GROUP BY pd.payroll_detail_id,pd.employee_id,e.employee_code,e.full_name"
                + " ORDER BY e.employee_code,pd.payroll_detail_id OFFSET :offset ROWS FETCH NEXT :size ROWS ONLY", p,
                (r,n) -> new PayrollEmployee(r.getLong(1), r.getLong(2), r.getString(3), r.getString(4),
                        amounts(r.getBigDecimal(5), r.getBigDecimal(6), r.getBigDecimal(7), r.getBigDecimal(8))));
        return new PageResponse<>(rows, page, size, total, totalPages(total, size));
    }

    /**
     * Chức năng: Lấy danh sách các dòng khoản lương chi tiết của một nhân viên trong đợt bảng lương đã chọn.
     * Đầu vào: from, to, batchId, detailId (ID payroll_detail), department (tùy chọn).
     * Xử lý & Kết quả: Truy vấn bảng payroll_lines theo thứ tự line_no; ném 404 nếu không thuộc phạm vi/phiên bản hợp lệ.
     */
    public List<PayrollLine> payrollLines(LocalDate from, LocalDate to, long batchId, long detailId, Long department) {
        if (detailId < 1) throw new IllegalArgumentException("ID chi tiết lương phải lớn hơn 0");
        var p = payrollDetailParams(from, to, batchId, department).addValue("detailId", detailId);
        var rows = db.query("SELECT pl.payroll_line_id,pl.component_code_snapshot,pl.component_name_snapshot,pl.direction_snapshot,pl.amount,pl.explanation "
                + payrollScope(department) + " AND pd.payroll_detail_id=:detailId ORDER BY pl.line_no,pl.payroll_line_id", p,
                (r,n) -> new PayrollLine(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getBigDecimal(5), r.getString(6)));
        // Báo lỗi 404 nếu dòng lương không tồn tại hoặc không thuộc đúng đợt/phòng ban đang xem
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy dòng lương trong phiên bản và phạm vi đã chọn");
        return rows;
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của tham số phân trang.
     * Đầu vào: page (>= 0) và size (1..100).
     * Xử lý & Kết quả: Ném IllegalArgumentException nếu tham số phân trang vượt ngưỡng cho phép.
     */
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Phân trang không hợp lệ");
    }
    /**
     * Chức năng: Tính tổng số trang từ tổng số bản ghi và kích thước trang.
     * Đầu vào: total (tổng bản ghi), size (số bản ghi mỗi trang).
     * Xử lý & Kết quả: Chia làm tròn lên và trả về tổng số trang.
     */
    private int totalPages(long total, int size) { return (int) ((total + size - 1) / size); }

    /** Record DTO biểu diễn số lượng nhân sự vào mới (hired) và nghỉ việc (terminated) theo từng tháng. */
    public record Movement(String month, long hired, long terminated) {}
    /**
     * Chức năng: Thống kê biến động nhân sự (tuyển mới và nghỉ việc) theo từng tháng trong khoảng thời gian.
     * Đầu vào: from, to (khoảng ngày), department (ID phòng ban hoặc null cho toàn công ty).
     * Xử lý & Kết quả: Dùng CROSS APPLY tách sự kiện hire_date/termination_date theo tháng và trả về danh sách Movement.
     */
    public List<Movement> movements(LocalDate from, LocalDate to, Long department) {
        validate(from,to); if(department!=null)requireDepartment(department);
        var p=params(from,to,department);
        String condition=department==null?"":" AND EXISTS(SELECT 1 FROM dbo.employee_assignments ea WHERE ea.employee_id=e.employee_id AND ea.department_id=:department AND ea.effective_from<=events.event_date AND (ea.effective_to IS NULL OR ea.effective_to>events.event_date))";
        // Tách ngày vào làm và ngày nghỉ việc thành 2 dòng sự kiện để đếm theo từng tháng YYYY-MM
        return db.query("""
            SELECT CONVERT(char(7),events.event_date,126),SUM(CASE WHEN events.kind='H' THEN 1 ELSE 0 END),SUM(CASE WHEN events.kind='T' THEN 1 ELSE 0 END)
            FROM dbo.employees e CROSS APPLY (VALUES (e.hire_date,'H'),(e.termination_date,'T')) events(event_date,kind)
            WHERE events.event_date BETWEEN :fromDate AND :toDate
            """+condition+" GROUP BY CONVERT(char(7),events.event_date,126) ORDER BY 1",p,
            (r,n)->new Movement(r.getString(1),r.getLong(2),r.getLong(3)));
    }

    /** Record DTO thông tin rút gọn của phòng ban phục vụ bộ lọc báo cáo. */
    public record Department(long id, String code, String name) {}
    /**
     * Chức năng: Lấy danh sách toàn bộ phòng ban sắp xếp theo tên để hiển thị trên bộ lọc báo cáo.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Truy vấn bảng dbo.departments và trả về danh sách Department.
     */
    public List<Department> departments() {
        return db.query("SELECT department_id,department_code,department_name FROM dbo.departments ORDER BY department_name", (r,n)->new Department(r.getLong(1),r.getString(2),r.getString(3)));
    }
    /** Record DTO chi tiết hợp đồng lao động phục vụ danh sách hợp đồng sắp hết hạn hoặc đã hết hạn. */
    public record ContractDetail(long contractId, String employeeCode, String employeeName, LocalDate startDate, LocalDate endDate, String status) {}
    /**
     * Chức năng: Lấy danh sách phân trang hợp đồng sắp hết hạn (expiring) hoặc đã hết hạn (expired).
     * Đầu vào: from, to, reportDate (mốc so sánh), days (số ngày tới), department, kind, page, size.
     * Xử lý & Kết quả: Kiểm tra tham số lọc, lọc theo trạng thái/mốc ngày và phân công phòng ban, trả về PageResponse<ContractDetail>.
     */
    public PageResponse<ContractDetail> contracts(LocalDate from,LocalDate to,LocalDate reportDate,int days,Long department,String kind,int page,int size) {
        // Kiểm tra tính hợp lệ của ngày mốc, số ngày cảnh báo (0..3650) và phân trang
        validate(from,to); if(reportDate==null||reportDate.getYear()<1||days<0||days>3650||reportDate.plusDays(days).isAfter(LocalDate.of(9999,12,31))||page<0||size<1||size>100)throw new IllegalArgumentException("Bộ lọc hợp đồng không hợp lệ");
        if(department!=null)requireDepartment(department);
        if(!List.of("expiring","expired").contains(kind))throw new IllegalArgumentException("Loại hợp đồng không hợp lệ");
        var p=params(from,to,department).addValue("reportDate",reportDate).addValue("until",reportDate.plusDays(days)).addValue("offset",(long)page*size).addValue("size",size);
        String condition=kind.equals("expiring")?"c.status='DA_KY' AND c.end_date>=:reportDate AND c.end_date<=:until":"c.status IN ('DA_KY','DA_KET_THUC') AND c.end_date<:reportDate";
        String dept=department==null?"":" AND EXISTS(SELECT 1 FROM dbo.employee_assignments ea WHERE ea.employee_id=c.employee_id AND ea.department_id=:department AND ea.effective_from<=:toDate AND (ea.effective_to IS NULL OR ea.effective_to>:fromDate) AND (c.end_date IS NULL OR ea.effective_from<=c.end_date) AND (ea.effective_to IS NULL OR ea.effective_to>c.start_date))";
        String base=" FROM dbo.contracts c JOIN dbo.employees e ON e.employee_id=c.employee_id WHERE "+condition+" AND c.start_date<=:toDate AND (c.end_date IS NULL OR c.end_date>=:fromDate)"+dept;
        Long total=db.queryForObject("SELECT COUNT(*)"+base,p,Long.class);
        var items=db.query("SELECT c.contract_id,e.employee_code,e.full_name,c.start_date,c.end_date,c.status"+base+" ORDER BY c.end_date,c.contract_id OFFSET :offset ROWS FETCH NEXT :size ROWS ONLY",p,
            (r,n)->new ContractDetail(r.getLong(1),r.getString(2),r.getString(3),r.getDate(4).toLocalDate(),r.getDate(5).toLocalDate(),r.getString(6)));
        long count=total==null?0:total;
        return new PageResponse<>(items,page,size,count,(int)Math.min(Integer.MAX_VALUE,(count+size-1)/size));
    }

    /** Record nội bộ lưu từng đoạn thời gian nghỉ phép/tăng ca đã cắt theo giai đoạn nhân viên trực thuộc phòng ban. */
    private record Segment(long id, LocalDateTime start, LocalDateTime end, LocalDateTime originalStart, LocalDateTime originalEnd, int breaks) {}
    /** Record nội bộ lưu tổng số lượt và tổng số giờ sau khi quy đổi theo tỷ lệ thời gian thuộc phòng ban. */
    private record Totals(long count, BigDecimal hours) {}
    /**
     * Chức năng: Tính tổng số lượt và số giờ nghỉ phép hoặc tăng ca thuộc phạm vi phòng ban và khoảng ngày báo cáo.
     * Đầu vào: source (bảng nguồn), id/employee/start/end/breaks (tên cột), predicate (điều kiện lọc), p (tham số).
     * Xử lý & Kết quả: Giao khoảng thời gian bản ghi với hiệu lực phân công phòng ban, trừ phút nghỉ theo tỷ lệ và trả về Totals.
     */
    private Totals segments(String source,String id,String employee,String start,String end,String breaks,String predicate,MapSqlParameterSource p) {
        // Cắt đoạn thời gian theo ngày bắt đầu/kết thúc phân công phòng ban để tránh tính trùng khi chuyển phòng
        String sql="SELECT "+id+",CASE WHEN "+start+"<CAST(ea.effective_from AS datetime2) THEN CAST(ea.effective_from AS datetime2) ELSE "+start+" END,"
          +"CASE WHEN ea.effective_to IS NOT NULL AND "+end+">CAST(ea.effective_to AS datetime2) THEN CAST(ea.effective_to AS datetime2) ELSE "+end+" END,"
          +start+","+end+","+breaks+" FROM "+source+" JOIN dbo.employee_assignments ea ON ea.employee_id="+employee
          +" AND ea.department_id=:department AND CAST(ea.effective_from AS datetime2)<"+end+" AND (ea.effective_to IS NULL OR CAST(ea.effective_to AS datetime2)>"+start+") WHERE "+predicate
          +" AND "+start+"<:endExclusive AND "+end+">:startInclusive";
        var rows=db.query(sql,p,(r,n)->new Segment(r.getLong(1),r.getObject(2,LocalDateTime.class),r.getObject(3,LocalDateTime.class),r.getObject(4,LocalDateTime.class),r.getObject(5,LocalDateTime.class),r.getInt(6)));
        Set<Long> ids=new HashSet<>(); BigDecimal millis=BigDecimal.ZERO;
        LocalDateTime from=(LocalDateTime)p.getValue("startInclusive"),to=(LocalDateTime)p.getValue("endExclusive");
        // Quy đổi thời lượng thực tế (trừ giờ nghỉ giải lao) theo tỷ lệ phần giao nằm trong khoảng báo cáo
        for(var s:rows){var a=s.start().isBefore(from)?from:s.start();var b=s.end().isAfter(to)?to:s.end();if(!a.isBefore(b))continue;long overlap=Duration.between(a,b).toMillis(),full=Duration.between(s.originalStart(),s.originalEnd()).toMillis();if(full<=0)continue;ids.add(s.id());var net=BigDecimal.valueOf(full).subtract(BigDecimal.valueOf(s.breaks()).multiply(BigDecimal.valueOf(60_000))).max(BigDecimal.ZERO);millis=millis.add(net.multiply(BigDecimal.valueOf(overlap)).divide(BigDecimal.valueOf(full),MathContext.DECIMAL128));}
        return new Totals(ids.size(),millis.divide(BigDecimal.valueOf(3_600_000),4,RoundingMode.HALF_UP));
    }
    /**
     * Chức năng: Thống kê chấm công (đi làm/vắng), nghỉ phép đã duyệt và tăng ca đã xác nhận của một phòng ban.
     * Đầu vào: from, to (khoảng ngày), department (ID phòng ban).
     * Xử lý & Kết quả: Truy vấn attendance_records (bỏ bản ghi bị vô hiệu hóa nếu có cột) kết hợp tính segments nghỉ phép/OT, trả về WorkStatisticsResponse.
     */
    public WorkStatisticsResponse work(LocalDate from,LocalDate to,long department) {
        validate(from,to);requireDepartment(department);
        var p=params(from,to,department).addValue("startInclusive",from.atStartOfDay()).addValue("endExclusive",to.plusDays(1).atStartOfDay());
        // Kiểm tra động cột invalidated_at để tương thích DB trước/sau migration hủy chấm công
        Integer invalidColumn=db.getJdbcTemplate().queryForObject("SELECT COL_LENGTH('dbo.attendance_records','invalidated_at')",Integer.class);
        String invalid=invalidColumn==null?"":" AND ar.invalidated_at IS NULL";
        long[] attendance=db.queryForObject("""
            SELECT COALESCE(SUM(CASE WHEN ar.attendance_result='DI_LAM' THEN CAST(1 AS bigint) ELSE 0 END),0),
                   COALESCE(SUM(CASE WHEN ar.attendance_result='VANG' THEN CAST(1 AS bigint) ELSE 0 END),0)
            FROM dbo.attendance_records ar WHERE ar.work_date BETWEEN :fromDate AND :toDate
             AND ar.verification_status='DA_XAC_NHAN' AND ar.confirmed_by IS NOT NULL AND ar.confirmed_at IS NOT NULL
            """+invalid+" AND EXISTS(SELECT 1 FROM dbo.employee_assignments ea WHERE ea.employee_id=ar.employee_id AND ea.department_id=:department AND ea.effective_from<=ar.work_date AND (ea.effective_to IS NULL OR ea.effective_to>ar.work_date))",p,(r,n)->new long[]{r.getLong(1),r.getLong(2)});
        Totals leave=segments("dbo.employee_requests er JOIN dbo.leave_request_details ld ON ld.request_id=er.request_id","er.request_id","er.employee_id","ld.leave_start","ld.leave_end","0","er.request_type='NGHI_PHEP' AND er.status='DA_DUYET' AND ld.leave_end>ld.leave_start AND NOT EXISTS(SELECT 1 FROM dbo.employee_request_withdrawals w WHERE w.request_id=er.request_id)",p);
        Totals overtime=segments("dbo.overtime_requests o","o.overtime_id","o.employee_id","o.actual_start","o.actual_end","o.actual_break_minutes","o.status='DA_DUYET' AND o.confirmed_by IS NOT NULL AND o.confirmed_at IS NOT NULL AND o.actual_end>o.actual_start",p);
        return new WorkStatisticsResponse(from,to,attendance[0],attendance[1],leave.count(),leave.hours(),overtime.count(),overtime.hours());
    }
    /**
     * Chức năng: Thống kê tổng hợp quỹ lương của một phòng ban qua các kỳ lương đã chốt trong khoảng thời gian.
     * Đầu vào: from, to (khoảng ngày), department (ID phòng ban).
     * Xử lý & Kết quả: Lấy phiên bản batch DA_CHOT mới nhất mỗi kỳ, cộng dồn gross/phụ cấp/thưởng/khấu trừ và trả về PayrollStatisticsResponse.
     */
    public PayrollStatisticsResponse payroll(LocalDate from,LocalDate to,long department) {
        validatePayrollDates(from,to);requireDepartment(department);
        var p=params(from,to,department);
        // Chỉ chọn batch đã chốt có version_no cao nhất trong mỗi kỳ lương và nhân viên thuộc phòng ban suốt kỳ
        var batches=db.query("""
          SELECT pp.period_id,pp.period_code,pp.period_start,pp.period_end,pb.batch_id,pb.version_no,COUNT(DISTINCT pd.employee_id),
           SUM(CASE WHEN pl.direction_snapshot='ADD' THEN pl.amount ELSE 0 END),
           SUM(CASE WHEN pl.direction_snapshot='ADD' AND pl.component_code_snapshot IN ('PHU_CAP','PHU_CAP_DU_AN') THEN pl.amount ELSE 0 END),
           SUM(CASE WHEN pl.direction_snapshot='ADD' AND pl.component_code_snapshot='THUONG' THEN pl.amount ELSE 0 END),
           SUM(CASE WHEN pl.direction_snapshot='DEDUCT' THEN pl.amount ELSE 0 END)
          FROM dbo.payroll_periods pp JOIN dbo.payroll_batches pb ON pb.period_id=pp.period_id
          JOIN dbo.payroll_details pd ON pd.batch_id=pb.batch_id JOIN dbo.payroll_lines pl ON pl.payroll_detail_id=pd.payroll_detail_id
          WHERE pp.period_start>=:fromDate AND pp.period_end<=:toDate AND pb.status='DA_CHOT' AND pb.locked_by IS NOT NULL AND pb.locked_at IS NOT NULL
           AND NOT EXISTS(SELECT 1 FROM dbo.payroll_batches newer WHERE newer.period_id=pb.period_id AND newer.status='DA_CHOT' AND newer.locked_by IS NOT NULL AND newer.locked_at IS NOT NULL AND newer.version_no>pb.version_no)
           AND EXISTS(SELECT 1 FROM dbo.employee_assignments ea WHERE ea.employee_id=pd.employee_id AND ea.department_id=:department AND ea.effective_from<=pp.period_start AND (ea.effective_to IS NULL OR ea.effective_to>pp.period_end))
          GROUP BY pp.period_id,pp.period_code,pp.period_start,pp.period_end,pb.batch_id,pb.version_no ORDER BY pp.period_start,pp.period_id
          """,p,(r,n)->new PayrollStatisticsResponse.BatchSummary(r.getLong(1),r.getString(2),r.getDate(3).toLocalDate(),r.getDate(4).toLocalDate(),r.getLong(5),r.getInt(6),r.getLong(7),amounts(r.getBigDecimal(8),r.getBigDecimal(9),r.getBigDecimal(10),r.getBigDecimal(11))));
        BigDecimal gross=BigDecimal.ZERO,allowances=BigDecimal.ZERO,bonuses=BigDecimal.ZERO,deductions=BigDecimal.ZERO;long count=0;
        for(var batch:batches){var a=batch.totals();gross=gross.add(a.grossPayroll());allowances=allowances.add(a.allowances());bonuses=bonuses.add(a.bonuses());deductions=deductions.add(a.deductions());count+=batch.employeeCount();}
        return new PayrollStatisticsResponse(from,to,batches.size(),count,amounts(gross,allowances,bonuses,deductions),List.copyOf(batches));
    }
    /**
     * Chức năng: Tạo đối tượng Amounts chứa tổng thu nhập, phụ cấp, thưởng, khấu trừ và thực lĩnh (gross - deductions).
     * Đầu vào: gross, allowances, bonuses, deductions.
     * Xử lý & Kết quả: Tính net = gross.subtract(deductions) và trả về PayrollStatisticsResponse.Amounts.
     */
    private PayrollStatisticsResponse.Amounts amounts(BigDecimal gross,BigDecimal allowances,BigDecimal bonuses,BigDecimal deductions){return new PayrollStatisticsResponse.Amounts(gross,allowances,bonuses,deductions,gross.subtract(deductions));}
    /**
     * Chức năng: Tạo MapSqlParameterSource chứa cặp tham số fromDate, toDate và department dùng chung.
     * Đầu vào: from, to, department.
     * Xử lý & Kết quả: Đóng gói tham số và trả về MapSqlParameterSource.
     */
    private MapSqlParameterSource params(LocalDate from,LocalDate to,Long department){return new MapSqlParameterSource("fromDate",from).addValue("toDate",to).addValue("department",department);}
    /**
     * Chức năng: Kiểm tra ID phòng ban phải là số dương hợp lệ.
     * Đầu vào: department - ID phòng ban.
     * Xử lý & Kết quả: Ném IllegalArgumentException nếu department < 1.
     */
    private void requireDepartment(long department){if(department<1)throw new IllegalArgumentException("ID phòng ban phải lớn hơn 0");}
    /**
     * Chức năng: Kiểm tra khoảng ngày hợp lệ cho báo cáo bảng lương (từ 0001-01-01 đến 9999-12-31).
     * Đầu vào: from, to.
     * Xử lý & Kết quả: Ném IllegalArgumentException nếu null, from > to hoặc vượt giới hạn ngày của SQL Server.
     */
    private void validatePayrollDates(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to) || from.getYear() < 1 || to.isAfter(LocalDate.of(9999,12,31)))
            throw new IllegalArgumentException("Khoảng ngày báo cáo lương phải nằm từ 0001-01-01 đến 9999-12-31");
    }
    /**
     * Chức năng: Kiểm tra khoảng ngày hợp lệ cho các báo cáo thông thường (chấm công, hợp đồng, biến động).
     * Đầu vào: from, to.
     * Xử lý & Kết quả: Ném IllegalArgumentException nếu null, from > to hoặc to vượt quá 9999-12-30 (để cộng thêm 1 ngày an toàn).
     */
    private void validate(LocalDate from,LocalDate to){if(from==null||to==null||from.isAfter(to)||from.getYear()<1||to.isAfter(LocalDate.of(9999,12,30)))throw new IllegalArgumentException("Khoảng ngày báo cáo không hợp lệ");}
}
