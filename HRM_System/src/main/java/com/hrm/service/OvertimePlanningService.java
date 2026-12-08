package com.hrm.service;

import com.hrm.dto.OvertimeDTOs.BreakInput;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/** Exact planned net minutes from persisted interval details; no inferred break placement. */
/**
 * Service kiểm tra hợp lệ kế hoạch tăng ca (OT), khoảng nghỉ chi tiết,
 * chống trùng lịch làm việc chuẩn / đơn OT khác và kiểm soát trần 12 giờ thuần/ngày.
 */
public class OvertimePlanningService {
    private final JdbcTemplate db;
    /**
     * Khởi tạo service lập kế hoạch OT với {@code JdbcTemplate} để truy vấn lịch làm và đơn OT trong CSDL.
     */
    public OvertimePlanningService(JdbcTemplate db){this.db=db;}
    /**
     * Chức năng: Hàm tiện ích kiểm tra điều kiện nghiệp vụ; ném lỗi {@code 409 CONFLICT} nếu không thỏa mãn.
     */
    public static void require(boolean ok,String why){if(!ok)throw new ResponseStatusException(HttpStatus.CONFLICT,why);}
    /**
     * Chức năng: Kiểm tra hợp lệ khung giờ OT dự kiến đăng ký và các khoảng nghỉ (bắt buộc tròn phút).
     * Đầu vào: thời gian bắt đầu/kết thúc ({@code start}, {@code end}) và danh sách khoảng nghỉ ({@code breaks}).
     * Xử lý & Kết quả: Gọi {@link #validateIntervals} với {@code minuteAligned = true} và trả về danh sách đã sắp xếp.
     */
    public static List<BreakInput> validate(LocalDateTime start,LocalDateTime end,List<BreakInput> breaks){
        return validateIntervals(start,end,breaks,true);
    }
    /** Server clock readings retain seconds and fractional seconds. */
    /**
     * Chức năng: Kiểm tra hợp lệ khung giờ OT thực tế và các khoảng nghỉ thực tế (cho phép giữ giây từ đồng hồ server).
     * Đầu vào: {@code start}, {@code end}, {@code breaks}.
     * Xử lý & Kết quả: Gọi {@link #validateIntervals} với {@code minuteAligned = false} và trả về danh sách đã sắp xếp.
     */
    public static List<BreakInput> validateActual(LocalDateTime start,LocalDateTime end,List<BreakInput> breaks){
        return validateIntervals(start,end,breaks,false);
    }
    /**
     * Chức năng: Xác thực khung giờ OT, từng khoảng nghỉ không thiếu mốc, nằm trọn trong OT, không chồng lấn và OT thuần &gt; 0.
     * Đầu vào: {@code start}, {@code end}, {@code breaks}, cờ {@code minuteAligned} xác định có ép tròn phút hay không.
     * Xử lý & Kết quả: Sắp xếp danh sách nghỉ theo thời điểm bắt đầu, kiểm tra tuần tự và trả về {@code List<BreakInput>} hợp lệ.
     */
    private static List<BreakInput> validateIntervals(LocalDateTime start,LocalDateTime end,List<BreakInput> breaks,boolean minuteAligned){
        // Kiểm tra khung giờ OT hợp lệ và ép tròn phút đối với giờ đăng ký kế hoạch
        require(start!=null&&end!=null&&end.isAfter(start),"Khoảng OT không hợp lệ.");
        require(!minuteAligned||(start.getSecond()==0&&start.getNano()==0&&end.getSecond()==0&&end.getNano()==0),"Giờ OT phải theo phút.");
        var sorted=new ArrayList<>(breaks==null?List.<BreakInput>of():breaks);
        require(sorted.stream().allMatch(b->b!=null&&b.breakStart()!=null&&b.breakEnd()!=null),"Khoảng nghỉ thiếu thời điểm.");sorted.sort(Comparator.comparing(BreakInput::breakStart));LocalDateTime last=start;
        // Kiểm tra từng khoảng nghỉ phải nằm trong khung OT, theo thứ tự và không chồng lấn nhau
        for(var b:sorted){require(!b.breakStart().isBefore(last)&&b.breakEnd().isAfter(b.breakStart())&&!b.breakEnd().isAfter(end)&&(!minuteAligned||(b.breakStart().getSecond()==0&&b.breakEnd().getSecond()==0&&b.breakStart().getNano()==0&&b.breakEnd().getNano()==0)),minuteAligned?"Khoảng nghỉ phải nằm trong OT, theo phút và không chồng lấn.":"Khoảng nghỉ thực tế phải nằm trong OT và không chồng lấn.");last=b.breakEnd();}
        // Đảm bảo thời gian OT thuần sau khi trừ giờ nghỉ phải lớn hơn 0 phút
        require(net(start,end,sorted).values().stream().mapToLong(Long::longValue).sum()>0,"OT thuần phải lớn hơn 0 phút.");return sorted;
    }
    /**
     * Chức năng: Tính số phút làm việc thuần phân bổ theo từng ngày dương lịch (hỗ trợ khoảng thời gian vắt qua nửa đêm).
     * Đầu vào: {@code start}, {@code end} và danh sách khoảng nghỉ {@code rests}.
     * Xử lý & Kết quả: Cắt khoảng làm việc theo từng ngày dương lịch, trừ phần giao của từng khoảng nghỉ và trả về {@code Map<LocalDate, Long>}.
     */
    public static Map<LocalDate,Long> net(LocalDateTime start,LocalDateTime end,List<BreakInput> rests){
        Map<LocalDate,Long> out=new TreeMap<>();for(LocalDate d=start.toLocalDate();d.atStartOfDay().isBefore(end);d=d.plusDays(1)){
            LocalDateTime lo=start.isAfter(d.atStartOfDay())?start:d.atStartOfDay(),hi=end.isBefore(d.plusDays(1).atStartOfDay())?end:d.plusDays(1).atStartOfDay();long minutes=Duration.between(lo,hi).toMinutes();
            for(var b:rests){var a=lo.isAfter(b.breakStart())?lo:b.breakStart();var z=hi.isBefore(b.breakEnd())?hi:b.breakEnd();if(a.isBefore(z))minutes-=Duration.between(a,z).toMinutes();}out.put(d,minutes);
        }return out;
    }
    /**
     * Chức năng: Truy vấn danh sách khoảng nghỉ dự kiến đang hiệu lực của một đơn OT.
     * Đầu vào: mã đơn OT ({@code id}).
     * Xử lý & Kết quả: Đọc bảng {@code dbo.overtime_requested_breaks} và trả về danh sách {@link BreakInput}.
     */
    public List<BreakInput> rests(long id){return db.query("SELECT break_start,break_end FROM dbo.overtime_requested_breaks WHERE overtime_id=? AND is_active=1 ORDER BY break_start",(rs,n)->new BreakInput(rs.getObject(1,LocalDateTime.class),rs.getObject(2,LocalDateTime.class)),id);}
    /**
     * Chức năng: Kiểm tra toàn diện điều kiện trước khi lưu/cập nhật đơn OT của nhân viên (dùng khóa {@code HOLDLOCK} chống xung đột đồng thời).
     * Đầu vào: mã nhân viên ({@code employee}), khung giờ OT ({@code start}, {@code end}), mã đơn bỏ qua khi cập nhật ({@code skip}) và {@code breaks}.
     * Xử lý & Kết quả: Xác thực giờ nghỉ, kiểm tra không trùng đơn OT khác, không chồng lấn lịch làm chuẩn ({@code dbo.work_schedules}),
     * cộng tổng công chuẩn và OT từng ngày để đảm bảo không vượt quá 720 phút (12 giờ thuần/ngày).
     */
    public void check(long employee,LocalDateTime start,LocalDateTime end,long skip,List<BreakInput> breaks){
        // Kiểm tra không trùng thời gian với đơn OT khác đang hiệu lực của cùng nhân viên
        var valid=validate(start,end,breaks);Long overlaps=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.overtime_requests WITH(HOLDLOCK) WHERE employee_id=? AND overtime_id<>? AND status NOT IN ('TU_CHOI','DA_HUY') AND requested_start<? AND requested_end>?",Long.class,employee,skip,end,start);require(overlaps!=null&&overlaps==0,"OT trùng khoảng đăng ký khác.");
        // Kiểm tra khung OT không chồng lấn lên lịch làm việc chuẩn
        Long shifts=db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.work_schedules WITH(HOLDLOCK) WHERE employee_id=? AND cancelled_at IS NULL AND planned_start<? AND planned_end>?",Long.class,employee,end,start);require(shifts!=null&&shifts==0,"OT chồng lấn lịch làm chuẩn.");
        // Cộng dồn số phút công chuẩn và các đơn OT khác theo từng ngày để kiểm tra trần 12 giờ thuần (720 phút)
        Map<LocalDate,Long> totals=new TreeMap<>(net(start,end,valid));LocalDateTime lo=start.toLocalDate().atStartOfDay(),hi=end.minusNanos(1).toLocalDate().plusDays(1).atStartOfDay();
        db.query("SELECT schedule_id,planned_start,planned_end,planned_break_minutes FROM dbo.work_schedules WITH(HOLDLOCK) WHERE employee_id=? AND cancelled_at IS NULL AND planned_start<? AND planned_end>?",rs->{long sid=rs.getLong(1);var a=rs.getObject(2,LocalDateTime.class);var z=rs.getObject(3,LocalDateTime.class);var rests=db.query("SELECT break_start,break_end FROM dbo.work_schedule_breaks WHERE schedule_id=? AND superseded_at IS NULL ORDER BY break_start",(r,n)->new BreakInput(r.getObject(1,LocalDateTime.class),r.getObject(2,LocalDateTime.class)),sid);long sum=rests.stream().mapToLong(b->Duration.between(b.breakStart(),b.breakEnd()).toMinutes()).sum();require(sum==rs.getInt(4),"Lịch chuẩn chưa có đủ nghỉ chi tiết; cần đối soát trước.");net(a,z,rests).forEach((d,m)->{if(totals.containsKey(d))totals.merge(d,m,Long::sum);});},employee,hi,lo);
        db.query("SELECT overtime_id,requested_start,requested_end FROM dbo.overtime_requests WITH(HOLDLOCK) WHERE employee_id=? AND overtime_id<>? AND status IN ('CHO_DUYET','DA_DUYET') AND requested_start<? AND requested_end>?",rs->{net(rs.getObject(2,LocalDateTime.class),rs.getObject(3,LocalDateTime.class),rests(rs.getLong(1))).forEach((d,m)->{if(totals.containsKey(d))totals.merge(d,m,Long::sum);});},employee,skip,hi,lo);
        totals.forEach((d,m)->require(m<=720,"Tổng công chuẩn + OT vượt 12 giờ thuần ngày "+d));
    }
}
