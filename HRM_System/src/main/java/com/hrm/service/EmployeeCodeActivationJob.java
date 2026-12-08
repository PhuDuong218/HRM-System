package com.hrm.service;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;
/**
 * Tác vụ nền định kỳ (scheduled job) tự động kích hoạt đổi mã nhân viên khi chức vụ mới đến ngày có hiệu lực.
 * @Component đăng ký bean với Spring để bộ lập lịch (scheduler) tự động quản lý và thực thi.
 */
@Component
public class EmployeeCodeActivationJob {
 private final EmployeeCodeService service;
 /**
  * Chức năng: Khởi tạo job với EmployeeCodeService để thực hiện đồng bộ mã nhân viên.
  */
 public EmployeeCodeActivationJob(EmployeeCodeService service){this.service=service;}
 /**
  * Chức năng: Định kỳ quét và đổi mã cho các nhân viên có phân công chức vụ mới bắt đầu có hiệu lực.
  * Đầu vào / Annotation: @Scheduled(fixedDelayString) chạy lặp lại sau khi lần trước kết thúc một khoảng trễ cấu hình (mặc định 60000 ms).
  * Xử lý & Kết quả: Gọi service.syncDue() để đồng bộ mã nhân viên đến hạn.
  */
 @Scheduled(fixedDelayString="${hrm.employee-code.activation-ms:60000}")
 public void activate(){service.syncDue();}
}
