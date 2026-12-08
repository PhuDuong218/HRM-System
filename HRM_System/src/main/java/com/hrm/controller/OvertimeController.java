package com.hrm.controller;

import static com.hrm.dto.OvertimeDTOs.*;

import com.hrm.security.AuthenticatedAccount;
import com.hrm.service.OvertimeService;
import com.hrm.service.OvertimeWorkspaceService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Disabled unless hrm.task.api-enabled=true. JWT authentication required.
 * Authorization is enforced in the service layer (backend), never by the UI.
 *
 * Controller quản lý toàn bộ quy trình làm thêm giờ (OT) tại đường dẫn gốc {@code /api/overtime}: đăng ký, duyệt/từ chối, ghi nhận giờ thực tế, xác nhận và xử lý vượt ngưỡng.
 * Dùng {@code @RestController}, {@code @RequestMapping("/api/overtime")} và {@code @ConditionalOnProperty} để chỉ kích hoạt bean khi {@code hrm.task.api-enabled=true}.
 */
@RestController
@RequestMapping("/api/overtime")
@ConditionalOnProperty(prefix = "hrm.task", name = "api-enabled", havingValue = "true", matchIfMissing = false)
public class OvertimeController {
    private final OvertimeService service;
    private final OvertimeWorkspaceService workspace;

    /**
     * Khởi tạo controller và tiêm {@code OvertimeService} cùng {@code OvertimeWorkspaceService}.
     */
    public OvertimeController(OvertimeService service, OvertimeWorkspaceService workspace) {
        this.workspace=workspace;
        this.service = service;
    }

    /**
     * Chức năng: Đăng ký đơn làm thêm giờ (OT) mới (POST {@code /api/overtime/requests}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a} và {@code @Valid @RequestBody Register body}.
     * Xử lý & Kết quả: Gọi {@code service.register(a, body)}, trả về {@code OvertimeView}.
     */
    @PostMapping("/requests")
    public OvertimeView register(@AuthenticationPrincipal AuthenticatedAccount a,
            @Valid @RequestBody Register body) {
        return service.register(a, body);
    }

    /**
     * Chức năng: Lấy danh sách đơn OT theo trạng thái, khoảng ngày và phân trang (GET {@code /api/overtime/requests}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a}, {@code @RequestParam} {@code status}, {@code from}, {@code to} (chuẩn ISO date qua {@code @DateTimeFormat}), {@code page} và {@code size}.
     * Xử lý & Kết quả: Gọi {@code service.list(a, status, from, to, page, size)}, trả về {@code List<OvertimeView>}.
     */
    @GetMapping("/requests")
    public List<OvertimeView> list(@AuthenticationPrincipal AuthenticatedAccount a,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return service.list(a, status, from, to, page, size);
    }

    /**
     * Chức năng: Xem chi tiết một đơn làm thêm giờ theo ID (GET {@code /api/overtime/requests/{id}}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a} và {@code @PathVariable long id}.
     * Xử lý & Kết quả: Gọi {@code service.get(a, id)}, trả về {@code OvertimeDetail}.
     */
    @GetMapping("/requests/{id}")
    public OvertimeDetail get(@AuthenticationPrincipal AuthenticatedAccount a,
            @PathVariable long id) {
        return service.get(a, id);
    }

    /**
     * Chức năng: Chỉnh sửa thông tin đơn OT đã tạo (PUT {@code /api/overtime/requests/{id}}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a}, {@code @PathVariable long id} và {@code @Valid @RequestBody Register body}.
     * Xử lý & Kết quả: Gọi {@code service.update(a, id, body)}, trả về {@code OvertimeView}.
     */
    @PutMapping("/requests/{id}")
    public OvertimeView update(@AuthenticationPrincipal AuthenticatedAccount a,
            @PathVariable long id, @Valid @RequestBody Register body) {
        return service.update(a, id, body);
    }

    /**
     * Chức năng: Hủy đơn đăng ký làm thêm giờ kèm lý do (POST {@code /api/overtime/requests/{id}/cancel}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a}, {@code @PathVariable long id} và {@code @Valid @RequestBody Cancel body}.
     * Xử lý & Kết quả: Gọi {@code service.cancel(a, id, body.reason())}, trả về {@code OvertimeView}.
     */
    @PostMapping("/requests/{id}/cancel")
    public OvertimeView cancel(@AuthenticationPrincipal AuthenticatedAccount a,
            @PathVariable long id, @Valid @RequestBody Cancel body) {
        return service.cancel(a, id, body.reason());
    }

