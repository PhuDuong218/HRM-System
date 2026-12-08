package com.hrm.service;

import com.hrm.dto.AdjustmentBatchRequestDTO;
import com.hrm.dto.CreateDraftBatchRequestDTO;
import com.hrm.dto.PayrollBatchDTO;
import com.hrm.enums.BatchStatus;
import com.hrm.exception.BusinessException;
import com.hrm.model.PayrollBatch;
import com.hrm.repository.PayrollBatchRepository;
import com.hrm.repository.PayrollDetailRepository;
import com.hrm.repository.PayrollPeriodRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service quản lý vòng đời các đợt/phiên bản bảng lương ({@code PayrollBatch}): tạo bản nháp, chốt lương, công bố và tạo bản điều chỉnh.
 * Annotation {@code @Service} đăng ký bean nghiệp vụ điều phối giữa các repository bảng lương và {@code PayslipService}.
 */
@Service
public class PayrollBatchService {
    // Tiêm PayrollReadinessGuard để kiểm tra điều kiện sẵn sàng trước khi chốt bảng lương
    @org.springframework.beans.factory.annotation.Autowired
    private PayrollReadinessGuard readiness;

    private final PayrollBatchRepository batchRepository;
    private final PayrollPeriodRepository periodRepository;
    private final PayrollDetailRepository detailRepository;
    private final PayslipService payslipService;

    // Sử dụng account_id = 2L (admin.sample) có sẵn trong CSDL làm người thực hiện mặc định
    private static final Long DEFAULT_ACTOR_ACCOUNT_ID = 2L;

    /**
     * Chức năng: Khởi tạo PayrollBatchService với các repository bảng lương, chi tiết lương, kỳ lương và dịch vụ phát hành phiếu lương.
     * Đầu vào: Các dependency được Spring tiêm qua constructor.
     * Xử lý & Kết quả: Lưu các dependency vào trường final của service.
     */
    public PayrollBatchService(PayrollBatchRepository batchRepository,
                               PayrollPeriodRepository periodRepository,
                               PayrollDetailRepository detailRepository,
                               PayslipService payslipService) {
        this.batchRepository = batchRepository;
        this.periodRepository = periodRepository;
        this.detailRepository = detailRepository;
        this.payslipService = payslipService;
    }

    /**
     * Chức năng: Lấy toàn bộ danh sách các đợt/phiên bản bảng lương trong hệ thống.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Gọi {@code batchRepository.findAll()} và ánh xạ sang danh sách {@code PayrollBatchDTO}.
     */
    public List<PayrollBatchDTO> getAllBatches() {
        return batchRepository.findAll().stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * Chức năng: Lấy danh sách các đợt/phiên bản bảng lương thuộc một kỳ lương cụ thể.
     * Đầu vào: {@code periodId} ID kỳ lương.
     * Xử lý & Kết quả: Gọi {@code batchRepository.findByPeriodId(periodId)} và trả về danh sách {@code PayrollBatchDTO}.
     */
    public List<PayrollBatchDTO> getBatchesByPeriod(Long periodId) {
        return batchRepository.findByPeriodId(periodId).stream()
                .map(this::toDTO)
                .collect(Collectors.toList());
    }

    /**
     * Chức năng: Tạo một đợt bảng lương ở trạng thái NHÁP ({@code NHAP}) cho kỳ lương đã chọn.
     * Đầu vào / Annotation: {@code @Transactional} đảm bảo tạo mới phiên bản bảng lương an toàn; {@code request} chứa {@code periodId}.
     * Xử lý & Kết quả: Kiểm tra kỳ lương tồn tại và chưa có bản nháp đang mở, tăng {@code versionNo} từ bản mới nhất, lưu qua {@code batchRepository} và trả về {@code PayrollBatchDTO}.
     */
    // P-05: Tạo bản nháp bảng lương theo kỳ
    @Transactional
    public PayrollBatchDTO createDraftBatch(CreateDraftBatchRequestDTO request) {
        Long periodId = request.getPeriodId();
        if (!periodRepository.existsById(periodId)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "Kỳ lương với ID " + periodId + " không tồn tại!");
        }

        if (batchRepository.existsByPeriodIdAndStatus(periodId, BatchStatus.NHAP)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Kỳ lương này đã có một bản ghi NHÁP đang xử lý. Vui lòng sử dụng đợt nháp hiện tại!");
        }

        int nextVersion = 1;
        var latestBatchOpt = batchRepository.findFirstByPeriodIdOrderByVersionNoDesc(periodId);
        if (latestBatchOpt.isPresent()) {
            nextVersion = latestBatchOpt.get().getVersionNo() + 1;
        }

        PayrollBatch batch = new PayrollBatch();
        batch.setPeriodId(periodId);
        batch.setVersionNo(nextVersion);
        batch.setStatus(BatchStatus.NHAP);
        batch.setCreatedAt(LocalDateTime.now());

        PayrollBatch saved = batchRepository.save(batch);
        return toDTO(saved);
    }

