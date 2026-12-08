package com.hrm.service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;
/**
 * Service quản lý trường bổ sung (hiện tại là giới tính) trên bảng {@code dbo.employees} với cơ chế cache và kiểm tra migration.
 * {@code @Service} đăng ký bean tầng nghiệp vụ trong Spring container.
 */
@Service
public class EmployeeSupplement {
 private final JdbcTemplate db;private final PersonnelWorkflowSupport support;
 private volatile boolean genderColumnReady = false;
 private volatile Map<Long, String> genderCache = Map.of();
 private volatile long genderCacheAt = 0L;
 @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;
 /**
  * Chức năng: Khởi tạo service quản lý thông tin bổ sung nhân viên.
  * Đầu vào: {@code db} ({@code JdbcTemplate}) để đọc/ghi SQL trực tiếp và {@code support} để ghi nhật ký audit và tạo lỗi chuẩn.
  * Xử lý & Kết quả: Lưu các dependency phục vụ truy vấn và cập nhật trường mở rộng.
  */
 public EmployeeSupplement(JdbcTemplate db,PersonnelWorkflowSupport support){this.db=db;this.support=support;}
 /**
  * Chức năng: Kiểm tra bảng {@code dbo.employees} đã có cột {@code gender} hay chưa.
  * Đầu vào: Không có; đọc cờ cache {@code genderColumnReady} hoặc truy vấn metadata SQL Server.
  * Xử lý & Kết quả: Gọi {@code COL_LENGTH('dbo.employees','gender')}; lưu cờ sẵn sàng nếu tồn tại và trả về {@code true/false}.
  */
 private boolean exists(){
  if(genderColumnReady)return true;
  // Kiểm tra schema động qua SQL Server COL_LENGTH để tránh lỗi khi chưa chạy migration 011.
  Integer v=db.queryForObject("SELECT CASE WHEN COL_LENGTH('dbo.employees','gender') IS NULL THEN 0 ELSE 1 END",Integer.class);
  boolean found=v!=null&&v==1;
  if(found)genderColumnReady=true;
  return found;
 }
 /**
  * Chức năng: Nạp và lưu tạm bản đồ giới tính của toàn bộ nhân viên trong 60 giây để giảm truy vấn lặp.
  * Đầu vào: Không có.
  * Xử lý & Kết quả: Nếu cache còn hạn dưới 60 giây và khác rỗng thì trả về ngay; ngược lại truy vấn {@code dbo.employees} bằng {@code JdbcTemplate}, cập nhật cache và trả về {@code Map<Long, String>}.
  */
 private Map<Long, String> loadGenderCache() {
  long now = System.currentTimeMillis();
  Map<Long, String> current = genderCache;
  // Trả về cache trong bộ nhớ nếu chưa quá TTL 60 giây.
  if (now - genderCacheAt < 60_000L && !current.isEmpty()) {
   return current;
  }
  Map<Long, String> loaded = new HashMap<>();
  db.query("SELECT employee_id, gender FROM dbo.employees", rs -> {
   loaded.put(rs.getLong(1), rs.getString(2));
  });
  genderCache = loaded;
  genderCacheAt = now;
  return loaded;
 }
 /**
  * Chức năng: Lấy giá trị giới tính hiện tại của một nhân viên.
  * Đầu vào: {@code employee} là ID nhân viên.
  * Xử lý & Kết quả: Nếu cột {@code gender} đã tồn tại thì tra từ cache và trả về chuỗi giới tính (hoặc {@code null}).
  */
 public String get(long employee){return exists()?loadGenderCache().get(employee):null;}
 /**
  * Chức năng: Cập nhật giới tính nhân viên và ghi nhận log audit độc lập.
  * Đầu vào: {@code employee} (ID nhân viên), {@code gender} (mã giới tính), {@code actor} (ID tài khoản thực hiện), {@code reason} (lý do sửa).
  * Xử lý & Kết quả: Gọi {@code save(..., true)} để cập nhật DB, làm mới cache và ghi audit.
  */
 public void save(long employee,String gender,long actor,String reason){
  save(employee,gender,actor,reason,true);
 }
 /** Profile writer includes this change in its single before/after audit event. */
 /**
  * Chức năng: Cập nhật giới tính trong luồng sửa hồ sơ tổng hợp mà không ghi thêm bản ghi audit riêng.
  * Đầu vào: {@code employee} (ID nhân viên), {@code gender} (mã giới tính), {@code actor} (ID người sửa), {@code reason} (lý do).
  * Xử lý & Kết quả: Gọi {@code save(..., false)} để đồng bộ dữ liệu, để luồng gọi tự ghi một sự kiện audit chung.
  */
 public void saveProfile(long employee,String gender,long actor,String reason){
  save(employee,gender,actor,reason,false);
 }
 /**
  * Chức năng: Kiểm tra hợp lệ, cập nhật cột {@code gender} trong DB, đồng bộ Hibernate EntityManager và tùy chọn ghi audit.
  * Đầu vào: {@code employee}, {@code gender}, {@code actor}, {@code reason} và cờ {@code recordAudit}.
  * Xử lý & Kết quả: Validate giá trị thuộc tập {@code MALE/FEMALE/OTHER/UNDISCLOSED}, cập nhật qua {@code JdbcTemplate}, xóa cache, gọi {@code em.refresh} và ghi audit qua {@code PersonnelWorkflowSupport} nếu có thay đổi.
  */
 private void save(long employee,String gender,long actor,String reason,boolean recordAudit){
  // Kiểm tra dữ liệu đầu vào và đảm bảo cột gender đã được migrate trước khi ghi.
  if(gender==null||gender.isBlank())throw PersonnelWorkflowSupport.bad("Vui lòng chọn giới tính");
  if(!Set.of("MALE","FEMALE","OTHER","UNDISCLOSED").contains(gender))throw PersonnelWorkflowSupport.bad("Giới tính chưa hợp lệ");
  if(!exists())throw PersonnelWorkflowSupport.conflict("Cần migration 011 để lưu thông tin giới tính");
  String before=get(employee);if(Objects.equals(before,gender))return;
  db.update("UPDATE dbo.employees SET gender=? WHERE employee_id=?",gender,employee);
  genderCacheAt=0L;
  // Làm mới entity trong persistence context để tránh đọc dữ liệu cũ từ Hibernate L1 cache.
  var entity=em.find(com.hrm.model.Employee.class,employee);if(entity!=null)em.refresh(entity);
  if(recordAudit)support.audit(actor,"EMPLOYEE_SUPPLEMENT_UPDATE","employees",employee,reason,Collections.singletonMap("gender",before),Map.of("gender",gender));
 }
}
