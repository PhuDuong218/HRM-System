package com.hrm.service;

import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** SQL Server sequences allocate numbers atomically across concurrent application instances. */
/**
 * Service cấp phát mã đơn nghỉ phép tự động theo từng nhóm loại nghỉ dựa trên Sequence
 * của SQL Server để đảm bảo tính duy nhất khi nhiều yêu cầu tạo đồng thời.
 * @Service đánh dấu đây là Spring bean tầng dịch vụ nghiệp vụ.
 */
@Service
public class LeaveRequestNumberService {
 /** Bảng ánh xạ cố định từ tiền tố mã đơn sang tên Sequence tương ứng trong SQL Server. */
 private static final Map<String,String> SEQUENCES=Map.of(
   "PN","leave_request_number_pn","PO","leave_request_number_po",
   "TS","leave_request_number_ts","KP","leave_request_number_kp","NP","leave_request_number_np");
 private final JdbcTemplate jdbc;
 /** Khởi tạo service với JdbcTemplate dùng để truy vấn loại nghỉ và gọi Sequence. */
 public LeaveRequestNumberService(JdbcTemplate jdbc){this.jdbc=jdbc;}
 /**
  * Ánh xạ mã loại nghỉ (typeCode) sang tiền tố 2 ký tự (PN: Phép năm, PO: Phép ốm,
  * TS: Thai sản, KP: Không lương, NP: Nghỉ phép khác).
  */
 public static String prefix(String typeCode){
  return switch(typeCode==null?"":typeCode.trim().toUpperCase(Locale.ROOT)){
   case "ANNUAL","PHEP_NAM" -> "PN";
   case "SICK","NGHI_OM" -> "PO";
   case "MATERNITY","THAI_SAN" -> "TS";
   case "UNPAID","KHONG_LUONG" -> "KP";
   default -> "NP";
  };
 }
 /**
  * Định dạng số thứ tự thành mã đơn chuẩn (ví dụ: PN-000001).
  * Kiểm tra tiền tố nằm trong danh sách cho phép và số thứ tự phải lớn hơn 0.
  */
 public static String format(String prefix,long number){
  if(!SEQUENCES.containsKey(prefix)||number<=0)throw new IllegalArgumentException("Invalid leave request number");
  return prefix+"-"+String.format(Locale.ROOT,"%06d",number);
 }
 /**
  * Sinh mã đơn nghỉ phép tiếp theo cho một loại nghỉ cụ thể.
  * Đầu vào: leaveTypeId; truy vấn type_code từ dbo.leave_types, lấy NEXT VALUE FOR từ Sequence và trả về mã đã định dạng.
  */
 public String next(long leaveTypeId){
  String type=jdbc.queryForObject("SELECT type_code FROM dbo.leave_types WHERE leave_type_id=?",String.class,leaveTypeId);
  String prefix=prefix(type);
  // Identifier comes exclusively from this fixed allowlist, never from request data.
  Long number=jdbc.queryForObject("SELECT NEXT VALUE FOR dbo."+SEQUENCES.get(prefix),Long.class);
  // Bảo vệ trường hợp Sequence không trả về giá trị
  if(number==null)throw new IllegalStateException("Leave request sequence returned no value");
  return format(prefix,number);
 }
}
