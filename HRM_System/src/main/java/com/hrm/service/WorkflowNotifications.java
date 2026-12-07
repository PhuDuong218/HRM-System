package com.hrm.service;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/**
 * Service phát thông báo cho luồng duyệt đơn từ nhân sự (nghỉ phép, nghỉ việc) thông qua NotificationPublisher.
 * Đánh dấu @Service để Spring quản lý, gửi thông báo tới trưởng phòng / người duyệt cuối và chủ đơn khi trạng thái đơn thay đổi.
 */
@Service
public class WorkflowNotifications {
 private final JdbcTemplate db;private final NotificationPublisher publisher;
 /**
  * Khởi tạo service thông báo quy trình đơn từ với JdbcTemplate và NotificationPublisher.
  */
 public WorkflowNotifications(JdbcTemplate db,NotificationPublisher publisher){this.db=db;this.publisher=publisher;}
 /**
  * Chức năng: Tạo thông báo đẩy cho người duyệt hoặc người nộp đơn dựa trên hành động chuyển trạng thái đơn từ.
  * Đầu vào: Mã đơn (id), hành động (action: SUBMITTED, HEAD_APPROVED, APPROVED, REJECTED, HEAD_REJECTED, WITHDRAWN) và tài khoản thực hiện (actor); bắt buộc chạy trong transaction đang mở (@Transactional(propagation=Propagation.MANDATORY)).
  * Xử lý & Kết quả: Khi gửi/duyệt cấp phòng sẽ tìm trưởng phòng hoặc người duyệt cuối (approvers) để gửi thông báo chờ xử lý; đồng thời gửi cập nhật kết quả về tài khoản chủ đơn.
  */
 @Transactional(propagation=Propagation.MANDATORY)
 public void request(long id,String action,long actor){
  // Bỏ qua nếu hệ thống thông báo đang tắt cấu hình
  if(!publisher.enabled())return;
  var row=db.queryForMap("SELECT employee_id,request_type FROM dbo.employee_requests WHERE request_id=?",id);
  long employee=((Number)row.get("employee_id")).longValue();
  String type="NGHI_VIEC".equals(row.get("request_type"))?"nghỉ việc":"nghỉ phép";
  String key="employee_requests:"+id+":"+action;
  // Khi nộp đơn hoặc đã qua bước trưởng phòng, xác định danh sách người duyệt tiếp theo
  if("SUBMITTED".equals(action)||"HEAD_APPROVED".equals(action)){
   List<Long> next=List.of();
   if("SUBMITTED".equals(action))next=db.queryForList("""
    SELECT DISTINCT a.account_id FROM dbo.personnel_request_approval_stages s
    JOIN dbo.employee_assignments h ON h.department_id=s.department_id
    JOIN dbo.positions p ON p.position_id=h.position_id AND p.position_code='TRUONG_PHONG'
    JOIN dbo.accounts a ON a.employee_id=h.employee_id AND a.is_active=1
    JOIN dbo.employees e ON e.employee_id=a.employee_id AND e.employment_status='DANG_LAM'
    WHERE s.request_id=? AND s.stage_status='PENDING' AND a.employee_id<>?
    AND h.effective_from<=CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time')
    AND (h.effective_to IS NULL OR h.effective_to>CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time'))
    """,Long.class,id,employee);
   // Never bypass an existing pending head stage merely because its account is inactive.
   Integer pending=db.queryForObject("SELECT COUNT(*) FROM dbo.personnel_request_approval_stages WHERE request_id=? AND stage_status='PENDING'",Integer.class,id);
   // Chỉ chuyển thông báo sang cấp duyệt cuối (HR/ADMIN) khi không còn bước trưởng phòng đang chờ
   if(next.isEmpty()&&pending==0)next=approvers(employee);
   publisher.enqueue(key+":review",actor,"REQUEST_REVIEW_REQUIRED","Có đơn "+type+" cần xử lý","Một đơn "+type+" đang chờ bạn xem xét.","employee_requests",id,next);
  }
  // Gửi thông báo phản hồi trạng thái đơn về cho nhân viên đứng đơn (trừ bước vừa nộp)
  if(!"SUBMITTED".equals(action)){
   String message=switch(action){case "HEAD_APPROVED"->"Đơn của bạn đã được duyệt cấp phòng, đang chờ duyệt cuối.";case "APPROVED"->"Đơn của bạn đã được phê duyệt cuối.";case "REJECTED","HEAD_REJECTED"->"Đơn của bạn đã bị từ chối. Mở chi tiết để xem lý do.";case "WITHDRAWN"->"Đơn đã được rút hoặc hủy.";default->throw new IllegalArgumentException("Unsupported notification action");};
   var owners=db.queryForList("SELECT account_id FROM dbo.accounts WHERE employee_id=? AND is_active=1",Long.class,employee);
   publisher.enqueue(key+":owner",actor,"REQUEST_"+action,"Cập nhật đơn "+type,message,"employee_requests",id,owners);
  }
 }
 /**
  * Chức năng: Truy vấn danh sách mã tài khoản ADMIN hoặc HR có quyền phê duyệt cuối (REQUEST_APPROVE) cho đơn của nhân viên.
  * Đầu vào: Mã nhân viên đứng đơn (employee).
  * Xử lý & Kết quả: Lọc tài khoản đang hoạt động (khác chính nhân viên nộp đơn), có quyền REQUEST_APPROVE và (là ADMIN hoặc HR phụ trách phòng ban hiện tại của nhân viên), trả về List<Long> account_id.
  */
 private List<Long> approvers(long employee){return db.queryForList("""
  SELECT DISTINCT ac.account_id FROM dbo.accounts ac JOIN dbo.roles r ON r.role_id=ac.role_id
  JOIN dbo.employees manager ON manager.employee_id=ac.employee_id AND manager.employment_status='DANG_LAM'
  WHERE ac.is_active=1 AND ac.employee_id<>? AND r.role_code IN ('ADMIN','HR')
   AND EXISTS(SELECT 1 FROM dbo.role_permissions rp JOIN dbo.permissions p ON p.permission_id=rp.permission_id WHERE rp.role_id=r.role_id AND p.permission_code='REQUEST_APPROVE')
   AND (r.role_code='ADMIN' OR EXISTS(
    SELECT 1 FROM dbo.hr_department_scopes hs JOIN dbo.employee_assignments ea ON ea.department_id=hs.department_id
    WHERE hs.hr_account_id=ac.account_id AND hs.revoked_at IS NULL AND hs.effective_from<=SYSUTCDATETIME() AND (hs.effective_to IS NULL OR hs.effective_to>SYSUTCDATETIME())
    AND ea.employee_id=? AND ea.effective_from<=CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time')
    AND (ea.effective_to IS NULL OR ea.effective_to>CONVERT(date,SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time'))))
  """,Long.class,employee,employee);}
}
