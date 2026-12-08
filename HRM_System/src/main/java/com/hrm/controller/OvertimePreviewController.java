package com.hrm.controller;

import com.hrm.dto.OvertimeDTOs.BreakInput;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OvertimePreviewService;
import java.util.List;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Read-only preview, does not create/approve/confirm OT or change SQL data. */
/**
 * Controller cung cấp API xem trước (preview) phân bổ giờ tăng ca (OT) theo ngày ở chế độ chỉ đọc.
 * Đường dẫn API gốc: /api/overtime.
 *
 * @RestController đánh dấu bean REST trả về dữ liệu JSON trực tiếp.
 * @RequestMapping("/api/overtime") định nghĩa tiền tố URL chung cho nhóm API OT.
 * @ConditionalOnProperty chỉ kích hoạt controller khi cấu hình hrm.task.api-enabled=true.
 */
@RestController
@RequestMapping("/api/overtime")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class OvertimePreviewController {
    private final OvertimePreviewService service;

    /**
     * Khởi tạo controller và tiêm service xem trước tính toán tăng ca.
     *
     * @param service service xử lý tính toán thử giờ OT theo ngày
     */
    public OvertimePreviewController(OvertimePreviewService service) {
        this.service = service;
    }

    /**
     * DTO nhận danh sách các khoảng nghỉ chi tiết trong ca tăng ca để tính toán phân bổ theo ngày.
     * Annotation @Valid đảm bảo từng phần tử BreakInput được kiểm tra hợp lệ khi nhận request.
     */
    public record PreviewRequest(@Valid List<BreakInput> breaks) {
    }

    /**
     * Chức năng: POST /api/overtime/requests/{id}/preview - Xem trước kết quả phân bổ giờ OT theo ngày (không ghi nhận hay thay đổi dữ liệu SQL).
     * Đầu vào: @AuthenticationPrincipal lấy tài khoản đăng nhập; @PathVariable id là mã đơn OT; @Valid @RequestBody request chứa danh sách khoảng nghỉ.
     * Xử lý & Kết quả: Gọi service.preview(...) để kiểm tra quyền xem, đối chiếu chấm công thường và trả về đối tượng Preview gồm giờ thực tế, giờ hợp lệ, giờ vượt và hạn mức còn lại.
     */
    @PostMapping("/requests/{id}/preview")
    public OvertimePreviewService.Preview preview(@AuthenticationPrincipal AuthenticatedAccount principal,
            @PathVariable long id, @Valid @RequestBody PreviewRequest request) {
        return service.preview(principal, id, request.breaks());
    }
}
