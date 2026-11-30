package com.hrm.service;

import java.security.Principal;
import java.time.*;
import java.text.Normalizer;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SeniorityReportService {
    private final JdbcTemplate db;
    private final PersonnelAccessService access;
    private final PersonnelScopeService scope;
    private final PersonnelWorkflowSupport workflow;
    public SeniorityReportService(JdbcTemplate db, PersonnelAccessService access, PersonnelScopeService scope, PersonnelWorkflowSupport workflow) {
        this.db=db; this.access=access; this.scope=scope; this.workflow=workflow;
    }
    public record Tenure(int years,int months,int days,int totalMonths,long seniorityAllowance,String tierLabel) {
        public Tenure(int years,int months,int days,int totalMonths) {
            this(years,months,days,totalMonths,allowanceForYears(years),tierForYears(years));
        }
    }
    public static long allowanceForYears(int years) {
        if (years < 1) return 0L;
        if (years == 1) return 500_000L;
        if (years == 2) return 800_000L;
        if (years <= 4) return 1_200_000L;
        return 1_500_000L + (long)(years - 5) * 300_000L;
    }
    public static String tierForYears(int years) {
        if (years < 1) return "Dưới 1 năm (Chưa hưởng)";
        if (years == 1) return "Bậc 1 (Đủ 1 năm)";
        if (years == 2) return "Bậc 2 (Đủ 2 năm)";
        if (years <= 4) return "Bậc 3 (3 – 4 năm)";
        return "Bậc 4+ (" + years + " năm cống hiến)";
    }
    public record Row(long employeeId,String employeeCode,String fullName,LocalDate hireDate,LocalDate endDate,String status,Tenure tenure) {}
    public record Report(LocalDate asOf,long totalEmployees,long underOneYear,long oneToFiveYears,long fiveYearsOrMore,List<Row> items,int page,int totalPages) {}
    // Calendar anniversaries, not a division by 365. Termination is the final working date.
    static Tenure calculate(LocalDate hire,LocalDate termination,LocalDate asOf) {
        LocalDate end=termination!=null&&termination.isBefore(asOf)?termination:asOf;
        if(hire==null||hire.isAfter(end)) return new Tenure(0,0,0,0);
        Period p=Period.between(hire,end);
        return new Tenure(p.getYears(),p.getMonths(),p.getDays(),p.getYears()*12+p.getMonths());
    }
    static String normalize(String s) {
        return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFD).replaceAll("\\p{M}","").replace('đ','d').replace('Đ','D').toLowerCase(Locale.ROOT).trim();
    }
    @Transactional(readOnly=true)
    public Report report(LocalDate date,String keyword,int page,int size,Principal principal) {
        var actor=access.manager(principal);
        LocalDate asOf=date==null?workflow.today():date;
        if(asOf.isAfter(workflow.today())) throw PersonnelWorkflowSupport.bad("Ngày thống kê không được ở tương lai");
        if(page<0||size<1||size>100) throw PersonnelWorkflowSupport.bad("Phân trang không hợp lệ");
        if(keyword!=null&&keyword.length()>200) throw PersonnelWorkflowSupport.bad("Từ khóa tối đa 200 ký tự");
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
