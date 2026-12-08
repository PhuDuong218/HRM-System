package com.hrm.service;
import java.time.LocalDate;import java.util.Locale;
import com.hrm.enums.ContractTermKind;import com.hrm.exception.BusinessException;import org.springframework.http.HttpStatus;
/**
 * Lớp tiện ích tĩnh tính toán và sinh tự động các trường dẫn xuất của hợp đồng
 * (ngày kết thúc theo loại thời hạn và mã số hợp đồng chuẩn hóa).
 */
public final class ContractGeneratedFields {
 /**
  * Chức năng: Ngăn khởi tạo đối tượng từ lớp tiện ích tĩnh.
  */
 private ContractGeneratedFields(){}
 /**
  * Chức năng: Tính toán ngày kết thúc hợp đồng dựa trên loại thời hạn và ngày bắt đầu.
  * Đầu vào: {@code kind} (loại thời hạn), {@code months} (số tháng tối đa), {@code start} (ngày bắt đầu),
  * {@code supplied} (ngày kết thúc người dùng nhập nếu có).
  * Xử lý & Kết quả: Ném {@code BusinessException} nếu thiếu ngày bắt đầu hoặc số tháng ngoài khoảng 1-36;
  * trả về {@code null} nếu không xác định thời hạn, tính {@code start + months - 1 ngày} nếu xác định thời hạn,
  * hoặc giữ nguyên {@code supplied} cho các trường hợp khác (như thử việc).
  */
 public static LocalDate endDate(ContractTermKind kind,Integer months,LocalDate start,LocalDate supplied){
  if(start==null)throw new BusinessException(HttpStatus.BAD_REQUEST,"Cần ngày bắt đầu hợp đồng");
  if(kind==ContractTermKind.KHONG_XAC_DINH)return null;
  if(kind==ContractTermKind.XAC_DINH){if(months==null||months<1||months>36)throw new BusinessException(HttpStatus.BAD_REQUEST,"Loại hợp đồng cần số tháng từ 1 đến 36");return start.plusMonths(months).minusDays(1);}
  return supplied;
 }
 /**
  * Chức năng: Tạo mã số hợp đồng theo định dạng {@code <MÃ_LOẠI>-<6_CHỮ_SỐ>} (ví dụ: {@code HDLD-000001}).
  * Đầu vào: {@code typeCode} (mã loại hợp đồng hợp lệ) và {@code value} (số thứ tự từ sequence > 0).
  * Xử lý & Kết quả: Kiểm tra ký tự hợp lệ của {@code typeCode}, chuẩn hóa chữ hoa, ghép số thứ tự 6 chữ số
  * và đảm bảo tổng độ dài tối đa 50 ký tự; trả về số hợp đồng hoàn chỉnh.
  */
 public static String number(String typeCode,long value){
  if(typeCode==null||!typeCode.matches("[A-Za-z0-9_-]+")||value<=0)throw new BusinessException(HttpStatus.BAD_REQUEST,"Mã loại hợp đồng không hợp lệ để cấp số");
  String result=typeCode.toUpperCase(Locale.ROOT)+"-"+String.format(Locale.ROOT,"%06d",value);
  if(result.length()>50)throw new BusinessException(HttpStatus.BAD_REQUEST,"Mã loại hợp đồng quá dài để cấp số hợp đồng (tối đa 50 ký tự gồm số)");return result;
 }
}