    /**
     * Chức năng: Chốt bảng lương theo quy trình chuẩn (có kiểm tra điều kiện sẵn sàng của kỳ công/lương).
     * Đầu vào / Annotation: {@code @Transactional}; {@code batchId} ID đợt lương, {@code actorAccountId} ID người chốt.
     * Xử lý & Kết quả: Gọi quá tải {@code lockBatch(batchId, actorAccountId, false)} và trả về {@code PayrollBatchDTO}.
     */
    // P-12: Chốt bảng lương (Khóa cứng dữ liệu theo đúng CK_batches_lock)
    @Transactional
    public PayrollBatchDTO lockBatch(Long batchId, Long actorAccountId) {
        return lockBatch(batchId, actorAccountId, false);
    }

    /**
     * Chức năng: Chốt cứng bảng lương đang ở trạng thái NHÁP sang {@code DA_CHOT} kèm thông tin người khóa và thời điểm khóa.
     * Đầu vào / Annotation: {@code @Transactional}; {@code forceDemo} cho phép bỏ qua kiểm tra {@code readiness} khi chạy demo.
     * Xử lý & Kết quả: Khóa bản ghi qua {@code findForUpdate}, kiểm tra trạng thái {@code NHAP}, đã có chi tiết lương và đạt điều kiện sẵn sàng rồi lưu qua {@code batchRepository}.
     */
    @Transactional
    public PayrollBatchDTO lockBatch(Long batchId, Long actorAccountId, boolean forceDemo) {
        PayrollBatch batch = batchRepository.findForUpdate(batchId)
                .or(() -> batchRepository.findById(batchId))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy bảng lương ID: " + batchId));

        // Chỉ bảng lương ở trạng thái NHAP và đã được tính chi tiết mới được phép chốt
        if (batch.getStatus() != BatchStatus.NHAP) {
            throw new BusinessException(HttpStatus.CONFLICT, "Chỉ có bảng lương ở trạng thái NHÁP mới được phép Chốt!");
        }

        if (detailRepository.findByBatchId(batchId).isEmpty()) {
            throw new BusinessException(HttpStatus.CONFLICT, "Bảng lương chưa được chạy tính toán dữ liệu, không thể chốt! Vui lòng bấm 'Tính tự động' trước.");
        }

        // Kiểm tra chốt công, OT và các ràng buộc sẵn sàng tính lương trước khi khóa cứng
        if (!forceDemo && readiness != null) {
            readiness.requireReady(batch.getPeriodId());
        }

        Long actor = actorAccountId != null ? actorAccountId : DEFAULT_ACTOR_ACCOUNT_ID;

        // Trạng thái chuẩn trong DB là DA_CHOT, locked_by và locked_at bắt buộc NOT NULL
        batch.setStatus(BatchStatus.DA_CHOT);
        batch.setLockedBy(actor);
        batch.setLockedAt(LocalDateTime.now());
        batch.setUpdatedAt(LocalDateTime.now());

        PayrollBatch saved = batchRepository.save(batch);
        return toDTO(saved);
    }

    /**
     * Chức năng: Công bố bảng lương đã chốt và tự động phát hành phiếu lương cho toàn bộ nhân viên trong đợt.
     * Đầu vào / Annotation: {@code @Transactional} bảo đảm cập nhật trạng thái công bố và sinh phiếu lương đồng bộ.
     * Xử lý & Kết quả: Khóa bản ghi qua {@code findForUpdate}, kiểm tra trạng thái {@code DA_CHOT}, đảm bảo {@code publishedAt >= lockedAt}, lưu bảng lương và gọi {@code payslipService.generatePayslipsForBatch}.
     */
    // P-12 & P-14: Công bố bảng lương và tự động phát hành phiếu lương (theo đúng CK_batches_publication)
    @Transactional
    public PayrollBatchDTO publishBatch(Long batchId, Long actorAccountId) {
        PayrollBatch batch = batchRepository.findForUpdate(batchId)
                .or(() -> batchRepository.findById(batchId))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy bảng lương ID: " + batchId));

        if (batch.getStatus() != BatchStatus.DA_CHOT) {
            throw new BusinessException(HttpStatus.CONFLICT, "Bảng lương phải ở trạng thái ĐÃ CHỐT trước khi Công bố!");
        }

        // Nếu bảng lương đã công bố trước đó thì trả về ngay (idempotent)
        if (batch.getPublishedAt() != null) {
            return toDTO(batch);
        }

        Long actor = actorAccountId != null ? actorAccountId : DEFAULT_ACTOR_ACCOUNT_ID;
        LocalDateTime now = LocalDateTime.now();
        // Đảm bảo mốc published_at không nhỏ hơn locked_at để thỏa ràng buộc CHECK trong DB
        if (batch.getLockedAt() != null && now.isBefore(batch.getLockedAt())) {
            now = batch.getLockedAt().plusSeconds(1);
        }

        // Theo DB constraint: Khi công bố, status vẫn giữ DA_CHOT, cập nhật published_by và published_at
        batch.setPublishedBy(actor);
        batch.setPublishedAt(now);
        batch.setUpdatedAt(now);

        PayrollBatch saved = batchRepository.save(batch);

        // P-14: Tự động kích hoạt phát hành phiếu lương cho nhân viên
        payslipService.generatePayslipsForBatch(batchId);

        return toDTO(saved);
    }

