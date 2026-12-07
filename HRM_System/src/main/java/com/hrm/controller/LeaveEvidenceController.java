package com.hrm.controller;
import java.security.Principal;import com.hrm.service.*;import org.springframework.web.bind.annotation.*;
/**
 * Controller quản lý tải lên và đọc lại tệp minh chứng (JPG, PNG, PDF) cho đơn xin nghỉ phép (/employee-requests/evidence).
 * @RestController đánh dấu REST API trả JSON; @RequestMapping khai báo đường dẫn gốc.
 */
@RestController @RequestMapping("/employee-requests/evidence") public class LeaveEvidenceController {
 private final PersonnelAccessService access;private final EmployeeRequestService requests;private final LeaveEvidenceStore files;
 /** Khởi tạo controller với service kiểm tra quyền, service đơn từ và kho lưu trữ tệp minh chứng. */
 public LeaveEvidenceController(PersonnelAccessService access,EmployeeRequestService requests,LeaveEvidenceStore files){this.access=access;this.requests=requests;this.files=files;}
 /**
  * Chức năng: POST /employee-requests/evidence - Tải lên tệp minh chứng dạng Base64 cho người dùng hiện tại.
  * Đầu vào: @RequestBody LeaveEvidenceStore.Upload (chuỗi nội dung Base64), Principal p.
  * Xử lý & Kết quả: Xác thực tài khoản qua access.actor(p) rồi gọi files.upload để kiểm tra định dạng/dung lượng và lưu file.
  */
 @PostMapping public LeaveEvidenceStore.FileData upload(@RequestBody LeaveEvidenceStore.Upload body,Principal p){return files.upload(access.actor(p).accountId(),body.content());}
 /**
  * Chức năng: GET /employee-requests/evidence/{requestId} - Đọc tệp minh chứng đính kèm của một đơn từ.
  * Đầu vào: @PathVariable requestId (mã đơn), Principal p.
  * Xử lý & Kết quả: Lấy chi tiết đơn qua requests.detail (đã kiểm tra quyền xem) rồi đọc file từ files.read theo evidenceReference.
  */
 @GetMapping("/{requestId}") public LeaveEvidenceStore.FileData read(@PathVariable long requestId,Principal p){var detail=requests.detail(requestId,p);return files.read((String)detail.get("evidenceReference"));}
}
