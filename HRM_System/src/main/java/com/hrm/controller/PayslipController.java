package com.hrm.controller;

import com.hrm.dto.PayrollEnhancementDTOs.EmployeePayrollWorkDetailDTO;
import com.hrm.dto.PayslipDetailDTO;
import com.hrm.service.PayslipService;
import com.hrm.service.PersonnelScopeService;
import com.hrm.security.AuthenticatedAccount;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Controller REST quản lý tra cứu và hiển thị phiếu lương cho nhân viên và bộ phận nhân sự.
 * Ánh xạ đường dẫn gốc {@code /payslips} và {@code /api/payslips}; {@code @RestController} tự động tuần tự hóa dữ liệu trả về.
 */
@RestController
@RequestMapping({"/payslips", "/api/payslips"})
public class PayslipController {

    private final PayslipService payslipService;
    private final PersonnelScopeService scope;

    /**
     * Khởi tạo controller phiếu lương với service xử lý nghiệp vụ phiếu lương và kiểm soát phạm vi nhân sự.
     */
    public PayslipController(PayslipService payslipService, PersonnelScopeService scope) {
        this.payslipService = payslipService;
        this.scope = scope;
    }

    /**
     * Chức năng: Lấy danh sách phiếu lương cá nhân của người dùng đang đăng nhập ({@code GET /payslips/my-payslips}).
     * Đầu vào: {@code @RequestParam(required = false) employeeId} dùng để đối chiếu nếu client truyền kèm mã nhân viên.
     * Xử lý & Kết quả: Kiểm tra quyền chính chủ và gọi {@code payslipService.getMyPayslips(...)} trả về danh sách {@code PayslipDetailDTO}.
     */
    // P-15: API xem danh sách phiếu lương cá nhân của tôi
    @GetMapping("/my-payslips")
    public ResponseEntity<List<PayslipDetailDTO>> getMyPayslips(@RequestParam(required = false) Long employeeId) {
        var actor = currentActor();
        // Chặn truy cập nếu tài khoản chưa gắn hồ sơ nhân viên hoặc cố xem phiếu lương của người khác
        if (actor.employeeId() == null || (employeeId != null && !Objects.equals(employeeId, actor.employeeId()))) throw denied();
        return ResponseEntity.ok(payslipService.getMyPayslips(actor.employeeId()));
    }

    /**
     * Chức năng: Xem chi tiết một phiếu lương dạng JSON ({@code GET /payslips/{payslipId}}).
     * Đầu vào: {@code @PathVariable payslipId} là ID phiếu lương cần tra cứu.
     * Xử lý & Kết quả: Gọi {@code payslipService.getPayslipDetail(payslipId)}, kiểm tra quyền xem theo nhân viên và trả về {@code PayslipDetailDTO}.
     */
    // P-15: Xem chi tiết 1 phiếu lương dạng JSON
    @GetMapping("/{payslipId}")
    public ResponseEntity<PayslipDetailDTO> getPayslipDetail(@PathVariable Long payslipId) {
        var detail = payslipService.getPayslipDetail(payslipId);
        authorize(detail.getEmployeeId());
        return ResponseEntity.ok(detail);
    }

    /**
     * Chức năng: Xem chi tiết ngày công của một phiếu lương ({@code GET /payslips/{payslipId}/work-details}).
     * Đầu vào: {@code @PathVariable payslipId} là ID phiếu lương cần xem bảng công chi tiết.
     * Xử lý & Kết quả: Xác thực quyền truy cập theo nhân viên rồi gọi {@code payslipService.getPayslipWorkDetails(payslipId)} trả về {@code EmployeePayrollWorkDetailDTO}.
     */
    // P-15: Xem chi tiết 22-23 ngày công (Check-in/Out, Đi trễ/Về sớm, Cắt cơm trưa, Vắng) của phiếu lương
    @GetMapping("/{payslipId}/work-details")
    public ResponseEntity<EmployeePayrollWorkDetailDTO> getPayslipWorkDetails(@PathVariable Long payslipId) {
        var detail = payslipService.getPayslipDetail(payslipId);
        authorize(detail.getEmployeeId());
        return ResponseEntity.ok(payslipService.getPayslipWorkDetails(payslipId));
    }

    /**
     * Chức năng: Trả về bản in HTML của phiếu lương bọc trong JSON cho ứng dụng di động ({@code GET /payslips/{payslipId}/html-json}).
     * Đầu vào: {@code @PathVariable payslipId} là ID phiếu lương.
     * Xử lý & Kết quả: Kiểm tra quyền xem và gọi {@code payslipService.renderPayslipHtml(payslipId)}, trả về {@code Map} chứa ID, số phiếu và nội dung HTML.
     */
    // P-15: Xem bản in HTML gói trong JSON cho ứng dụng Mobile Android
    @GetMapping("/{payslipId}/html-json")
    public ResponseEntity<Map<String, Object>> viewPayslipHtmlJson(@PathVariable Long payslipId) {
        var detail = payslipService.getPayslipDetail(payslipId);
        authorize(detail.getEmployeeId());
        return ResponseEntity.ok(Map.of(
                "payslipId", payslipId,
                "payslipNumber", detail.getPayslipNumber() != null ? detail.getPayslipNumber() : ("PS-" + payslipId),
                "html", payslipService.renderPayslipHtml(payslipId)
        ));
    }

