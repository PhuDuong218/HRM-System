package com.hrm.service;

import com.hrm.dto.AuditEvent;
import com.hrm.model.Employee;
import com.hrm.repository.EmployeeRepository;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/**
 * Service sinh mã nhân viên tự động theo tiền tố chức vụ và đồng bộ đổi mã khi nhân viên chuyển chức vụ có hiệu lực.
 * @Service đánh dấu bean tầng nghiệp vụ thao tác trực tiếp bộ đếm mã nhân viên qua JdbcTemplate và JPA.
 */
@Service
public class EmployeeCodeService {
 private final JdbcTemplate db; private final EmployeeRepository employees;
 private final AssignmentGuardService guard; private final AuditLogService audit; private final Clock clock;
 /**
  * Chức năng: Khởi tạo service với JdbcTemplate, repository nhân viên, guard khóa timeline, audit log và đồng hồ nghiệp vụ.
  */
 public EmployeeCodeService(JdbcTemplate db,EmployeeRepository employees,AssignmentGuardService guard,AuditLogService audit,@Qualifier("hrmBusinessClock") Clock clock){this.db=db;this.employees=employees;this.guard=guard;this.audit=audit;this.clock=clock;}
 /**
  * Chức năng: Quy đổi mã chức vụ sang tiền tố chuẩn dùng để cấp mã nhân viên.
  * Đầu vào: position (mã chức vụ như TV, GV, TRUONG_PHONG, HR, KT, IT, ADMIN_SYS...).
  * Xử lý & Kết quả: Trả về chuỗi tiền tố tương ứng (TVV, GV, TP, NS, KT, KTV, QT) hoặc ném lỗi 400 nếu chức vụ chưa có quy tắc.
  */
 public static String prefix(String position){return switch(position){case "TV","TVV"->"TVV";case "GV"->"GV";case "TRUONG_PHONG","TP"->"TP";case "HR","NS"->"NS";case "KT"->"KT";case "IT","KTV"->"KTV";case "ADMIN_SYS","QT"->"QT";default->throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Chức vụ chưa có quy tắc cấp mã nhân viên: "+position);};}
 /**
  * Chức năng: Cấp phát mã nhân viên kế tiếp duy nhất theo chức vụ, đảm bảo an toàn đồng thời.
  * Đầu vào / Annotation: position (mã chức vụ); Propagation.MANDATORY bắt buộc chạy trong transaction đang mở.
  * Xử lý & Kết quả: Khóa timeline, tăng bộ đếm trong employee_code_counters bằng UPDLOCK/HOLDLOCK và bỏ qua mã đã tồn tại trong bảng employees; trả về mã dạng <PREFIX><00001>.
  */
 @Transactional(propagation=Propagation.MANDATORY)
 public String next(String position){
  guard.lockTimeline();String prefix=prefix(position);
  // Tăng bộ đếm có khóa dòng (UPDLOCK, HOLDLOCK) để tránh cấp trùng mã khi chạy đồng thời
  var numbers=db.queryForList("UPDATE dbo.employee_code_counters WITH(UPDLOCK,HOLDLOCK) SET last_number=last_number+1 OUTPUT inserted.last_number WHERE prefix=? AND last_number<99999",Integer.class,prefix);
  if(numbers.size()!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Chưa cấu hình hoặc đã hết số cấp mã cho chức vụ "+position);
  String code=prefix+String.format(java.util.Locale.ROOT,"%05d",numbers.get(0));
  // Nếu mã vừa sinh đã tồn tại trong bảng employees thì tiếp tục lấy số kế tiếp
  while(Boolean.TRUE.equals(db.queryForObject("SELECT CASE WHEN EXISTS(SELECT 1 FROM dbo.employees WHERE employee_code=?) THEN CAST(1 AS bit) ELSE CAST(0 AS bit) END",Boolean.class,code))) {
   numbers=db.queryForList("UPDATE dbo.employee_code_counters WITH(UPDLOCK,HOLDLOCK) SET last_number=last_number+1 OUTPUT inserted.last_number WHERE prefix=? AND last_number<99999",Integer.class,prefix);
   if(numbers.size()!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Đã hết số cấp mã");
   code=prefix+String.format(java.util.Locale.ROOT,"%05d",numbers.get(0));
  }
  return code;
 }
 /**
  * Chức năng: Khởi tạo trạng thái theo dõi chức vụ cho nhân viên trong employee_code_state nếu chưa tồn tại.
  * Đầu vào / Annotation: employee (ID nhân viên), position (ID chức vụ); Propagation.MANDATORY.
  * Xử lý & Kết quả: Khóa timeline và chèn bản ghi theo dõi ban đầu với khóa UPDLOCK/HOLDLOCK.
  */
 @Transactional(propagation=Propagation.MANDATORY)
 public void track(Long employee,Long position){
  guard.lockTimeline();db.update("IF NOT EXISTS(SELECT 1 FROM dbo.employee_code_state WITH(UPDLOCK,HOLDLOCK) WHERE employee_id=?) INSERT dbo.employee_code_state(employee_id,position_id) VALUES(?,?)",employee,employee,position);
 }
 /**
  * Record nội bộ lưu thông tin chức vụ đang hiệu lực của nhân viên (ID, mã, tên chức vụ, ngày hiệu lực, người tạo).
  */
 private record Current(long position,String code,String name,LocalDate from,Long actor){}
 /**
  * Chức năng: Đồng bộ mã nhân viên theo chức vụ đang có hiệu lực tại ngày hiện tại; cấp mã mới nếu chức vụ thay đổi.
  * Đầu vào / Annotation: employee (entity nhân viên đã khóa), actor (ID người thực hiện, có thể null nếu job chạy), reason (lý do đổi mã); Propagation.MANDATORY.
  * Xử lý & Kết quả: Đối chiếu chức vụ hiệu lực với employee_code_state; nếu khác thì gọi next() lấy mã mới, cập nhật Employee/employee_code_state và ghi audit EMPLOYEE_POSITION_CODE_CHANGED.
  */
 @Transactional(propagation=Propagation.MANDATORY)
 public void sync(Employee employee,Long actor,String reason){
  guard.lockTimeline();LocalDate today=LocalDate.now(clock);
  var current=db.query("SELECT a.position_id,p.position_code,p.position_name,a.effective_from,a.created_by FROM dbo.employee_assignments a JOIN dbo.positions p ON p.position_id=a.position_id WHERE a.employee_id=? AND a.effective_from<=? AND (a.effective_to IS NULL OR a.effective_to>?)",(rs,n)->new Current(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getObject(4,LocalDate.class),rs.getObject(5,Long.class)),employee.getEmployeeId(),today,today);
  // Đảm bảo tại ngày hiện tại nhân viên chỉ có đúng 1 phân công đang hiệu lực
  if(current.size()!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Nhân viên phải có đúng một chức vụ đang hiệu lực");
  var c=current.get(0);var previous=db.queryForList("SELECT position_id FROM dbo.employee_code_state WHERE employee_id=?",Long.class,employee.getEmployeeId());
  // Chưa có mốc theo dõi thì khởi tạo và thoát; nếu chức vụ không đổi thì không cần đổi mã
  if(previous.isEmpty()){track(employee.getEmployeeId(),c.position());return;}
  long old=previous.get(0);if(old==c.position())return;
  // Chức vụ đã thay đổi: sinh mã mới, cập nhật hồ sơ nhân viên, cập nhật trạng thái và ghi audit log
  String oldName=db.queryForObject("SELECT position_name FROM dbo.positions WHERE position_id=?",String.class,old);
  String oldCode=employee.getEmployeeCode(),code=next(c.code());
  employee.setEmployeeCode(code);employee.setUpdatedBy(actor!=null?actor:c.actor());employee.setUpdatedAt(LocalDateTime.now(clock.withZone(ZoneOffset.UTC)));employees.saveAndFlush(employee);
  db.update("UPDATE dbo.employee_code_state SET position_id=? WHERE employee_id=?",c.position(),employee.getEmployeeId());
  audit.record(new AuditEvent(actor!=null?actor:c.actor(),"EMPLOYEE_POSITION_CODE_CHANGED","employees",employee.getEmployeeId().toString(),reason==null?"Đổi mã theo chức vụ có hiệu lực":reason,
    Map.of("employeeCode",oldCode,"positionId",old,"positionName",oldName),Map.of("employeeCode",code,"positionId",c.position(),"positionName",c.name(),"effectiveFrom",c.from().toString())));
 }
 /**
  * Chức năng: Quét các nhân viên đang làm việc có chức vụ hiệu lực mới khác với trạng thái đã lưu để tự động đổi mã.
  * Đầu vào / Annotation: Không có tham số; @Transactional mở giao dịch cho toàn bộ đợt đồng bộ.
  * Xử lý & Kết quả: Khóa timeline, lọc danh sách nhân viên đến hạn theo ngày hiện tại, khóa từng nhân viên (FOR UPDATE) và gọi sync().
  */
 @Transactional
 public void syncDue(){
  guard.lockTimeline();LocalDate today=LocalDate.now(clock);
  var ids=db.queryForList("SELECT DISTINCT e.employee_id FROM dbo.employee_code_state st JOIN dbo.employees e ON e.employee_id=st.employee_id JOIN dbo.employee_assignments a ON a.employee_id=e.employee_id WHERE e.employment_status='DANG_LAM' AND a.position_id<>st.position_id AND a.effective_from<=? AND (a.effective_to IS NULL OR a.effective_to>?)",Long.class,today,today);
  for(Long id:ids)sync(employees.findByIdForUpdate(id).orElseThrow(),null,"Tự đổi mã khi chức vụ mới bắt đầu có hiệu lực");
 }
}
