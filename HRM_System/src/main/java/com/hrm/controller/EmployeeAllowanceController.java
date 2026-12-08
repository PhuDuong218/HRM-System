package com.hrm.controller;

import java.util.List;
import com.hrm.dto.*;
import com.hrm.service.EmployeeAllowanceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Controller quản lý phụ cấp gắn với từng nhân viên trong hệ thống HRM.
 * Đường dẫn API gốc: {@code /employees/{employeeId}/allowances}.
 * {@code @RestController} đánh dấu REST API trả JSON; {@code @RequestMapping} định nghĩa URL gốc;
 * {@code @PreAuthorize("hasAnyRole('ADMIN','HR')")} giới hạn quyền truy cập cho vai trò ADMIN hoặc HR.
 */
@RestController
@RequestMapping("/employees/{employeeId}/allowances")
@PreAuthorize("hasAnyRole('ADMIN','HR')")
public class EmployeeAllowanceController {
    private final EmployeeAllowanceService service;

    /**
     * Khởi tạo controller và tiêm {@link EmployeeAllowanceService} xử lý nghiệp vụ phụ cấp.
     */
    public EmployeeAllowanceController(EmployeeAllowanceService service) {
        this.service = service;
    }

    /**
     * Chức năng: Lấy danh sách toàn bộ phụ cấp của một nhân viên (GET /employees/{employeeId}/allowances).
     * Đầu vào / Annotation: {@code @PathVariable employeeId} xác định mã nhân viên cần tra cứu.
     * Xử lý & Kết quả: Gọi {@code service.list(employeeId)} (đồng bộ phụ cấp thâm niên nếu có) và trả về danh sách {@link EmployeeAllowanceResponse}.
     */
    @GetMapping
    public List<EmployeeAllowanceResponse> list(@PathVariable Long employeeId) {
        return service.list(employeeId);
    }

    /**
     * Chức năng: Xem chi tiết một bản ghi phụ cấp của nhân viên (GET /employees/{employeeId}/allowances/{id}).
     * Đầu vào / Annotation: {@code @PathVariable employeeId} và {@code @PathVariable id} xác định nhân viên và bản ghi phụ cấp.
     * Xử lý & Kết quả: Gọi {@code service.get(employeeId, id)} và trả về thông tin chi tiết {@link EmployeeAllowanceResponse}.
     */
    @GetMapping("/{id}")
    public EmployeeAllowanceResponse get(@PathVariable Long employeeId, @PathVariable Long id) {
        return service.get(employeeId, id);
    }

    /**
     * Chức năng: Gán mới một khoản phụ cấp cho nhân viên đang làm việc (POST /employees/{employeeId}/allowances).
     * Đầu vào / Annotation: {@code @PathVariable employeeId}, {@code @Valid @RequestBody} kiểm tra hợp lệ dữ liệu {@link EmployeeAllowanceRequest}, {@code @ResponseStatus(HttpStatus.CREATED)} trả về HTTP 201.
     * Xử lý & Kết quả: Gọi {@code service.create(employeeId, r)} để kiểm tra trùng kỳ hiệu lực, lưu và ghi audit, trả về bản ghi vừa tạo.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeAllowanceResponse create(@PathVariable Long employeeId,
            @Valid @RequestBody EmployeeAllowanceRequest r) {
        return service.create(employeeId, r);
    }

    /**
     * Chức năng: Cập nhật thông tin phụ cấp có hiệu lực ở tương lai của nhân viên (PUT /employees/{employeeId}/allowances/{id}).
     * Đầu vào / Annotation: {@code @PathVariable employeeId}, {@code @PathVariable id}, {@code @Valid @RequestBody} ràng buộc dữ liệu đầu vào {@link EmployeeAllowanceRequest}.
     * Xử lý & Kết quả: Gọi {@code service.updateFuture(employeeId, id, r)} để chỉnh sửa bản ghi chưa phát sinh kỳ lương và trả về {@link EmployeeAllowanceResponse}.
     */
    @PutMapping("/{id}")
    public EmployeeAllowanceResponse update(@PathVariable Long employeeId, @PathVariable Long id,
            @Valid @RequestBody EmployeeAllowanceRequest r) {
        return service.updateFuture(employeeId, id, r);
    }

    /**
     * Chức năng: Xóa khoản phụ cấp chưa có hiệu lực ở tương lai (DELETE /employees/{employeeId}/allowances/{id}).
     * Đầu vào / Annotation: {@code @PathVariable employeeId}, {@code @PathVariable id}, {@code @RequestParam reason} ghi nhận lý do xóa phục vụ audit, {@code @ResponseStatus(HttpStatus.NO_CONTENT)} trả về HTTP 204.
     * Xử lý & Kết quả: Gọi {@code service.deleteFuture(employeeId, id, reason)} để xóa bản ghi tương lai và lưu nhật ký kiểm toán.
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long employeeId, @PathVariable Long id, @RequestParam String reason) {
        service.deleteFuture(employeeId, id, reason);
    }

    /**
     * Chức năng: Thay đổi mức phụ cấp từ một mốc thời gian mới (POST /employees/{employeeId}/allowances/{id}/change-from).
     * Đầu vào / Annotation: {@code @PathVariable employeeId}, {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link AllowanceChangeRequest}, trả về HTTP 201 qua {@code @ResponseStatus}.
     * Xử lý & Kết quả: Gọi {@code service.changeFrom(employeeId, id, r)} để chốt ngày kết thúc mức cũ và tạo bản ghi mức phụ cấp mới.
     */
    @PostMapping("/{id}/change-from")
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeAllowanceResponse change(@PathVariable Long employeeId, @PathVariable Long id,
            @Valid @RequestBody AllowanceChangeRequest r) {
        return service.changeFrom(employeeId, id, r);
    }

    /**
     * Chức năng: Chấm dứt hưởng phụ cấp từ một ngày xác định (POST /employees/{employeeId}/allowances/{id}/end-from).
     * Đầu vào / Annotation: {@code @PathVariable employeeId}, {@code @PathVariable id}, {@code @Valid @RequestBody} nhận {@link AllowanceEndRequest} chứa ngày ngừng hưởng.
     * Xử lý & Kết quả: Gọi {@code service.endFrom(employeeId, id, r)} để cập nhật ngày kết thúc hiệu lực (không hồi tố) và trả về bản ghi đã đóng.
     */
    @PostMapping("/{id}/end-from")
    public EmployeeAllowanceResponse end(@PathVariable Long employeeId, @PathVariable Long id,
            @Valid @RequestBody AllowanceEndRequest r) {
        return service.endFrom(employeeId, id, r);
    }
}