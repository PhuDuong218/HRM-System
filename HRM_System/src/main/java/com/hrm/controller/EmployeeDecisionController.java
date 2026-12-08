package com.hrm.controller;

import com.hrm.dto.*;
import com.hrm.enums.DecisionApprovalStatus;
import com.hrm.service.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Controller quản lý quyết định nhân sự (khen thưởng, kỷ luật, bồi thường) và quy trình phê duyệt.
 * Đường dẫn API gốc: {@code /employee-decisions}.
 * {@code @RestController} đánh dấu REST API trả JSON; {@code @RequestMapping} đặt đường dẫn gốc;
 * {@code @PreAuthorize("hasAnyRole('ADMIN','HR')")} chỉ cho phép ADMIN và HR thao tác.
 */
@RestController
@RequestMapping("/employee-decisions")
@PreAuthorize("hasAnyRole('ADMIN','HR')")
public class EmployeeDecisionController {
    private final EmployeeDecisionService service;

    /**
     * Khởi tạo controller và tiêm {@link EmployeeDecisionService} xử lý nghiệp vụ quyết định nhân sự.
     */
    public EmployeeDecisionController(EmployeeDecisionService service) {
        this.service = service;
    }

    /**
     * Chức năng: Tạo mới một quyết định khen thưởng/kỷ luật ở trạng thái chờ duyệt (POST /employee-decisions).
     * Đầu vào / Annotation: {@code @Valid @RequestBody} kiểm tra dữ liệu {@link DecisionRequest}; {@code @ResponseStatus(HttpStatus.CREATED)} trả về HTTP 201.
     * Xử lý & Kết quả: Gọi {@code service.create(r)} để cấp số quyết định tự động, lưu trạng thái {@code CHO_DUYET} và ghi audit.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DecisionResponse create(@Valid @RequestBody DecisionRequest r) {
        return service.create(r);
    }

    /**
     * Chức năng: Xem chi tiết một quyết định nhân sự theo ID (GET /employee-decisions/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id} là mã quyết định.
     * Xử lý & Kết quả: Gọi {@code service.get(id)} và trả về {@link DecisionResponse}.
     */
    @GetMapping("/{id}")
    public DecisionResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    /**
     * Chức năng: Lấy danh sách các mức thưởng chuẩn theo chính sách tính lương (GET /employee-decisions/reward-levels).
     * Đầu vào / Annotation: Không có tham số đầu vào.
     * Xử lý & Kết quả: Gọi {@code service.rewardLevels()} và trả về danh sách {@link DecisionPayrollPolicy.RewardLevel}.
     */
    @GetMapping("/reward-levels")
    public java.util.List<DecisionPayrollPolicy.RewardLevel> rewardLevels() {
        return service.rewardLevels();
    }

    /**
     * Chức năng: Liệt kê và lọc danh sách quyết định nhân sự có phân trang (GET /employee-decisions).
     * Đầu vào / Annotation: {@code @RequestParam} tùy chọn {@code employeeId}, {@code status} ({@link DecisionApprovalStatus}), cùng {@code page} (mặc định 0) và {@code size} (mặc định 10).
     * Xử lý & Kết quả: Gọi {@code service.list(employeeId, status, page, size)} có áp dụng phạm vi HR và trả về {@link PageResponse}.
     */
    @GetMapping
    public PageResponse<DecisionResponse> list(@RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) DecisionApprovalStatus status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.list(employeeId, status, page, size);
    }

    /**
     * Chức năng: Cập nhật nội dung quyết định khi đang ở trạng thái chờ duyệt (PUT /employee-decisions/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id} và {@code @Valid @RequestBody} chứa {@link DecisionRequest}.
     * Xử lý & Kết quả: Gọi {@code service.update(id, r)} kiểm tra ràng buộc bất biến nhân viên/số quyết định, lưu thay đổi và ghi audit.
     */
    @PutMapping("/{id}")
    public DecisionResponse update(@PathVariable Long id, @Valid @RequestBody DecisionRequest r) {
        return service.update(id, r);
    }

    /**
     * Chức năng: Thu hồi quyết định thông qua endpoint DELETE cũ mà không xóa lịch sử (DELETE /employee-decisions/{id}).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @RequestParam reason} bắt buộc nêu lý do, {@code @ResponseStatus(HttpStatus.NO_CONTENT)} trả HTTP 204.
     * Xử lý & Kết quả: Gọi {@code service.delete(id, reason)} (ủy quyền sang nghiệp vụ thu hồi {@code withdraw}).
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @RequestParam String reason) {
        service.delete(id, reason);
    }

    /**
     * Chức năng: Thu hồi một quyết định đang chờ duyệt kèm lý do (POST /employee-decisions/{id}/withdraw).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link DecisionActionRequest} chứa lý do thu hồi.
     * Xử lý & Kết quả: Gọi {@code service.withdraw(id, body.reason())} chuyển trạng thái sang {@code DA_THU_HOI} và trả về {@link DecisionResponse}.
     */
    @PostMapping("/{id}/withdraw") public DecisionResponse withdraw(@PathVariable Long id,@Valid @RequestBody DecisionActionRequest body){return service.withdraw(id,body.reason());}
    /**
     * Chức năng: Xem lịch sử thay đổi (audit trail) của một quyết định nhân sự (GET /employee-decisions/{id}/history).
     * Đầu vào / Annotation: {@code @PathVariable id} là mã quyết định.
     * Xử lý & Kết quả: Gọi {@code service.decisionHistory(id)} trả về danh sách lịch sử thao tác.
     */
    @GetMapping("/{id}/history") public Object history(@PathVariable Long id){return service.decisionHistory(id);}
    /**
     * Chức năng: Phê duyệt quyết định nhân sự (POST /employee-decisions/{id}/approve).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link DecisionActionRequest}.
     * Xử lý & Kết quả: Gọi {@code service.approve(id, r)} để duyệt quyết định, ghi audit và trả về {@link DecisionResponse}.
     */
    @PostMapping("/{id}/approve")
    public DecisionResponse approve(@PathVariable Long id, @Valid @RequestBody DecisionActionRequest r) {
        return service.approve(id, r);
    }

    /**
     * Chức năng: Từ chối quyết định nhân sự (POST /employee-decisions/{id}/reject).
     * Đầu vào / Annotation: {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link DecisionActionRequest} kèm lý do từ chối.
     * Xử lý & Kết quả: Gọi {@code service.reject(id, r)} để chuyển trạng thái từ chối, ghi audit và trả về {@link DecisionResponse}.
     */
    @PostMapping("/{id}/reject")
    public DecisionResponse reject(@PathVariable Long id, @Valid @RequestBody DecisionActionRequest r) {
        return service.reject(id, r);
    }
}
