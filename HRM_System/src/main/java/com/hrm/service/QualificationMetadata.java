package com.hrm.service;

import com.hrm.dto.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Service quản lý metadata mở rộng cho bằng cấp/chứng chỉ nhân viên (ngày cấp, ngày hết hạn, thứ bậc trình độ).
 * Đánh dấu @Service để Spring quản lý; giữ tương thích ngược với DB cũ chưa chạy migration 007.
 */
/** Additive metadata; old databases remain readable until the migration is applied. */
@Service
public class QualificationMetadata {
 @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;
 private final JdbcTemplate db;private final PersonnelWorkflowSupport support;
 private volatile boolean metadataColumnsReady = false;
 /** Record nội bộ lưu cặp ngày cấp và ngày hết hạn của một bằng cấp nhân viên. */
 private record QualDates(LocalDate issued, LocalDate expiry) {}
 /** Record nội bộ lưu snapshot dữ liệu metadata bằng cấp và thứ bậc trong bộ nhớ đệm (cache 60 giây). */
 private record Snapshot(Map<Long, QualDates> datesByQualId, Map<Long, Integer> rankByLevelId, Map<Long, Integer> maxRankByEmpId, long loadedAt) {}
 private volatile Snapshot cachedSnapshot = null;
 /**
  * Chức năng: Khởi tạo QualificationMetadata với các thành phần truy vấn JDBC và hỗ trợ nghiệp vụ.
  * Đầu vào: JdbcTemplate để truy vấn SQL thuần và PersonnelWorkflowSupport cung cấp ngày hiện tại/lỗi chuẩn.
  * Xử lý & Kết quả: Gán các dependency phục vụ đọc/ghi metadata bằng cấp.
  */
 public QualificationMetadata(JdbcTemplate db,PersonnelWorkflowSupport support){this.db=db;this.support=support;}
 /**
  * Chức năng: Kiểm tra bảng dữ liệu đã có các cột metadata của migration 007 hay chưa.
  * Đầu vào: Không có.
  * Xử lý & Kết quả: Truy vấn COL_LENGTH trên SQL Server; lưu cờ metadataColumnsReady nếu đã tồn tại và trả về boolean.
  */
 private boolean available(){
  if(metadataColumnsReady)return true;
  // Kiểm tra đồng thời sự tồn tại của cột issued_date và rank_order trong DB
  Integer v=db.queryForObject("SELECT CASE WHEN COL_LENGTH('dbo.employee_qualifications','issued_date') IS NOT NULL AND COL_LENGTH('dbo.qualification_levels','rank_order') IS NOT NULL THEN 1 ELSE 0 END",Integer.class);
  boolean found=v!=null&&v==1;
  if(found)metadataColumnsReady=true;
  return found;
 }
 /**
  * Chức năng: Tải và cache snapshot ngày hiệu lực bằng cấp cùng thứ bậc trình độ cao nhất của từng nhân viên.
  * Đầu vào: Không có.
  * Xử lý & Kết quả: Dùng JdbcTemplate truy vấn 3 bảng/nhóm dữ liệu, lưu cache 60 giây và trả về Snapshot.
  */
 private Snapshot snapshot() {
  long now = System.currentTimeMillis();
  Snapshot s = cachedSnapshot;
  // Tái sử dụng cache nếu chưa quá 60 giây để giảm tải truy vấn DB
  if (s != null && now - s.loadedAt() < 60_000L) return s;
  Map<Long, QualDates> dates = new HashMap<>();
  db.query("SELECT employee_qualification_id, issued_date, expiry_date FROM dbo.employee_qualifications", rs -> {
   java.sql.Date iss = rs.getDate(2);
   java.sql.Date exp = rs.getDate(3);
   dates.put(rs.getLong(1), new QualDates(iss == null ? null : iss.toLocalDate(), exp == null ? null : exp.toLocalDate()));
  });
  Map<Long, Integer> ranks = new HashMap<>();
  db.query("SELECT qualification_level_id, rank_order FROM dbo.qualification_levels", rs -> {
   int r = rs.getInt(2);
   ranks.put(rs.getLong(1), rs.wasNull() ? null : r);
  });
  Map<Long, Integer> maxRanks = new HashMap<>();
  // Tính thứ bậc cao nhất trong các bằng cấp chưa bị xóa và còn hạn của mỗi nhân viên
  db.query("SELECT q.employee_id, MAX(l.rank_order) FROM dbo.employee_qualifications q JOIN dbo.qualification_levels l ON l.qualification_level_id=q.qualification_level_id WHERE COALESCE(q.is_deleted,0)=0 AND (q.expiry_date IS NULL OR q.expiry_date>=?) GROUP BY q.employee_id", rs -> {
   int m = rs.getInt(2);
   if (!rs.wasNull()) maxRanks.put(rs.getLong(1), m);
  }, support.today());
  Snapshot next = new Snapshot(dates, ranks, maxRanks, now);
  cachedSnapshot = next;
  return next;
 }
 /**
  * Chức năng: Kiểm tra tính hợp lệ của ngày cấp và ngày hết hạn bằng cấp trước khi lưu.
  * Đầu vào: EmployeeQualificationRequestDTO chứa thông tin ngày cấp và ngày hết hạn.
  * Xử lý & Kết quả: Ném BadRequest (400) nếu ngày cấp ở tương lai hoặc ngày hết hạn nhỏ hơn ngày cấp.
  */
 public void validate(EmployeeQualificationRequestDTO r){
  // Không cho phép nhập ngày cấp lớn hơn ngày hiện tại
  if(r.getIssuedDate()!=null&&r.getIssuedDate().isAfter(support.today()))throw PersonnelWorkflowSupport.bad("Ngày cấp không được ở tương lai");
  // Có ngày hết hạn thì bắt buộc phải có ngày cấp và ngày hết hạn >= ngày cấp
  if(r.getExpiryDate()!=null&&(r.getIssuedDate()==null||r.getExpiryDate().isBefore(r.getIssuedDate())))throw PersonnelWorkflowSupport.bad("Ngày hết hạn phải từ ngày cấp trở đi");
 }
 /**
  * Chức năng: Lưu thông tin ngày cấp và ngày hết hạn cho bằng cấp nhân viên.
  * Đầu vào: id bằng cấp nhân viên và DTO yêu cầu EmployeeQualificationRequestDTO.
  * Xử lý & Kết quả: Validate dữ liệu, cập nhật DB qua JdbcTemplate, xóa cache và refresh EntityManager nếu có entity.
  */
 public void save(long id,EmployeeQualificationRequestDTO r){
  validate(r);if(!r.hasValidityDates())return;
  // Chặn lưu thời hạn bằng cấp nếu DB chưa áp dụng migration 007
  if(!available()){if(r.getIssuedDate()!=null||r.getExpiryDate()!=null)throw PersonnelWorkflowSupport.conflict("Cần migration 007 để lưu thời hạn bằng cấp");return;}
  db.update("UPDATE dbo.employee_qualifications SET issued_date=?,expiry_date=? WHERE employee_qualification_id=?",r.getIssuedDate(),r.getExpiryDate(),id);
  cachedSnapshot = null;
  var entity=em.find(com.hrm.model.EmployeeQualification.class,id);if(entity!=null)em.refresh(entity);
 }
 /**
  * Chức năng: Cập nhật thứ bậc (rank_order) cho một trình độ bằng cấp.
  * Đầu vào: level (ID trình độ) và rank (giá trị thứ bậc từ 0 đến 1000).
  * Xử lý & Kết quả: Kiểm tra biên 0..1000 và migration 007, cập nhật qualification_levels, xóa cache và refresh entity.
  */
 public void rank(long level,Integer rank){if(rank==null)return;if(rank<0||rank>1000)throw PersonnelWorkflowSupport.bad("Thứ bậc phải từ 0 đến 1000");if(!available())throw PersonnelWorkflowSupport.conflict("Cần migration 007 để xếp thứ bậc trình độ");db.update("UPDATE dbo.qualification_levels SET rank_order=? WHERE qualification_level_id=?",rank,level);cachedSnapshot=null;var entity=em.find(com.hrm.model.QualificationLevel.class,level);if(entity!=null)em.refresh(entity);}
 /**
  * Chức năng: Lấy thứ bậc hiện tại của một trình độ bằng cấp.
  * Đầu vào: level (ID trình độ bằng cấp).
  * Xử lý & Kết quả: Đọc từ snapshot cache nếu cột metadata khả dụng, ngược lại trả về null.
  */
 public Integer rank(long level){return available()?snapshot().rankByLevelId().get(level):null;}
 /**
  * Chức năng: Bổ sung thông tin ngày hiệu lực, trạng thái hết hạn, thứ bậc và cờ bằng cấp cao nhất vào DTO.
  * Đầu vào: EmployeeQualificationDTO gốc từ truy vấn chính.
  * Xử lý & Kết quả: Ghép dữ liệu từ snapshot, tính trạng thái NO_EXPIRY/EXPIRED/EXPIRING/VALID và trả về DTO mới.
  */
 public EmployeeQualificationDTO enrich(EmployeeQualificationDTO q){
  if(!available())return q;
  Snapshot snap = snapshot();
  QualDates d = snap.datesByQualId().get(q.employeeQualificationId());
  LocalDate issued = d == null ? null : d.issued();
  LocalDate expiry = d == null ? null : d.expiry();
  Integer rank = snap.rankByLevelId().get(q.qualificationLevelId());
  Integer max = snap.maxRankByEmpId().get(q.employeeId());
  // Phân loại trạng thái hạn sử dụng (sắp hết hạn trong vòng 30 ngày tính là EXPIRING)
  String status=expiry==null?"NO_EXPIRY":expiry.isBefore(support.today())?"EXPIRED":expiry.isAfter(support.today().plusDays(30))?"VALID":"EXPIRING";
  return new EmployeeQualificationDTO(q.employeeQualificationId(),q.employeeId(),q.qualificationLevelId(),q.levelCode(),q.levelName(),q.major(),q.institution(),q.graduationYear(),q.certificateNumber(),q.isPrimary(),issued,expiry,status,rank,rank!=null&&rank.equals(max)&&!"EXPIRED".equals(status));
 }
}
