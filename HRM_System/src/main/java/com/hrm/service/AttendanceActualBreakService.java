package com.hrm.service;

import com.hrm.dto.AttendanceDTOs.AttendanceCorrection;
import com.hrm.security.AuthenticatedAccount;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service quản lý các khoảng nghỉ thực tế (actual breaks) của bản ghi chấm công.
 * Đánh dấu @Service, hỗ trợ tra cứu, đối chiếu tính hợp lệ và lưu các khoảng nghỉ kèm ghi nhật ký audit trên transaction lịch làm việc.
 */
@Service
public class AttendanceActualBreakService {
 /**
  * Record biểu diễn một khoảng thời gian nghỉ thực tế gồm giờ bắt đầu và giờ kết thúc.
  */
 public record Break(LocalDateTime start,LocalDateTime end) {}
 /**
  * Record dữ liệu đầu vào khi lưu lại các khoảng nghỉ thực tế, kèm phiên bản kiểm soát xung đột và lý do điều chỉnh.
  */
 public record Save(String expectedVersion,List<Break> breaks,String reason) {}
 /**
  * Record kết quả chi tiết trả về gồm trạng thái đã xác thực khoảng nghỉ hay chưa và danh sách các khoảng nghỉ.
  */
 public record Detail(boolean verified,List<Break> breaks) {}
 /**
  * Record nội bộ ánh xạ dữ liệu khoảng nghỉ đã lưu kèm thông tin chấm công gốc để kiểm tra tính khớp dữ liệu.
  */
 private record Stored(Break rest,LocalDateTime sourceStart,LocalDateTime sourceEnd,int minutes) {}
 private final JdbcTemplate db;private final AttendancePortalService portal;
 /**
  * Chức năng: Khởi tạo AttendanceActualBreakService với JdbcTemplate và AttendancePortalService.
  * Đầu vào: db (JdbcTemplate thao tác SQL), portal (service tra cứu và hiệu chỉnh chấm công).
  * Xử lý & Kết quả: Gán các dependency cho service.
  */
 public AttendanceActualBreakService(JdbcTemplate db,AttendancePortalService portal){this.db=db;this.portal=portal;}
 /**
  * Chức năng: Kiểm tra bảng dbo.attendance_actual_breaks đã tồn tại trong cơ sở dữ liệu hay chưa (đã chạy migration 012 chưa).
  * Đầu vào: Không có.
  * Xử lý & Kết quả: Truy vấn OBJECT_ID trên SQL Server và trả về true nếu bảng đã tồn tại.
  */
 private boolean installed(){return db.queryForObject("SELECT CASE WHEN OBJECT_ID('dbo.attendance_actual_breaks','U') IS NULL THEN 0 ELSE 1 END",Integer.class)==1;}
 /**
  * Record đại diện cho dữ liệu chấm công nguồn cần đối chiếu khoảng nghỉ thực tế.
  */
 public record Source(long id,LocalDateTime start,LocalDateTime end,Integer minutes) {}
 /**
  * Chức năng: Lấy hàng loạt danh sách khoảng nghỉ thực tế đã xác thực cho nhiều bản ghi chấm công cùng lúc.
  * Đầu vào: sources (danh sách các bản ghi chấm công nguồn cần kiểm tra).
  * Xử lý & Kết quả: Chia lô tối đa 500 ID truy vấn dbo.attendance_actual_breaks, chỉ giữ lại các bản ghi khớp hoàn toàn giờ vào/ra và tổng phút nghỉ gốc; trả về Map theo attendance_id.
  */
 public Map<Long,List<OvertimeTimeMath.Span>> verifiedMany(List<Source> sources){
  Map<Long,List<OvertimeTimeMath.Span>> result=new HashMap<>();
  // Bỏ qua nếu danh sách rỗng hoặc bảng attendance_actual_breaks chưa được tạo
  if(sources.isEmpty()||!installed())return result;
  Map<Long,List<Stored>> byAttendance=new HashMap<>();
  var ids=sources.stream().map(Source::id).distinct().toList();
  // Chia nhỏ danh sách ID theo từng cụm 500 phần tử để tránh vượt giới hạn tham số của SQL Server
  for(int offset=0;offset<ids.size();offset+=500){
   var chunk=ids.subList(offset,Math.min(offset+500,ids.size()));
   String placeholders=String.join(",",Collections.nCopies(chunk.size(),"?"));
   var rows=db.query("SELECT attendance_id,break_start,break_end,source_start,source_end,source_break_minutes FROM dbo.attendance_actual_breaks WHERE attendance_id IN ("+placeholders+") AND superseded_at IS NULL ORDER BY attendance_id,break_start",(rs,n)->Map.entry(rs.getLong(1),new Stored(new Break(rs.getObject(2,LocalDateTime.class),rs.getObject(3,LocalDateTime.class)),rs.getObject(4,LocalDateTime.class),rs.getObject(5,LocalDateTime.class),rs.getInt(6))),chunk.toArray());
   for(var row:rows)byAttendance.computeIfAbsent(row.getKey(),key->new ArrayList<>()).add(row.getValue());
  }
  // Chỉ công nhận khoảng nghỉ hợp lệ nếu dữ liệu nguồn (start, end, minutes) vẫn khớp với bản ghi chấm công hiện tại
  for(var source:sources){var rows=byAttendance.get(source.id());if(rows!=null&&!rows.isEmpty()&&rows.stream().allMatch(r->Objects.equals(source.start(),r.sourceStart())&&Objects.equals(source.end(),r.sourceEnd())&&Objects.equals(source.minutes(),r.minutes())))result.put(source.id(),rows.stream().map(r->new OvertimeTimeMath.Span(r.rest().start(),r.rest().end())).toList());}
  return result;
 }
 /**
  * Chức năng: Lấy danh sách khoảng nghỉ thực tế đã xác thực cho một bản ghi chấm công đơn lẻ.
  * Đầu vào: id (ID chấm công), start (giờ vào thực tế), end (giờ ra thực tế), minutes (tổng phút nghỉ).
  * Xử lý & Kết quả: Tái sử dụng verifiedMany và trả về danh sách Span tương ứng hoặc null nếu chưa khớp.
  */
 public List<OvertimeTimeMath.Span> verified(long id,LocalDateTime start,LocalDateTime end,Integer minutes){return verifiedMany(List.of(new Source(id,start,end,minutes))).get(id);}
 /**
  * Chức năng: Xem chi tiết các khoảng nghỉ thực tế của một ca làm việc theo phạm vi quyền người dùng.
  * Đầu vào: @Transactional(value="scheduleTransactionManager", readOnly=true); actor (người gọi), mine (chỉ xem của bản thân), schedule (ID lịch làm việc).
  * Xử lý & Kết quả: Gọi portal.detail để lấy bản ghi chấm công và kiểm tra quyền, đối chiếu khoảng nghỉ đã xác thực và trả về Detail.
  */
 @Transactional(value="scheduleTransactionManager",readOnly=true)
 public Detail detail(AuthenticatedAccount actor,boolean mine,long schedule){
  var row=portal.detail(actor,mine,schedule).row();
  var rests=row.attendanceId()==null?null:verified(row.attendanceId(),row.actualStart(),row.actualEnd(),row.actualBreakMinutes());
  return new Detail(rests!=null||row.attendanceId()!=null&&row.actualBreakMinutes()==0,rests==null?List.of():rests.stream().map(r->new Break(r.start(),r.end())).toList());
 }
 /**
  * Chức năng: Lưu và đối soát lại các khoảng nghỉ thực tế của một bản ghi chấm công chưa xác nhận.
  * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thực hiện), id (ID chấm công), body (phiên bản, danh sách khoảng nghỉ, lý do).
  * Xử lý & Kết quả: Khóa bản ghi nhân viên và chấm công (UPDLOCK, HOLDLOCK), kiểm tra quyền/trạng thái CHUA_XAC_NHAN/version, tính tổng phút nghỉ mới, cập nhật qua portal.correct, đánh dấu superseded dữ liệu cũ, chèn khoảng nghỉ mới, ghi audit_logs và trả về Detail.
  */
 @Transactional("scheduleTransactionManager")
 public Detail save(AuthenticatedAccount actor,long id,Save body){
  // Kiểm tra migration, dữ liệu đầu vào bắt buộc và bản ghi chấm công còn hiệu lực
  OvertimeTimeMath.require(installed(),"Apply migration 012 before saving actual breaks");
  OvertimeTimeMath.require(body!=null&&body.reason()!=null&&!body.reason().isBlank()&&body.reason().length()<=1000&&body.breaks()!=null,"Actual break reason and intervals are required");
  var ids=db.query("SELECT employee_id,schedule_id FROM dbo.attendance_records WHERE attendance_id=? AND invalidated_at IS NULL",(rs,n)->new long[]{rs.getLong(1),rs.getLong(2)},id);
  OvertimeTimeMath.require(ids.size()==1,"Attendance not found");
  // Khóa bi quan nhân viên và bản ghi chấm công để tránh xung đột cập nhật đồng thời
  db.queryForObject("SELECT employee_id FROM dbo.employees WITH(UPDLOCK,HOLDLOCK) WHERE employee_id=?",Long.class,ids.get(0)[0]);
  db.queryForObject("SELECT attendance_id FROM dbo.attendance_records WITH(UPDLOCK,HOLDLOCK) WHERE attendance_id=?",Long.class,id);
  var row=portal.detail(actor,false,ids.get(0)[1]).row();
  // Chỉ cho phép chỉnh sửa bản ghi thuộc phạm vi quản lý, ở trạng thái chưa xác nhận và đúng version
  OvertimeTimeMath.require(Objects.equals(row.attendanceId(),id)&&row.canEdit()&&"CHUA_XAC_NHAN".equals(row.verificationStatus()),"Only unconfirmed attendance in your management scope can be reconciled");
  OvertimeTimeMath.require(body.expectedVersion()!=null&&body.expectedVersion().equals(row.version()),"Attendance changed; reload before saving");
  OvertimeTimeMath.require(body.breaks().stream().allMatch(Objects::nonNull),"Invalid actual break");
  var rests=body.breaks().stream().map(r->new OvertimeTimeMath.Span(r.start(),r.end())).toList();
  // Tính lại tổng số phút nghỉ hợp lệ nằm trong khung giờ làm việc thực tế
  int minutes=Math.toIntExact(OvertimeTimeMath.breaks(new OvertimeTimeMath.Span(row.actualStart(),row.actualEnd()),rests).toMinutes());
  String before=db.queryForObject("SELECT (SELECT break_start,break_end FROM dbo.attendance_actual_breaks WHERE attendance_id=? AND superseded_at IS NULL FOR JSON PATH)",String.class,id);
  portal.correct(actor,id,new AttendanceCorrection(row.actualStart(),row.actualEnd(),minutes,row.attendanceResult(),body.reason().trim()));
  // Đánh dấu hết hiệu lực các khoảng nghỉ cũ trước khi chèn danh sách khoảng nghỉ mới
  db.update("UPDATE dbo.attendance_actual_breaks SET superseded_at=SYSUTCDATETIME() WHERE attendance_id=? AND superseded_at IS NULL",id);
  for(var rest:rests)db.update("INSERT dbo.attendance_actual_breaks(attendance_id,break_start,break_end,source_start,source_end,source_break_minutes,created_by) VALUES(?,?,?,?,?,?,?)",id,rest.start(),rest.end(),row.actualStart(),row.actualEnd(),minutes,actor.accountId());
  String after=db.queryForObject("SELECT (SELECT break_start,break_end FROM dbo.attendance_actual_breaks WHERE attendance_id=? AND superseded_at IS NULL FOR JSON PATH)",String.class,id);
  db.update("INSERT dbo.audit_logs(actor_account_id,action,target_table,target_record_key,reason,before_data_json,after_data_json) VALUES(?,'ATTENDANCE_ACTUAL_BREAKS','attendance_records',?,?,?,?)",actor.accountId(),Long.toString(id),body.reason().trim(),before,after);
  return detail(actor,false,row.scheduleId());
 }
}
