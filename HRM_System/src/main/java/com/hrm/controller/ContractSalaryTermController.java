package com.hrm.controller;

import java.time.LocalDate;
import java.util.List;
import com.hrm.dto.*;
import com.hrm.service.ContractSalaryTermService;
import com.hrm.service.SalaryRateService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Controller quản lý các điều khoản mức lương gắn với hợp đồng lao động.
 * Cung cấp các API xem, tạo, chỉnh sửa/xóa điều khoản tương lai, thay đổi mức lương và tra cứu lịch sử đơn giá lương.
 * {@code @RestController}: đánh dấu lớp xử lý REST API và trả về JSON;
 * {@code @PreAuthorize}: giới hạn toàn bộ endpoint cho vai trò ADMIN hoặc HR.
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN','HR')")
public class ContractSalaryTermController {
    private final ContractSalaryTermService terms;
    private final SalaryRateService rates;

    /** Khởi tạo controller với service điều khoản lương hợp đồng và service tra cứu mức lương. */
    public ContractSalaryTermController(ContractSalaryTermService terms,SalaryRateService rates) {
        this.terms=terms; this.rates=rates;
    }

    /**
     * Chức năng: Lấy danh sách các điều khoản lương của một hợp đồng (GET /contracts/{contractId}/salary-terms).
     * Đầu vào: {@code @PathVariable} contractId là mã hợp đồng cần tra cứu.
     * Xử lý & Kết quả: Gọi {@code ContractSalaryTermService.list} và trả về danh sách {@code SalaryTermResponse}.
     */
    @GetMapping("/contracts/{contractId}/salary-terms")
    public List<SalaryTermResponse> list(@PathVariable Long contractId) { return terms.list(contractId); }

    /**
     * Chức năng: Xem chi tiết một điều khoản lương thuộc hợp đồng (GET /contracts/{contractId}/salary-terms/{id}).
     * Đầu vào: {@code @PathVariable} contractId (mã hợp đồng) và id (mã điều khoản lương).
     * Xử lý & Kết quả: Gọi {@code ContractSalaryTermService.get} và trả về thông tin {@code SalaryTermResponse}.
     */
    @GetMapping("/contracts/{contractId}/salary-terms/{id}")
    public SalaryTermResponse get(@PathVariable Long contractId,@PathVariable Long id) { return terms.get(contractId,id); }

    /**
     * Chức năng: Tạo mới điều khoản lương cho hợp đồng (POST /contracts/{contractId}/salary-terms, mã 201 Created).
     * Đầu vào: {@code @PathVariable} contractId; {@code @Valid @RequestBody} dữ liệu điều khoản lương cần kiểm tra hợp lệ.
     * Xử lý & Kết quả: Gọi {@code ContractSalaryTermService.create} và trả về {@code SalaryTermResponse} vừa tạo.
     */
    @PostMapping("/contracts/{contractId}/salary-terms")
    @ResponseStatus(HttpStatus.CREATED)
    public SalaryTermResponse create(@PathVariable Long contractId,@Valid @RequestBody SalaryTermRequest r) {
        return terms.create(contractId,r);
    }

    /**
     * Chức năng: Cập nhật điều khoản lương có hiệu lực trong tương lai (PUT /contracts/{contractId}/salary-terms/{id}).
     * Đầu vào: {@code @PathVariable} contractId, id; {@code @Valid @RequestBody} thông tin điều khoản mới.
     * Xử lý & Kết quả: Gọi {@code ContractSalaryTermService.updateFuture} và trả về {@code SalaryTermResponse} đã cập nhật.
     */
    @PutMapping("/contracts/{contractId}/salary-terms/{id}")
    public SalaryTermResponse update(@PathVariable Long contractId,@PathVariable Long id,
            @Valid @RequestBody SalaryTermRequest r) { return terms.updateFuture(contractId,id,r); }

    /**
     * Chức năng: Xóa điều khoản lương tương lai của hợp đồng (DELETE /contracts/{contractId}/salary-terms/{id}, mã 204 No Content).
     * Đầu vào: {@code @PathVariable} contractId, id; {@code @RequestParam @NotBlank @Size(max=500)} lý do xóa bắt buộc.
     * Xử lý & Kết quả: Gọi {@code ContractSalaryTermService.deleteFuture} để xóa và lưu lý do, không trả về nội dung.
     */
    @DeleteMapping("/contracts/{contractId}/salary-terms/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long contractId,@PathVariable Long id,
            @RequestParam @NotBlank @Size(max=500) String reason) { terms.deleteFuture(contractId,id,reason); }

    /**
     * Chức năng: Điều chỉnh thay đổi mức lương từ một điều khoản hiện có (POST /contracts/{contractId}/salary-terms/{id}/change-rate, mã 201 Created).
     * Đầu vào: {@code @PathVariable} contractId, id; {@code @Valid @RequestBody} thông tin mức lương và ngày hiệu lực mới.
     * Xử lý & Kết quả: Gọi {@code ContractSalaryTermService.changeRate} để đóng mốc cũ/tạo mốc mới và trả về {@code SalaryTermResponse}.
     */
    @PostMapping("/contracts/{contractId}/salary-terms/{id}/change-rate")
    @ResponseStatus(HttpStatus.CREATED)
    public SalaryTermResponse change(@PathVariable Long contractId,@PathVariable Long id,
            @Valid @RequestBody SalaryTermChangeRequest r) { return terms.changeRate(contractId,id,r); }

    /**
     * Chức năng: Tra cứu các phân đoạn mức lương của nhân viên trong khoảng thời gian (GET /employees/{employeeId}/salary-rates).
     * Đầu vào: {@code @PathVariable} employeeId; {@code @RequestParam} from, to định dạng ngày ISO.
     * Xử lý & Kết quả: Gọi {@code SalaryRateService.getRatesForPeriod} và trả về danh sách {@code SalaryRateSegment}.
     */
    @GetMapping("/employees/{employeeId}/salary-rates")
    public List<SalaryRateSegment> period(@PathVariable Long employeeId,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to) {
        return rates.getRatesForPeriod(employeeId,from,to);
    }
}