    /**
     * Chức năng: Hiển thị giao diện HTML phiếu lương chuẩn in ấn/lưu PDF ({@code GET /payslips/{payslipId}/html}).
     * Đầu vào: {@code @PathVariable payslipId} là ID phiếu lương cần xuất HTML.
     * Xử lý & Kết quả: Kiểm tra quyền theo nhân viên sở hữu và gọi {@code payslipService.renderPayslipHtml(payslipId)} trả về chuỗi HTML UTF-8.
     */
    // P-15: Xem giao diện phiếu lương HTML chuẩn in ấn / lưu file PDF (Ctrl + P)
    @GetMapping(value = "/{payslipId}/html", produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
    public ResponseEntity<String> viewPayslipHtml(@PathVariable Long payslipId) {
        authorize(payslipService.getPayslipDetail(payslipId).getEmployeeId());
        return ResponseEntity.ok(payslipService.renderPayslipHtml(payslipId));
    }

    /**
     * Chức năng: Hiển thị HTML phiếu lương theo mã chi tiết bảng lương ({@code GET /payslips/payroll-detail/{detailId}/html}).
     * Đầu vào: {@code @PathVariable detailId} là ID dòng chi tiết trong bảng lương.
     * Xử lý & Kết quả: Tra cứu ID phiếu lương đã công bố qua {@code payslipService.publishedPayslipId(detailId)} và chuyển tiếp sang {@code viewPayslipHtml(...)}.
     */
    @GetMapping(value = "/payroll-detail/{detailId}/html", produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
    public ResponseEntity<String> viewPayrollDetailHtml(@PathVariable Long detailId) {
        return viewPayslipHtml(payslipService.publishedPayslipId(detailId));
    }

    /**
     * Chức năng: Lấy thông tin tài khoản đang đăng nhập từ ngữ cảnh bảo mật hiện tại.
     * Xử lý & Kết quả: Gọi {@code PersonnelScopeService.current()}, nếu chưa đăng nhập thì ném {@code AccessDeniedException}.
     */
    private AuthenticatedAccount currentActor() {
        var actor = PersonnelScopeService.current();
        if (actor == null) throw denied();
        return actor;
    }
    /**
     * Chức năng: Kiểm tra phân quyền xem phiếu lương của một nhân viên cụ thể.
     * Đầu vào: {@code employeeId} là ID nhân viên sở hữu phiếu lương.
     * Xử lý & Kết quả: Cho phép chính chủ tự xem; nếu xem cho người khác phải có quyền {@code PAYROLL_VIEW}/{@code PAYROLL_MANAGE} (ADMIN xem toàn bộ, HR kiểm tra phạm vi qua {@code scope.managedEmployee}).
     */
    private void authorize(Long employeeId) {
        var actor = currentActor();
        // Cho phép nhân viên tự xem phiếu lương của chính mình
        if (employeeId != null && Objects.equals(actor.employeeId(), employeeId)) return;
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean payrollAccess = authentication.getAuthorities().stream().anyMatch(a ->
            a.getAuthority().equals("PAYROLL_VIEW") || a.getAuthority().equals("PAYROLL_MANAGE"));
        // Từ chối nếu tài khoản không có quyền xem/quản lý lương hoặc thiếu ID nhân viên
        if (!payrollAccess || employeeId == null) throw denied();
        if ("ADMIN".equals(actor.roleCode())) return;
        // HR chỉ được xem phiếu lương của nhân sự thuộc phạm vi phòng ban/đơn vị mình quản lý
        if ("HR".equals(actor.roleCode())) { scope.managedEmployee(employeeId); return; }
        throw denied();
    }
    /**
     * Chức năng: Khởi tạo ngoại lệ từ chối truy cập phiếu lương dùng chung trong controller.
     * Xử lý & Kết quả: Trả về {@code AccessDeniedException} với thông báo không có quyền xem phiếu lương.
     */
    private AccessDeniedException denied() { return new AccessDeniedException("Không được xem phiếu lương này"); }
    /**
     * Chức năng: Xem trước và in phiếu lương mới nhất theo mã nhân viên ({@code GET /payslips/preview/employee/{employeeId}/html}).
     * Đầu vào: {@code @PathVariable employeeId} là ID nhân viên cần xem trước phiếu lương.
     * Xử lý & Kết quả: Kiểm tra quyền qua {@code authorize(employeeId)}, gọi {@code payslipService.getMyPayslips(employeeId)}; nếu chưa có phiếu lương công bố thì trả về HTML thông báo, ngược lại render HTML của phiếu lương đầu tiên.
     */
    // P-15: Xem trước và in phiếu lương theo ID nhân viên
    @GetMapping(value = "/preview/employee/{employeeId}/html", produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
    public ResponseEntity<String> previewPayslipByEmployee(@PathVariable Long employeeId) {
        authorize(employeeId);
        List<PayslipDetailDTO> myPayslips = payslipService.getMyPayslips(employeeId);
        // Trả về HTML thông báo trạng thái nếu nhân viên chưa có phiếu lương đã chốt và công bố
        if (myPayslips == null || myPayslips.isEmpty()) {
            return ResponseEntity.ok("""
                <div style='font-family:Arial,sans-serif;text-align:center;padding:50px;color:#64748b;'>
                    <h3>Chưa tìm thấy phiếu lương đã công bố của nhân sự này</h3>
                    <p>Phiếu lương chỉ được phát hành sau khi bảng lương của kỳ đã được <b>CHỐT</b> và <b>CÔNG BỐ</b>.</p>
                </div>
            """);
        }
        Long targetPayslipId = myPayslips.get(0).getPayslipId();
        return ResponseEntity.ok(payslipService.renderPayslipHtml(targetPayslipId));
    }
}
