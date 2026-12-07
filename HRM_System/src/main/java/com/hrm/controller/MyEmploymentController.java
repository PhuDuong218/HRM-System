package com.hrm.controller;

import com.hrm.dto.*;
import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.MyEmploymentService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller cổng tự phục vụ (self-service) của nhân viên với đường dẫn gốc {@code /api/me}.
 * Dùng {@code @RestController} và {@code @RequestMapping("/api/me")} để nhân viên xem hợp đồng, phụ cấp và các quyết định nhân sự của chính mình.
 */
@RestController
@RequestMapping("/api/me")
public class MyEmploymentController {
    private final MyEmploymentService service;

    /**
     * Khởi tạo controller và tiêm {@code MyEmploymentService} để truy vấn dữ liệu lao động của nhân viên.
     */
    public MyEmploymentController(MyEmploymentService service) {
        this.service = service;
    }

    /**
     * Chức năng: Lấy danh sách hợp đồng lao động của nhân viên hiện tại có phân trang (GET {@code /api/me/contracts}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount actor}, {@code @RequestParam} {@code page} (mặc định 0) và {@code size} (mặc định 10).
     * Xử lý & Kết quả: Gọi {@code service.contracts(actor, page, size)}, trả về {@code PageResponse<MyContractResponse>}.
     */
    @GetMapping("/contracts")
    public PageResponse<MyContractResponse> contracts(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.contracts(actor, page, size);
    }

    /**
     * Chức năng: Xem chi tiết một hợp đồng lao động thuộc về nhân viên hiện tại (GET {@code /api/me/contracts/{id}}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount actor} và {@code @PathVariable Long id}.
     * Xử lý & Kết quả: Gọi {@code service.contractDetail(actor, id)}, trả về {@code MyContractDetailResponse}.
     */
    @GetMapping("/contracts/{id}")
    public MyContractDetailResponse contractDetail(@AuthenticationPrincipal AuthenticatedAccount actor,
            @PathVariable Long id) {
        return service.contractDetail(actor, id);
    }

    /**
     * Chức năng: Lấy danh sách các khoản phụ cấp hiện hành của nhân viên đang đăng nhập (GET {@code /api/me/allowances}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount actor}.
     * Xử lý & Kết quả: Gọi {@code service.allowances(actor)}, trả về {@code List<MyAllowanceResponse>}.
     */
    @GetMapping("/allowances")
    public List<MyAllowanceResponse> allowances(@AuthenticationPrincipal AuthenticatedAccount actor) {
        return service.allowances(actor);
    }

    /**
     * Chức năng: Lấy danh sách các quyết định nhân sự (bổ nhiệm, điều chuyển, khen thưởng/kỷ luật...) của nhân viên hiện tại có phân trang (GET {@code /api/me/decisions}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount actor}, {@code @RequestParam} {@code page} và {@code size}.
     * Xử lý & Kết quả: Gọi {@code service.decisions(actor, page, size)}, trả về {@code PageResponse<MyDecisionResponse>}.
     */
    @GetMapping("/decisions")
    public PageResponse<MyDecisionResponse> decisions(@AuthenticationPrincipal AuthenticatedAccount actor,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.decisions(actor, page, size);
    }
}
