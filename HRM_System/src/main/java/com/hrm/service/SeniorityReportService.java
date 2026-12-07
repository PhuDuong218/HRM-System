package com.hrm.service;

import java.security.Principal;
import java.time.*;
import java.text.Normalizer;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service thống kê báo cáo thâm niên công tác và tính bậc phụ cấp thâm niên cho nhân viên.
 * Đánh dấu @Service để Spring quản lý, hỗ trợ phân quyền theo phạm vi quản lý của HR/ADMIN, lọc từ khóa tiếng Việt không dấu và phân trang.
 */
@Service
public class SeniorityReportService {
    private final JdbcTemplate db;
    private final PersonnelAccessService access;
    private final PersonnelScopeService scope;
    private final PersonnelWorkflowSupport workflow;
    /**
     * Khởi tạo service báo cáo thâm niên với JdbcTemplate và các service hỗ trợ phân quyền, phạm vi nhân sự.
     */
    public SeniorityReportService(JdbcTemplate db, PersonnelAccessService access, PersonnelScopeService scope, PersonnelWorkflowSupport workflow) {
        this.db=db; this.access=access; this.scope=scope; this.workflow=workflow;
    }
    /** DTO lưu thông tin thâm niên chi tiết (năm, tháng, ngày, tổng tháng, mức phụ cấp và nhãn bậc thâm niên). */
    public record Tenure(int years,int months,int days,int totalMonths,long seniorityAllowance,String tierLabel) {
        /**
         * Constructor rút gọn tự động tính mức phụ cấp và nhãn bậc thâm niên từ số năm công tác.
         */
        public Tenure(int years,int months,int days,int totalMonths) {
            this(years,months,days,totalMonths,allowanceForYears(years),tierForYears(years));
        }
    }
    /**
     * Chức năng: Tính mức phụ cấp thâm niên (VNĐ) theo số năm công tác tròn năm.
     * Đầu vào: Số năm thâm niên (years).
     * Xử lý & Kết quả: Dưới 1 năm trả 0đ; 1 năm 500k; 2 năm 800k; 3-4 năm 1.2M; từ năm thứ 5 trở lên 1.5M cộng thêm 300k mỗi năm.
     */
    public static long allowanceForYears(int years) {
        if (years < 1) return 0L;
        if (years == 1) return 500_000L;
        if (years == 2) return 800_000L;
        if (years <= 4) return 1_200_000L;
        return 1_500_000L + (long)(years - 5) * 300_000L;
    }
    /**
     * Chức năng: Sinh nhãn bậc thâm niên hiển thị trên báo cáo dựa vào số năm công tác.
     * Đầu vào: Số năm thâm niên (years).
     * Xử lý & Kết quả: Trả về chuỗi mô tả bậc từ "Dưới 1 năm (Chưa hưởng)" đến "Bậc 4+ (X năm cống hiến)".
     */
    public static String tierForYears(int years) {
        if (years < 1) return "Dưới 1 năm (Chưa hưởng)";
        if (years == 1) return "Bậc 1 (Đủ 1 năm)";
        if (years == 2) return "Bậc 2 (Đủ 2 năm)";
        if (years <= 4) return "Bậc 3 (3 – 4 năm)";
        return "Bậc 4+ (" + years + " năm cống hiến)";
    }
    /** DTO một dòng nhân viên trong báo cáo thâm niên (mã, họ tên, ngày vào làm, ngày kết thúc tính và thông tin Tenure). */
    public record Row(long employeeId,String employeeCode,String fullName,LocalDate hireDate,LocalDate endDate,String status,Tenure tenure) {}
    /** DTO kết quả báo cáo thâm niên tổng hợp gồm các chỉ số thống kê nhóm thâm niên và danh sách nhân viên phân trang. */
    public record Report(LocalDate asOf,long totalEmployees,long underOneYear,long oneToFiveYears,long fiveYearsOrMore,List<Row> items,int page,int totalPages) {}
    /**
     * Chức năng: Tính thâm niên theo ngày kỷ niệm dương lịch thực tế giữa ngày vào làm và mốc kết thúc.
     * Đầu vào: Ngày vào làm (hire), ngày nghỉ việc (termination, nếu có) và ngày chốt báo cáo (asOf).
     * Xử lý & Kết quả: Chặn mốc kết thúc tại ngày nghỉ việc nếu nghỉ trước asOf, dùng Period.between tính năm/tháng/ngày và trả về Tenure.
     */
    // Calendar anniversaries, not a division by 365. Termination is the final working date.
    static Tenure calculate(LocalDate hire,LocalDate termination,LocalDate asOf) {
        LocalDate end=termination!=null&&termination.isBefore(asOf)?termination:asOf;
        if(hire==null||hire.isAfter(end)) return new Tenure(0,0,0,0);
        Period p=Period.between(hire,end);
        return new Tenure(p.getYears(),p.getMonths(),p.getDays(),p.getYears()*12+p.getMonths());
    }
    /**
     * Chức năng: Chuẩn hóa chuỗi tìm kiếm (bỏ dấu tiếng Việt, chuyển chữ thường, cắt khoảng trắng) để lọc từ khóa chính xác.
     * Đầu vào: Chuỗi đầu vào (s).
     * Xử lý & Kết quả: Dùng Normalizer NFD loại bỏ dấu thanh, chuyển đ/Đ thành d và trả về chuỗi đã chuẩn hóa.
     */
    static String normalize(String s) {
        return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFD).replaceAll("\\p{M}","").replace('đ','d').replace('Đ','D').toLowerCase(Locale.ROOT).trim();
    }
    /**
     * Chức năng: Tổng hợp báo cáo thâm niên nhân sự tại ngày chốt chỉ định, hỗ trợ lọc từ khóa và phân trang.
     * Đầu vào: Ngày chốt (date), từ khóa mã/tên (keyword), trang (page), kích thước trang (size) và Principal; dùng @Transactional(readOnly=true).
     * Xử lý & Kết quả: Kiểm tra quyền quản lý qua PersonnelAccessService.manager, giới hạn phạm vi HR qua PersonnelScopeService, tính thâm niên và thống kê nhóm (<1 năm, 1-5 năm, >=5 năm), trả về Report.
     */
    @Transactional(readOnly=true)
    public Report report(LocalDate date,String keyword,int page,int size,Principal principal) {
        var actor=access.manager(principal);
        LocalDate asOf=date==null?workflow.today():date;
        // Không cho phép xem báo cáo thâm niên tại mốc ngày ở tương lai
        if(asOf.isAfter(workflow.today())) throw PersonnelWorkflowSupport.bad("Ngày thống kê không được ở tương lai");
        if(page<0||size<1||size>100) throw PersonnelWorkflowSupport.bad("Phân trang không hợp lệ");
        if(keyword!=null&&keyword.length()>200) throw PersonnelWorkflowSupport.bad("Từ khóa tối đa 200 ký tự");
        // Nếu người xem là HR thì lọc theo phạm vi phòng ban phụ trách; ADMIN xem toàn công ty
        String filter="HR".equals(actor.role())?" AND "+scope.sqlEmployees("e.employee_id"):"";
        List<Row> rows=db.query("SELECT e.employee_id,e.employee_code,e.full_name,e.hire_date,e.termination_date,e.employment_status FROM dbo.employees e WHERE e.hire_date<=?"+filter+" ORDER BY e.hire_date,e.employee_id",(r,n)->{
            LocalDate hire=r.getObject(4,LocalDate.class),last=r.getObject(5,LocalDate.class);
            LocalDate end=last!=null&&last.isBefore(asOf)?last:asOf;
            return new Row(r.getLong(1),r.getString(2),r.getString(3),hire,end,r.getString(6),calculate(hire,last,asOf));
        },asOf);
        String q=normalize(keyword);
        rows=rows.stream().filter(r->normalize(r.employeeCode()+" "+r.fullName()).contains(q)).toList();
        long under=rows.stream().filter(r->r.tenure().totalMonths()<12).count();
        long five=rows.stream().filter(r->r.tenure().totalMonths()>=60).count();
        long start=Math.min((long)page*size,rows.size());
        return new Report(asOf,rows.size(),under,rows.size()-under-five,five,rows.subList((int)start,(int)Math.min(start+size,rows.size())),page,(rows.size()+size-1)/size);
    }
}