    /**
     * Chức năng: Phê duyệt đơn làm thêm giờ (POST {@code /api/overtime/requests/{id}/approve}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a} và {@code @PathVariable long id}.
     * Xử lý & Kết quả: Gọi {@code service.decide(a, id, true, null)}, trả về {@code OvertimeView}.
     */
    @PostMapping("/requests/{id}/approve")
    public OvertimeView approve(@AuthenticationPrincipal AuthenticatedAccount a,
            @PathVariable long id) {
        return service.decide(a, id, true, null);
    }

    /**
     * Chức năng: Từ chối đơn làm thêm giờ kèm lý do (POST {@code /api/overtime/requests/{id}/reject}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a}, {@code @PathVariable long id} và {@code @Valid @RequestBody Reject body}.
     * Xử lý & Kết quả: Gọi {@code service.decide(a, id, false, body.reason())}, trả về {@code OvertimeView}.
     */
    @PostMapping("/requests/{id}/reject")
    public OvertimeView reject(@AuthenticationPrincipal AuthenticatedAccount a,
            @PathVariable long id, @Valid @RequestBody Reject body) {
        return service.decide(a, id, false, body.reason());
    }

    /**
     * Chức năng: Cập nhật thời gian làm thêm giờ thực tế của đơn OT (PUT {@code /api/overtime/requests/{id}/actual}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a}, {@code @PathVariable long id}, {@code @Valid @RequestBody Actual body} và {@code @RequestHeader("If-Match") String version} (ETag kiểm soát xung đột phiên bản).
     * Xử lý & Kết quả: Tách chuỗi phiên bản kỳ vọng từ header {@code If-Match} rồi gọi {@code workspace.action(a, id, "actual", ...)}, trả về {@code OvertimeView}.
     */
    @PutMapping("/requests/{id}/actual")
    public OvertimeView actual(@AuthenticationPrincipal AuthenticatedAccount a,
            @PathVariable long id, @Valid @RequestBody Actual body,
            @RequestHeader("If-Match") String version) {
        // Bóc tách cặp dấu ngoặc kép bao quanh ETag trong header If-Match để kiểm tra optimistic locking
        String expected=version.length()>=2&&version.startsWith("\"")&&version.endsWith("\"")?version.substring(1,version.length()-1):version;
        return workspace.action(a,id,"actual",new OvertimeWorkspaceService.Mutation(expected,body.reason(),body));
    }

    /**
     * Chức năng: Xác nhận hoàn tất và chốt giờ công OT (POST {@code /api/overtime/requests/{id}/confirm}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a} và {@code @PathVariable long id}.
     * Xử lý & Kết quả: Gọi {@code service.confirm(a, id)}, trả về {@code OvertimeView}.
     */
    @PostMapping("/requests/{id}/confirm")
    public OvertimeView confirm(@AuthenticationPrincipal AuthenticatedAccount a,
            @PathVariable long id) {
        return service.confirm(a, id);
    }

    /**
     * Chức năng: Mở lại trạng thái xác nhận đơn OT để điều chỉnh (POST {@code /api/overtime/requests/{id}/reopen-confirmation}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a}, {@code @PathVariable long id}, {@code @Valid @RequestBody ReopenConfirmation body} và {@code @RequestHeader("If-Match") String version}.
     * Xử lý & Kết quả: Bóc tách ETag từ header {@code If-Match} và gọi {@code workspace.action(a, id, "reopen", ...)}, trả về {@code OvertimeView}.
     */
    @PostMapping("/requests/{id}/reopen-confirmation")
    public OvertimeView reopenConfirmation(@AuthenticationPrincipal AuthenticatedAccount a,
            @PathVariable long id, @Valid @RequestBody ReopenConfirmation body,@RequestHeader("If-Match") String version) {
        // Bóc tách cặp dấu ngoặc kép của ETag từ header If-Match trước khi chuyển cho lớp workspace kiểm tra phiên bản
        String expected=version.length()>=2&&version.startsWith("\"")&&version.endsWith("\"")?version.substring(1,version.length()-1):version;
        return workspace.action(a,id,"reopen",new OvertimeWorkspaceService.Mutation(expected,body.reason(),null));
    }

    /**
     * Chức năng: Xử lý và giải trình trường hợp đơn OT vượt hạn mức cho phép (POST {@code /api/overtime/requests/{id}/overflow-review}).
     * Đầu vào: {@code @AuthenticationPrincipal AuthenticatedAccount a}, {@code @PathVariable long id} và {@code @Valid @RequestBody OverflowReview body}.
     * Xử lý & Kết quả: Gọi {@code service.resolveOverflow(a, id, body.note())}, trả về {@code OvertimeView}.
     */
    @PostMapping("/requests/{id}/overflow-review")
    public OvertimeView reviewOverflow(@AuthenticationPrincipal AuthenticatedAccount a,
            @PathVariable long id, @Valid @RequestBody OverflowReview body) {
        return service.resolveOverflow(a, id, body.note());
    }
}