    /**
     * Chức năng: Tạo phiên bản bảng lương điều chỉnh (nháp mới) liên kết tới bảng lương đã chốt trước đó.
     * Đầu vào / Annotation: {@code @Transactional}; {@code batchId} ID bảng lương gốc đã chốt, {@code request} chứa lý do điều chỉnh.
     * Xử lý & Kết quả: Khóa bảng lương gốc, kiểm tra trạng thái {@code DA_CHOT} và kỳ lương chưa có bản nháp mở, tăng số phiên bản, lưu bản nháp mới gắn {@code previousBatchId} và trả về {@code PayrollBatchDTO}.
     */
    // P-13: Tạo phiên bản điều chỉnh có lý do, liên kết batch cũ
    @Transactional
    public PayrollBatchDTO createAdjustmentBatch(Long batchId, AdjustmentBatchRequestDTO request) {
        PayrollBatch oldBatch = batchRepository.findForUpdate(batchId)
                .or(() -> batchRepository.findById(batchId))
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "Không tìm thấy bảng lương gốc ID: " + batchId));

        if (oldBatch.getStatus() != BatchStatus.DA_CHOT) {
            throw new BusinessException(HttpStatus.CONFLICT, "Chỉ có thể tạo bản điều chỉnh từ bảng lương đã chốt (DA_CHOT)!");
        }

        Long periodId = oldBatch.getPeriodId();
        if (batchRepository.existsByPeriodIdAndStatus(periodId, BatchStatus.NHAP)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Kỳ lương này đang có một bản nháp đang xử lý. Vui lòng chuyển sang phiên bản nháp hiện có hoặc hoàn thành bản nháp đó trước!");
        }

        int nextVersion = oldBatch.getVersionNo() + 1;
        var maxVersionBatch = batchRepository.findFirstByPeriodIdOrderByVersionNoDesc(periodId);
        if (maxVersionBatch.isPresent() && maxVersionBatch.get().getVersionNo() >= nextVersion) {
            nextVersion = maxVersionBatch.get().getVersionNo() + 1;
        }

        PayrollBatch adjustmentBatch = new PayrollBatch();
        adjustmentBatch.setPeriodId(periodId);
        adjustmentBatch.setVersionNo(nextVersion);
        adjustmentBatch.setPreviousBatchId(oldBatch.getBatchId());
        adjustmentBatch.setAdjustmentReason(request.getAdjustmentReason().trim());
        adjustmentBatch.setStatus(BatchStatus.NHAP);
        adjustmentBatch.setCreatedAt(LocalDateTime.now());

        PayrollBatch saved = batchRepository.save(adjustmentBatch);
        return toDTO(saved);
    }

    /**
     * Chức năng: Chuyển đổi thực thể {@code PayrollBatch} sang DTO trả về cho tầng controller/API.
     * Đầu vào: {@code entity} thực thể bảng lương.
     * Xử lý & Kết quả: Khởi tạo và trả về {@code PayrollBatchDTO} với đầy đủ thông tin phiên bản, trạng thái, khóa và công bố.
     */
    private PayrollBatchDTO toDTO(PayrollBatch entity) {
        return new PayrollBatchDTO(
                entity.getBatchId(),
                entity.getPeriodId(),
                entity.getVersionNo(),
                entity.getPreviousBatchId(),
                entity.getStatus(),
                entity.getAdjustmentReason(),
                entity.getLockedBy(),
                entity.getLockedAt(),
                entity.getPublishedBy(),
                entity.getPublishedAt()
        );
    }
}
