package com.hrm.service;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service trung tâm tạo và đẩy các thông báo nghiệp vụ chấm công vào hàng đợi outbox:
 * thông báo duyệt/từ chối yêu cầu chấm công, thay đổi bản ghi công và nhắc nhở thiếu giờ vào/ra.
 *
 * @Service: Đánh dấu bean tầng nghiệp vụ trong Spring.
 */
@Service
public class AttendanceNotifications {
 private final JdbcTemplate db;private final NotificationPublisher publisher;private final AttendancePermissionService permissions;
 /**
  * Chức năng: Khởi tạo service thông báo chấm công với JdbcTemplate, NotificationPublisher
  *            và AttendancePermissionService để kiểm tra phạm vi người nhận.
  */
 public AttendanceNotifications(JdbcTemplate db,NotificationPublisher publisher,AttendancePermissionService permissions){this.db=db;this.publisher=publisher;this.permissions=permissions;}
 /**
  * Chức năng: Đẩy thông báo cho sự kiện xử lý yêu cầu chấm công từ cổng nhân viên.
  * Đầu vào: id (mã yêu cầu request_id), action (SUBMITTED, RECEIVED, APPROVED, REJECTED), actor (tài khoản thao tác).
  *          @Transactional(propagation = MANDATORY) bắt buộc chạy trong giao dịch hiện có của scheduleTransactionManager.
  * Xử lý & Kết quả: Nếu là SUBMITTED, lọc các tài khoản ADMIN/HR đang hoạt động có quyền ATTENDANCE_MANAGE
  *                  trên nhân viên và ngày làm việc (trừ người gửi); các trạng thái khác gửi cho người tạo yêu cầu
  *                  rồi gọi publisher.enqueue(...) với khóa chống trùng theo request_id và action.
  */
 @Transactional(value="scheduleTransactionManager",propagation=Propagation.MANDATORY)
 public void publish(long id,String action,Long actor){
  if(!publisher.enabled())return;
  var row=db.queryForMap("SELECT r.submitted_by,s.employee_id,s.work_date FROM dbo.attendance_portal_requests r JOIN dbo.work_schedules s ON s.schedule_id=r.schedule_id WHERE r.request_id=?",id);
  long employee=((Number)row.get("employee_id")).longValue(),sender=((Number)row.get("submitted_by")).longValue();
  LocalDate date=((java.sql.Date)row.get("work_date")).toLocalDate();
  List<Long> recipients=new ArrayList<>();
  // Khi gửi yêu cầu mới, tìm các ADMIN/HR đang làm việc có quyền quản lý ca làm này (bỏ qua chính người gửi)
  if("SUBMITTED".equals(action)){
   for(long candidate:db.queryForList("SELECT ac.account_id FROM dbo.accounts ac JOIN dbo.roles role ON role.role_id=ac.role_id JOIN dbo.employees e ON e.employee_id=ac.employee_id WHERE ac.is_active=1 AND e.employment_status='DANG_LAM' AND role.role_code IN ('ADMIN','HR')",Long.class)){
    if(candidate==sender)continue;
    try{permissions.requireAttendanceAccess(candidate,employee,date,AttendancePermissionService.MANAGE);recipients.add(candidate);}
    catch(ResponseStatusException e){if(e.getStatusCode().value()!=403)throw e;}
   }
  }else recipients.add(sender);
  // Ánh xạ hành động sang nội dung thông báo và ghi vào hàng đợi NotificationOutbox
  String message=switch(action){case "SUBMITTED"->"Có yêu cầu bổ sung / điều chỉnh công đang chờ xử lý.";case "RECEIVED"->"Yêu cầu công của bạn đã được tiếp nhận.";case "APPROVED"->"Yêu cầu công của bạn đã được chấp thuận.";case "REJECTED"->"Yêu cầu công của bạn đã bị từ chối. Mở chi tiết để xem lý do.";default->throw new IllegalArgumentException("Invalid attendance event");};
  publisher.enqueue("attendance_portal_requests:"+id+":"+action,actor,"ATTENDANCE_"+action,"Cập nhật yêu cầu chấm công",message,"attendance_portal_requests",id,recipients);
 }
 /**
  * Chức năng: Gửi thông báo cho nhân viên khi bản ghi chấm công có thay đổi (đối soát, bổ sung, điều chỉnh, xác nhận).
  * Đầu vào: id (mã chấm công attendance_id), action (mã sự kiện chấm công), actor (tài khoản thao tác).
  *          @Transactional(propagation = MANDATORY) yêu cầu phải nằm trong giao dịch scheduleTransactionManager đang mở.
  * Xử lý & Kết quả: Ánh xạ action sang nội dung thông báo (bỏ qua nếu không hỗ trợ), lấy employee_id, work_date
  *                  và row_version của bản ghi hợp lệ để làm khóa chống trùng khi gọi publisher.enqueue(...).
  */
 @Transactional(value="scheduleTransactionManager",propagation=Propagation.MANDATORY)
 public void publishRecord(long id,String action,Long actor){
  if(!publisher.enabled())return;
  String message=switch(action){
   case "ATTENDANCE_REVIEW_CHECK_IN"->"Giờ check-in của bạn đã được đối soát.";
   case "ATTENDANCE_REVIEW_CHECK_OUT"->"Giờ check-out của bạn đã được đối soát.";
   case "ATTENDANCE_CREATE"->"Công của bạn đã được bổ sung.";
   case "ATTENDANCE_CORRECT"->"Công của bạn đã được điều chỉnh.";
   case "ATTENDANCE_CONFIRM"->"Công của bạn đã được xác nhận.";
   case "ATTENDANCE_UNCONFIRM"->"Công của bạn đã được hủy xác nhận.";
   default->null;
  };
  if(message==null)return;
  var row=db.queryForMap("SELECT employee_id,work_date,CONVERT(varchar(18),row_version,1) version FROM dbo.attendance_records WHERE attendance_id=? AND invalidated_at IS NULL",id);
  var recipients=db.queryForList("SELECT account_id FROM dbo.accounts WHERE employee_id=? AND is_active=1",Long.class,row.get("employee_id"));
  publisher.enqueue("attendance_records:"+id+":"+action+":"+row.get("version"),actor,action,"Cập nhật chấm công",message+" Ngày ca: "+row.get("work_date")+".","attendance_records",id,recipients);
 }
 /**
  * Chức năng: Gửi thông báo nhắc nhở nhân viên bổ sung giờ check-in/check-out trước hạn chót.
  * Đầu vào: schedule (mã ca làm việc), employee (mã nhân viên), actor (tài khoản người nhắc),
  *          missing ("IN", "OUT" hoặc cả hai), deadline (thời hạn gửi đề xuất bổ sung).
  * Xử lý & Kết quả: Báo lỗi 503 nếu chưa bật thông báo, tìm các tài khoản EMPLOYEE/HR đang hoạt động
  *                  của nhân viên (loại trừ actor; báo 409 nếu trống), rồi đưa thông báo nhắc nhở vào outbox.
  */
 public void remindMissingClock(long schedule, long employee, long actor, String missing,
         java.time.LocalDateTime deadline) {
  // Không cho phép gửi nhắc nhở khi tính năng thông báo chấm công đang tắt
  if (!publisher.enabled()) throw new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
      "Chưa bật thông báo chấm công.");
  var recipients = db.queryForList("""
      SELECT a.account_id FROM dbo.accounts a JOIN dbo.roles r ON r.role_id=a.role_id
      WHERE a.employee_id=? AND a.is_active=1 AND a.account_id<>? AND r.role_code IN ('EMPLOYEE','HR')
      """, Long.class, employee, actor);
  // Báo xung đột nghiệp vụ nếu nhân viên chưa có tài khoản hợp lệ để nhận thông báo
  if (recipients.isEmpty()) throw new ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,
      "Nhân viên chưa có tài khoản nhận thông báo.");
  String portion = switch (missing) {
   case "IN" -> "giờ check-in";
   case "OUT" -> "giờ check-out";
   default -> "giờ check-in và check-out";
  };
  String due = deadline.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
  publisher.enqueue("attendance-reminder:"+schedule+":"+missing, actor, "ATTENDANCE_MISSING_CLOCK_REMINDER",
      "Bổ sung "+portion, "Ca làm còn thiếu "+portion+". Vui lòng mở chi tiết ca và gửi đề xuất trước "+due+".",
      "attendance_schedules", schedule, recipients);
 }

 /**
  * Chức năng: Đối soát lại một yêu cầu chấm công đang chờ xử lý và phát bù thông báo SUBMITTED nếu bị sót.
  * Đầu vào: id (mã yêu cầu chấm công request_id). @Transactional mở giao dịch trên scheduleTransactionManager.
  * Xử lý & Kết quả: Khóa hàng bản ghi bằng UPDLOCK, HOLDLOCK để kiểm tra trạng thái CHO_XU_LY
  *                  rồi gọi publish(id, "SUBMITTED", submitted_by) nếu vẫn đang chờ xử lý.
  */
 @Transactional("scheduleTransactionManager")
 public void reconcile(long id){
  if(!publisher.enabled())return;
  var rows=db.queryForList("SELECT submitted_by FROM dbo.attendance_portal_requests WITH(UPDLOCK,HOLDLOCK) WHERE request_id=? AND status='CHO_XU_LY'",Long.class,id);
  if(!rows.isEmpty())publish(id,"SUBMITTED",rows.get(0));
 }
}
