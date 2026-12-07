package com.hrm.service;

import com.hrm.dto.PayrollPeriodDTO;
import com.hrm.dto.PayrollPeriodRequestDTO;
import com.hrm.model.PayrollPeriod;
import com.hrm.repository.PayrollPeriodRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service quản lý danh mục kỳ lương (`@Service`), hỗ trợ xem danh sách, xem chi tiết,
 * tạo mới và cập nhật thông tin kỳ lương (`PayrollPeriod`).
 */
@Service
public class PayrollPeriodService {

    /** Repository thao tác bảng `payroll_periods`. */
    private final PayrollPeriodRepository repository;

    /**
     * Khởi tạo service với `PayrollPeriodRepository`.
     */
    public PayrollPeriodService(PayrollPeriodRepository repository) {
        this.repository = repository;
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách kỳ lương trong hệ thống.
     * Xử lý & Kết quả: Gọi `repository.findAll()`, sắp xếp giảm dần theo `periodStart` (kỳ mới nhất lên đầu)
     * và ánh xạ sang danh sách `PayrollPeriodDTO`.
     */
    public List<PayrollPeriodDTO> getAllPeriods() {
        return repository.findAll().stream()
                .sorted(Comparator.comparing(PayrollPeriod::getPeriodStart, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một kỳ lương theo `id`.
     * Xử lý & Kết quả: Truy vấn `repository.findById(id)`, ném `RuntimeException` nếu không tìm thấy,
     * ngược lại chuyển đổi và trả về `PayrollPeriodDTO`.
     */
    public PayrollPeriodDTO getPeriodById(Long id) {
        PayrollPeriod entity = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy kỳ lương với ID: " + id));
        return toDTO(entity);
    }

    /**
     * Chức năng: Tạo mới một kỳ lương.
     * Đầu vào / Annotation: `PayrollPeriodRequestDTO` chứa mã kỳ, ngày bắt đầu, ngày kết thúc;
     * `@Transactional` đảm bảo kiểm tra hợp lệ và lưu kỳ lương trong cùng giao dịch.
     * Xử lý & Kết quả: Kiểm tra ngày bắt đầu < ngày kết thúc, chuẩn hóa mã (trim + in hoa),
     * kiểm tra trùng mã qua `existsByPeriodCode`, lưu `PayrollPeriod` và trả về `PayrollPeriodDTO`.
     */
    @Transactional
    public PayrollPeriodDTO createPeriod(PayrollPeriodRequestDTO request) {
        // Kiểm tra tính hợp lệ của khoảng ngày kỳ lương
        if (!request.getPeriodStart().isBefore(request.getPeriodEnd())) {
            throw new RuntimeException("Ngày bắt đầu kỳ (" + request.getPeriodStart()
                    + ") phải trước ngày kết thúc (" + request.getPeriodEnd() + ")!");
        }

        String code = request.getPeriodCode().trim().toUpperCase();
        // Ngăn tạo trùng mã kỳ lương đã tồn tại
        if (repository.existsByPeriodCode(code)) {
            throw new RuntimeException("Mã kỳ lương đã tồn tại: " + code);
        }

        PayrollPeriod entity = new PayrollPeriod();
        entity.setPeriodCode(code);
        entity.setPeriodStart(request.getPeriodStart());
        entity.setPeriodEnd(request.getPeriodEnd());
        entity.setCreatedAt(LocalDateTime.now());

        PayrollPeriod saved = repository.save(entity);
        return toDTO(saved);
    }

    /**
     * Chức năng: Cập nhật thông tin một kỳ lương theo `id`.
     * Đầu vào / Annotation: `id` kỳ lương và `PayrollPeriodRequestDTO`; `@Transactional` bảo đảm toàn vẹn giao dịch.
     * Xử lý & Kết quả: Tìm kỳ lương hiện tại, kiểm tra ngày bắt đầu < ngày kết thúc và kiểm tra trùng mã mới
     * (nếu có thay đổi mã), lưu cập nhật và trả về `PayrollPeriodDTO`.
     */
    @Transactional
    public PayrollPeriodDTO updatePeriod(Long id, PayrollPeriodRequestDTO request) {
        PayrollPeriod entity = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy kỳ lương với ID: " + id));

        // Đảm bảo ngày bắt đầu vẫn trước ngày kết thúc sau khi cập nhật
        if (!request.getPeriodStart().isBefore(request.getPeriodEnd())) {
            throw new RuntimeException("Ngày bắt đầu kỳ phải trước ngày kết thúc!");
        }

        String newCode = request.getPeriodCode().trim().toUpperCase();
        // Nếu người dùng đổi mã kỳ lương thì phải kiểm tra mã mới chưa bị trùng
        if (!entity.getPeriodCode().equalsIgnoreCase(newCode) && repository.existsByPeriodCode(newCode)) {
            throw new RuntimeException("Mã kỳ lương mới đã tồn tại: " + newCode);
        }

        entity.setPeriodCode(newCode);
        entity.setPeriodStart(request.getPeriodStart());
        entity.setPeriodEnd(request.getPeriodEnd());
        entity.setUpdatedAt(LocalDateTime.now());

        PayrollPeriod updated = repository.save(entity);
        return toDTO(updated);
    }

    /**
     * Chức năng: Hàm hỗ trợ chuyển đổi entity `PayrollPeriod` sang `PayrollPeriodDTO`.
     */
    private PayrollPeriodDTO toDTO(PayrollPeriod entity) {
        return new PayrollPeriodDTO(
                entity.getPeriodId(),
                entity.getPeriodCode(),
                entity.getPeriodStart(),
                entity.getPeriodEnd()
        );
    }
}
