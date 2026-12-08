package com.hrm.service;
import java.time.LocalDateTime;
/**
 * Lớp quy tắc nghiệp vụ kiểm tra điều kiện cho phép hủy đơn nghỉ phép của nhân viên.
 * Đánh dấu {@code final} cùng constructor {@code private} để sử dụng như lớp tiện ích tĩnh thuần túy.
 */
public final class LeaveCancellationPolicy {
 /** Ngăn khởi tạo thể hiện của lớp tiện ích. */
 private LeaveCancellationPolicy(){}
 /**
  * Chức năng: Xác định lý do chặn hủy đơn nghỉ phép (nếu có) dựa trên loại đơn, trạng thái và thời gian nghỉ.
  * Đầu vào: Loại đơn {@code type}, trạng thái {@code status}, cờ đã rút {@code withdrawn}, thời điểm bắt đầu nghỉ {@code start} và hiện tại {@code now}.
  * Xử lý & Kết quả: Chỉ cho phép hủy đơn {@code NGHI_PHEP} chưa bị hủy/rút, đang ở {@code CHO_DUYET} hoặc {@code DA_DUYET} và chưa tới giờ bắt đầu nghỉ;
  * trả về thông báo lỗi nếu bị chặn hoặc {@code null} nếu hợp lệ.
  */
 public static String blocker(String type,String status,boolean withdrawn,LocalDateTime start,LocalDateTime now){
  // Chỉ áp dụng quy trình hủy trực tiếp cho đơn nghỉ phép
  if(!"NGHI_PHEP".equals(type))return "Chỉ áp dụng hủy đơn nghỉ phép";
  if(withdrawn||"DA_HUY".equals(status))return "Đơn đã được hủy";
  if(!"CHO_DUYET".equals(status)&&!"DA_DUYET".equals(status))return "Chỉ hủy đơn đang chờ hoặc đã duyệt";
  // Nếu đã quá hoặc đúng giờ bắt đầu nghỉ thì buộc đi qua quy trình điều chỉnh riêng để tránh sai lệch công/quỹ phép
  if(start==null||!start.isAfter(now))return "Đã đến thời gian nghỉ; cần quy trình điều chỉnh riêng";
  return null;
 }
}
