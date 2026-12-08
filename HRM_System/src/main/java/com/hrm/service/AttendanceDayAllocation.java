package com.hrm.service;
import java.time.*;
import java.util.*;

/** Does not infer actual breaks from a schedule. Null detail means not verified. */
/**
 * Lớp tiện ích tính toán và phân bổ số phút làm việc thực tế (đã trừ giờ nghỉ) theo từng ngày dương lịch.
 * Không tự suy diễn giờ nghỉ từ lịch ca; nếu không có chi tiết khoảng nghỉ đã xác nhận (details == null) thì chỉ chấp nhận khi nghỉ = 0 hoặc ca nằm trọn trong 1 ngày.
 */
public final class AttendanceDayAllocation {
 /**
  * Hàm khởi tạo private để ngăn tạo instance cho lớp tiện ích chỉ chứa hàm tĩnh.
  */
 private AttendanceDayAllocation() {}
 /**
  * Chức năng: Phân bổ tổng số phút làm việc thuần (net minutes) của một ca chấm công thực tế về từng ngày LocalDate.
  * Đầu vào: Giờ vào/ra thực tế (start, end), tổng số phút nghỉ (aggregate) và danh sách các khoảng nghỉ chi tiết đã xác nhận (details, có thể null).
  * Xử lý & Kết quả: Đối chiếu tổng phút nghỉ với details nếu có rồi ủy quyền OvertimeTimeMath.net tách theo ngày; nếu không có details và aggregate > 0 thì yêu cầu ca không vắt qua ngày mới, trả về Map<LocalDate, Long>.
  */
 public static Map<LocalDate,Long> allocate(LocalDateTime start,LocalDateTime end,Integer aggregate,
         List<OvertimeTimeMath.Span> details) {
  OvertimeTimeMath.require(start!=null&&end!=null&&end.isAfter(start)&&aggregate!=null&&aggregate>=0,"Incomplete actual attendance");
  var actual=new OvertimeTimeMath.Span(start,end);
  // Nếu có danh sách chi tiết giờ nghỉ đã xác nhận, kiểm tra tổng khớp với aggregate rồi tách số phút thuần theo từng ngày.
  if(details!=null){
   var total=OvertimeTimeMath.breaks(actual,details);
   OvertimeTimeMath.require(total.toMinutes()==aggregate,"Actual break details disagree with attendance");
   return OvertimeTimeMath.net(List.of(actual),details);
  }
  // Trường hợp không có giờ nghỉ (aggregate == 0) thì có thể phân bổ thẳng qua các ngày mà không cần chi tiết nghỉ.
  if(aggregate==0)return OvertimeTimeMath.net(List.of(actual),List.of());
  // Khi có giờ nghỉ nhưng thiếu chi tiết khoảng nghỉ xác thực, không cho phép phân bổ công vắt qua nửa đêm.
  OvertimeTimeMath.require(start.toLocalDate().equals(end.minusNanos(1).toLocalDate()),"Cross-day attendance requires verified actual break details");
  var net=Duration.between(start,end).minusMinutes(aggregate);
  OvertimeTimeMath.require(!net.isNegative(),"Breaks exceed actual attendance");
  return Map.of(start.toLocalDate(),net.toMinutes());
 }
}
