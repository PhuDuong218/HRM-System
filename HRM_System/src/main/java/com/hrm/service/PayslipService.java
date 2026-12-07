package com.hrm.service;

import com.hrm.dto.PayrollDetailViewDTO;
import com.hrm.dto.PayrollEnhancementDTOs.EmployeePayrollWorkDetailDTO;
import com.hrm.dto.PayslipDTO;
import com.hrm.dto.PayslipDetailDTO;
import com.hrm.enums.BatchStatus;
import com.hrm.model.PayrollBatch;
import com.hrm.model.PayrollDetail;
import com.hrm.model.PayrollLine;
import com.hrm.model.PayrollPeriod;
import com.hrm.model.Payslip;
import com.hrm.repository.PayrollBatchRepository;
import com.hrm.repository.PayrollDetailRepository;
import com.hrm.repository.PayrollLineRepository;
import com.hrm.repository.PayrollPeriodRepository;
import com.hrm.repository.PayslipRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Service quản lý nghiệp vụ phiếu lương (Payslip): phát hành tự động khi công bố bảng lương,
 * tra cứu phiếu lương cá nhân, xem chi tiết công và kết xuất bản in HTML/PDF.
 * {@code @Service}: đánh dấu bean tầng nghiệp vụ được Spring quản lý.
 */
@Service
public class PayslipService {

    private final PayslipRepository payslipRepository;
    private final PayrollBatchRepository batchRepository;
    private final PayrollDetailRepository detailRepository;
    private final PayrollLineRepository lineRepository;
    private final PayrollPeriodRepository periodRepository;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Autowired(required = false)
    @Lazy
    private PayrollExecutionService payrollExecutionService;

    @Autowired(required = false)
    private NotificationPublisher notificationPublisher;

    /** Khởi tạo service với các repository quản lý phiếu lương, kỳ lương, bảng lương và {@link org.springframework.jdbc.core.JdbcTemplate}. */
    public PayslipService(PayslipRepository payslipRepository,
                          PayrollBatchRepository batchRepository,
                          PayrollDetailRepository detailRepository,
                          PayrollLineRepository lineRepository,
                          PayrollPeriodRepository periodRepository,
                          org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.payslipRepository = payslipRepository;
        this.batchRepository = batchRepository;
        this.detailRepository = detailRepository;
        this.lineRepository = lineRepository;
        this.periodRepository = periodRepository;
        this.jdbc = jdbc;
    }

    /**
     * P-14: Tự động phát hành phiếu lương khi bảng lương được công bố (publishedAt != null)
     * Chức năng: Sinh phiếu lương cho toàn bộ nhân viên thuộc đợt bảng lương đã chốt và công bố, đồng thời gửi thông báo.
     * Đầu vào / Annotation: {@code batchId} là ID đợt bảng lương; {@code @Transactional} đảm bảo toàn bộ phiếu được lưu đồng bộ.
     * Xử lý & Kết quả: Kiểm tra trạng thái đã chốt và công bố của batch, tạo bản ghi {@link Payslip} nếu chưa có và trả về danh sách {@link PayslipDTO} mới phát hành.
     */
    @Transactional
    public List<PayslipDTO> generatePayslipsForBatch(Long batchId) {
        PayrollBatch batch = batchRepository.findById(batchId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bảng lương ID: " + batchId));

        // Chỉ cho phép phát hành phiếu lương khi bảng lương đã chốt (DA_CHOT) và đã có thời điểm công bố
        if (batch.getStatus() != BatchStatus.DA_CHOT || batch.getPublishedAt() == null) {
            throw new RuntimeException("Chỉ được phát hành phiếu lương khi bảng lương đã chốt và công bố!");
        }

        PayrollPeriod period = periodRepository.findById(batch.getPeriodId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy kỳ lương ID: " + batch.getPeriodId()));

        if (payrollExecutionService != null) {
            payrollExecutionService.upgradeLegacyBatchIfNeeded(batchId);
        }

        List<PayrollDetail> details = detailRepository.findByBatchId(batchId);
        List<PayslipDTO> result = new ArrayList<>();

        for (PayrollDetail d : details) {
            Payslip saved = payslipRepository.findByPayrollDetailId(d.getPayrollDetailId()).orElse(null);
            // Tạo phiếu lương mới theo quy tắc mã PS-<Kỳ>-NV<ID>-V<Version> nếu nhân viên chưa có phiếu cho đợt này
            if (saved == null) {
                String cleanPeriodCode = period.getPeriodCode().replace("-", "");
                String payslipNo = "PS-" + cleanPeriodCode + "-NV" + d.getEmployeeId() + "-V" + batch.getVersionNo();

                Payslip payslip = new Payslip();
                payslip.setPayrollDetailId(d.getPayrollDetailId());
                payslip.setPayslipNumber(payslipNo);
                payslip.setIssuedAt(LocalDateTime.now());
                payslip.setCreatedAt(LocalDateTime.now());

                saved = payslipRepository.save(payslip);
                result.add(new PayslipDTO(saved.getPayslipId(), saved.getPayrollDetailId(), saved.getPayslipNumber(), saved.getIssuedAt(), saved.getFileReference()));
            }
            notifyEmployeePayslipPublished(d.getEmployeeId(), saved.getPayslipId(), saved.getPayslipNumber(), period.getPeriodCode(), batch.getVersionNo());
        }

        return result;
    }

    /**
     * Chức năng: Gửi thông báo đến tài khoản đang hoạt động của nhân viên khi phiếu lương được công bố.
     * Đầu vào: {@code employeeId}, {@code payslipId}, {@code payslipNumber}, mã kỳ {@code periodCode} và số phiên bản {@code versionNo}.
     * Xử lý & Kết quả: Truy vấn danh sách {@code account_id} đang active rồi đẩy thông báo qua {@link NotificationPublisher}; bỏ qua nếu thiếu cấu hình thông báo.
     */
    private void notifyEmployeePayslipPublished(Long employeeId, Long payslipId, String payslipNumber, String periodCode, int versionNo) {
        if (jdbc == null || notificationPublisher == null || employeeId == null || payslipId == null) {
            return;
        }
        try {
            // Tìm các tài khoản đang hoạt động gắn với nhân viên để gửi thông báo
            List<Long> accountIds = jdbc.queryForList(
                    "SELECT account_id FROM dbo.accounts WHERE employee_id = ? AND is_active = 1",
                    Long.class, employeeId);
            if (!accountIds.isEmpty()) {
                String title = "Phiếu lương kỳ " + periodCode + " đã được công bố";
                String message = "Phiếu lương " + payslipNumber + " (Đợt v" + versionNo + ") của bạn đã được công bố. Bấm để xem chi tiết thu nhập, các khoản khấu trừ và thực lĩnh.";
                notificationPublisher.enqueue("payslip-published-" + payslipId, null, "PAYSLIP_PUBLISHED", title, message, "payslips", payslipId, Set.copyOf(accountIds));
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * P-15: Lấy danh sách phiếu lương cá nhân của một nhân viên (Chỉ lấy các phiếu từ batch đã công bố)
     * Chức năng: Tra cứu toàn bộ phiếu lương đã công bố thuộc về nhân viên.
     * Đầu vào: {@code employeeId} của nhân viên cần xem phiếu lương.
     * Xử lý & Kết quả: Lọc các đợt lương {@code DA_CHOT} có {@code publishedAt != null}, ghép với {@link PayrollDetail} và trả về danh sách {@link PayslipDetailDTO}.
     */
    public List<PayslipDetailDTO> getMyPayslips(Long employeeId) {
        if (payrollExecutionService != null) {
            payrollExecutionService.upgradeAllLegacyBatchesIfNeeded();
        }
        List<PayrollBatch> publishedBatches = batchRepository.findAll().stream()
                .filter(b -> b.getStatus() == BatchStatus.DA_CHOT && b.getPublishedAt() != null)
                .toList();

        List<PayslipDetailDTO> list = new ArrayList<>();
        for (PayrollBatch b : publishedBatches) {
            var detailOpt = detailRepository.findByBatchIdAndEmployeeId(b.getBatchId(), employeeId);
            if (detailOpt.isPresent()) {
                PayrollDetail d = detailOpt.get();
                var payslipOpt = payslipRepository.findByPayrollDetailId(d.getPayrollDetailId());
                if (payslipOpt.isPresent()) {
                    list.add(buildPayslipDetail(payslipOpt.get(), d, b));
                }
            }
        }
        return list;
    }

    /**
     * Chức năng: Lấy ID phiếu lương đã phát hành ứng với một bản ghi chi tiết lương.
     * Đầu vào: {@code payrollDetailId} của bản ghi chi tiết lương.
     * Xử lý & Kết quả: Truy vấn {@link PayslipRepository}; ném lỗi HTTP 404 nếu chưa có phiếu lương nào được phát hành.
     */
    public Long publishedPayslipId(Long payrollDetailId) {
        return payslipRepository.findByPayrollDetailId(payrollDetailId)
            .map(Payslip::getPayslipId)
            .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "Chưa có phiếu lương đã phát hành cho bản ghi này."));
    }

    /**
     * Chức năng: Lấy thông tin chi tiết một phiếu lương theo ID (bao gồm các khoản thu nhập, khấu trừ và metadata nhân sự).
     * Đầu vào: {@code payslipId} của phiếu lương cần xem.
     * Xử lý & Kết quả: Kiểm tra phiếu lương thuộc đợt đã chốt và công bố, nâng cấp dữ liệu cũ nếu cần rồi dựng {@link PayslipDetailDTO}.
     */
    public PayslipDetailDTO getPayslipDetail(Long payslipId) {
        Payslip payslip = payslipRepository.findById(payslipId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phiếu lương ID: " + payslipId));

        PayrollDetail detail = detailRepository.findById(payslip.getPayrollDetailId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy chi tiết lương gắn với phiếu!"));

        PayrollBatch batch = batchRepository.findById(detail.getBatchId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đợt bảng lương!"));

        // Chặn truy cập nếu đợt bảng lương chưa chốt hoặc chưa được công bố công khai
        if (batch.getStatus() != BatchStatus.DA_CHOT || batch.getPublishedAt() != null == false) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "Phiếu lương chưa được công bố.");
        }
        if (payrollExecutionService != null) {
            payrollExecutionService.upgradeLegacyBatchIfNeeded(batch.getBatchId());
        }
        return buildPayslipDetail(payslip, detail, batch);
    }

    /**
     * Chức năng: Lấy bảng kê chi tiết ngày công, tăng ca và nghỉ phép gắn với phiếu lương.
     * Đầu vào: {@code payslipId} của phiếu lương.
     * Xử lý & Kết quả: Xác nhận phiếu đã công bố và gọi {@link PayrollExecutionService#getEmployeeWorkDetails} trả về {@link EmployeePayrollWorkDetailDTO}.
     */
    public EmployeePayrollWorkDetailDTO getPayslipWorkDetails(Long payslipId) {
        Payslip payslip = payslipRepository.findById(payslipId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phiếu lương ID: " + payslipId));
        PayrollDetail detail = detailRepository.findById(payslip.getPayrollDetailId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy chi tiết lương gắn với phiếu!"));
        PayrollBatch batch = batchRepository.findById(detail.getBatchId())
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đợt bảng lương!"));
        // Đảm bảo phiếu lương đã công bố và service chi tiết ngày công đang khả dụng trước khi truy vấn
        if (batch.getStatus() != BatchStatus.DA_CHOT || batch.getPublishedAt() == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Phiếu lương chưa được công bố.");
        }
        if (payrollExecutionService == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Dịch vụ chi tiết ngày công chưa sẵn sàng.");
        }
        return payrollExecutionService.getEmployeeWorkDetails(batch.getBatchId(), detail.getEmployeeId());
    }

    /**
     * Chức năng: Kết xuất nội dung phiếu lương thành tài liệu HTML hoàn chỉnh hỗ trợ xem trực tiếp và in/xuất PDF.
     * Đầu vào: {@code payslipId} của phiếu lương cần in.
     * Xử lý & Kết quả: Lấy dữ liệu qua {@link #getPayslipDetail(Long)}, escape HTML chống XSS và trả về chuỗi HTML.
     */
    public String renderPayslipHtml(Long payslipId) {
        PayslipDetailDTO p = getPayslipDetail(payslipId);
        java.text.DecimalFormat fmt = new java.text.DecimalFormat("#,##0");

        String empCode = escHtml((p.getEmployeeCode() != null && !p.getEmployeeCode().isBlank()) ? p.getEmployeeCode() : ("NV-" + p.getEmployeeId()));
        String empName = escHtml((p.getEmployeeName() != null && !p.getEmployeeName().isBlank()) ? p.getEmployeeName() : ("Nhân viên #" + p.getEmployeeId()));
        String deptName = escHtml((p.getDepartmentName() != null && !p.getDepartmentName().isBlank()) ? p.getDepartmentName() : "—");
        String posName = escHtml((p.getPositionName() != null && !p.getPositionName().isBlank()) ? p.getPositionName() : "Nhân viên");
        String payslipNumber = escHtml(p.getPayslipNumber());
        String periodCode = escHtml(p.getPeriodCode());

        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html><head><meta charset='UTF-8'><title>Phiếu lương - ").append(payslipNumber).append("</title>");
        sb.append("<style>");
        sb.append("body { font-family: 'Segoe UI', Arial, sans-serif; margin: 36px auto; max-width: 840px; color: #1e293b; background: #fff; }");
        sb.append(".header { text-align: center; border-bottom: 2px solid #004581; padding-bottom: 14px; margin-bottom: 20px; }");
        sb.append(".header h2 { margin: 0 0 6px 0; color: #004581; font-size: 22px; letter-spacing: 0.5px; }");
        sb.append(".header p { margin: 0; color: #64748b; font-size: 13px; }");
        sb.append(".info-card { display: flex; justify-content: space-between; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 14px 18px; margin-bottom: 20px; font-size: 14px; }");
        sb.append(".info-card div { line-height: 1.7; }");
        sb.append("table { width: 100%; border-collapse: collapse; margin-top: 10px; font-size: 13px; }");
        sb.append("th, td { border: 1px solid #cbd5e1; padding: 10px 12px; }");
        sb.append("th { background-color: #f1f5f9; color: #004581; font-weight: 700; text-align: left; }");
        sb.append(".text-center { text-align: center; }");
        sb.append(".text-right { text-align: right; }");
        sb.append(".money-col { text-align: right; font-variant-numeric: tabular-nums; font-family: 'Consolas', 'Courier New', monospace; font-size: 13.5px; font-weight: 600; }");
        sb.append(".total-row { font-weight: bold; background-color: #f8fafc; }");
        sb.append(".net-salary { font-size: 16px; color: #004581; background-color: #eff6ff; font-weight: 750; }");
        sb.append(".btn-print { padding: 9px 18px; background-color: #004581; color: white; border: none; border-radius: 6px; cursor: pointer; font-weight: 600; font-size: 13px; }");
        sb.append(".footer-sign { display: flex; justify-content: space-between; margin-top: 45px; text-align: center; font-size: 13px; }");
        sb.append(".footer-sign div { width: 220px; }");
        sb.append("@media print { .no-print { display: none; } body { margin: 0; } }");
        sb.append("</style></head><body>");

        sb.append("<div class='no-print' style='margin-bottom: 20px; display: flex; justify-content: flex-end;'>");
        sb.append("<button class='btn-print' onclick='window.print()'>🖨 In phiếu lương / Lưu PDF</button>");
        sb.append("</div>");

        sb.append("<div class='header'>");
        sb.append("<h2>TRUNG TÂM GIÁO DỤC - PHIẾU THANH TOÁN TIỀN LƯƠNG</h2>");
        sb.append("<p>Mã số phiếu: <strong>").append(payslipNumber).append("</strong> | Ngày phát hành: ").append(escHtml(String.valueOf(p.getIssuedAt()))).append("</p>");
        sb.append("</div>");

        sb.append("<div class='info-card'>");
        sb.append("<div>Họ và tên nhân viên: <strong>").append(empName).append("</strong> (Mã NV: <strong>").append(empCode).append("</strong>)<br>")
          .append("Phòng ban: <strong>").append(deptName).append("</strong> · Chức vụ: <strong>").append(posName).append("</strong></div>");
        sb.append("<div style='text-align: right;'>Kỳ làm việc: <strong>").append(periodCode).append("</strong> (Đợt V").append(p.getVersionNo()).append(")<br>")
          .append("Trạng thái: <strong style='color:#16a34a;'>Đã chốt & Công bố</strong></div>");
        sb.append("</div>");

        sb.append("<table>");
        sb.append("<thead><tr><th class='text-center' style='width: 45px;'>STT</th><th>Khoản mục thanh toán</th><th style='width: 120px;'>Phân loại</th><th class='text-right' style='width: 150px;'>Số tiền (VNĐ)</th><th>Diễn giải & Lý do chi tiết</th></tr></thead><tbody>");

        // Duyệt từng dòng khoản mục thu nhập/khấu trừ để dựng bảng chi tiết trên phiếu lương HTML
        int stt = 1;
        for (var line : p.getLines()) {
            boolean isAdd = "ADD".equalsIgnoreCase(line.getDirection());
            sb.append("<tr>");
            sb.append("<td class='text-center'>").append(stt++).append("</td>");
            sb.append("<td style='font-weight:600;'>").append(escHtml(line.getName())).append("</td>");
            sb.append("<td>").append(isAdd ? "<span style='color:#16a34a;'>+ Thu nhập</span>" : "<span style='color:#dc2626;'>- Khấu trừ</span>").append("</td>");
            sb.append("<td class='money-col' style='color:").append(isAdd ? "#0f766e" : "#b91c1c").append(";'>")
              .append(isAdd ? "+" : "-").append(fmt.format(line.getAmount())).append(" đ</td>");
            String explanation = line.getExplanation() != null ? escHtml(line.getExplanation()) : "—";
            String shareText = line.getDeductionShareText() == null ? "" : " · " + escHtml(line.getDeductionShareText());
            sb.append("<td style='color:#475569; font-size:12px;'>").append(explanation).append(shareText).append("</td>");
            sb.append("</tr>");
        }

        sb.append("<tr class='total-row'><td colspan='3' class='text-right'>Tổng thu nhập (Gross):</td><td class='money-col' style='color:#16a34a;'>").append(fmt.format(p.getTotalGross())).append(" đ</td><td></td></tr>");
        sb.append("<tr class='total-row'><td colspan='3' class='text-right'>Tổng khấu trừ (BHXH, BHYT, BHTN, Thuế TNCN & Phạt):</td><td class='money-col' style='color:#dc2626;'>-").append(fmt.format(p.getTotalDeduction())).append(" đ</td><td></td></tr>");
        sb.append("<tr class='total-row net-salary'><td colspan='3' class='text-right' style='font-size:14.5px;'>THỰC LĨNH CHUYỂN KHOẢN (NET):</td><td class='money-col' style='font-size:16px; color:#004581;'>").append(fmt.format(p.getNetSalary())).append(" đ</td><td></td></tr>");

        sb.append("</tbody></table>");

        sb.append("<div class='footer-sign'>");
        sb.append("<div><strong>Người nhận tiền</strong><br><span style='color:#94a3b8; font-size:11px;'>(").append(empName).append(")</span></div>");
        sb.append("<div><strong>Kế toán tiền lương</strong><br><span style='color:#94a3b8; font-size:11px;'>(Xác nhận lập biểu)</span></div>");
        sb.append("</div>");

        sb.append("</body></html>");

        return sb.toString();
    }

    /**
     * Chức năng: Escape các ký tự đặc biệt HTML nhằm đảm bảo an toàn khi chèn dữ liệu vào mẫu HTML.
     * Đầu vào: {@code value} chuỗi cần làm sạch.
     * Kết quả: Chuỗi an toàn HTML (trả về chuỗi rỗng nếu đầu vào null).
     */
    private String escHtml(String value) {
        return value == null ? "" : org.springframework.web.util.HtmlUtils.htmlEscape(value);
    }

    /**
     * Chức năng: Tổng hợp các dòng chi tiết lương thành tổng thu nhập Gross, tổng khấu trừ, thực lĩnh Net và thông tin nhân sự đi kèm.
     * Đầu vào: Thực thể {@code payslip}, {@code detail} và {@code batch}.
     * Xử lý & Kết quả: Truy vấn {@link PayrollLineRepository}, cộng dồn theo hướng {@code ADD}/{@code DEDUCT}, tính tỷ trọng khấu trừ và nạp metadata trả về {@link PayslipDetailDTO}.
     */
    private PayslipDetailDTO buildPayslipDetail(Payslip payslip, PayrollDetail detail, PayrollBatch batch) {
        PayrollPeriod period = periodRepository.findById(batch.getPeriodId()).orElse(null);
        List<PayrollLine> lines = lineRepository.findByPayrollDetailIdOrderByLineNoAsc(detail.getPayrollDetailId());

        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal deduct = BigDecimal.ZERO;
        List<PayrollDetailViewDTO.PayrollLineDTO> lineDTOs = new ArrayList<>();

        // Cộng dồn từng dòng khoản mục vào tổng khấu trừ hoặc tổng thu nhập Gross
        for (PayrollLine l : lines) {
            lineDTOs.add(new PayrollDetailViewDTO.PayrollLineDTO(
                    l.getComponentCodeSnapshot(), l.getComponentNameSnapshot(),
                    l.getDirectionSnapshot(), l.getAmount(), l.getExplanation()
            ));
            if ("DEDUCT".equalsIgnoreCase(l.getDirectionSnapshot())) {
                deduct = deduct.add(l.getAmount());
            } else {
                gross = gross.add(l.getAmount());
            }
        }

        PayslipDetailDTO dto = new PayslipDetailDTO();
        dto.setPayslipId(payslip.getPayslipId());
        dto.setPayslipNumber(payslip.getPayslipNumber());
        dto.setIssuedAt(payslip.getIssuedAt());
        dto.setEmployeeId(detail.getEmployeeId());
        dto.setPeriodCode(period != null ? period.getPeriodCode() : "");
        dto.setVersionNo(batch.getVersionNo());
        for (var line : lineDTOs) line.describeDeductionShare(gross);
        dto.setTotalGross(gross);
        dto.setTotalDeduction(deduct);
        dto.setNetSalary(gross.subtract(deduct));
        dto.setLines(lineDTOs);
        if (period != null && jdbc != null) {
            loadPayslipMetadata(dto, detail.getPayrollDetailId(), detail.getEmployeeId(),
                period.getPeriodStart(), period.getPeriodEnd());
        }
        return dto;
    }

    /**
     * Chức năng: Truy vấn SQL bổ sung thông tin nhân viên, phòng ban/chức vụ hiệu lực trong kỳ, số ngày công chuẩn và công thực tế.
     * Đầu vào: {@code dto} đích, {@code detailId}, {@code employeeId} và khoảng ngày {@code start} - {@code end} của kỳ lương.
     * Xử lý & Kết quả: Đọc ưu tiên từ snapshot đầu vào của bảng lương (JSON), dự phòng bằng dữ liệu chấm công đã xác nhận để điền vào {@code dto}.
     */
    private void loadPayslipMetadata(PayslipDetailDTO dto, Long detailId, Long employeeId,
                                     java.time.LocalDate start, java.time.LocalDate end) {
        jdbc.query("""
            SELECT
                e.employee_code,
                e.full_name,
                (SELECT TOP (1) d.department_name
                 FROM dbo.employee_assignments a JOIN dbo.departments d ON d.department_id=a.department_id
                 WHERE a.employee_id=? AND a.effective_from<=?
                   AND (a.effective_to IS NULL OR a.effective_to>?)
                 ORDER BY a.effective_from DESC, a.assignment_id DESC) AS department_name,
                (SELECT TOP (1) p.position_name
                 FROM dbo.employee_assignments a JOIN dbo.positions p ON p.position_id=a.position_id
                 WHERE a.employee_id=? AND a.effective_from<=?
                   AND (a.effective_to IS NULL OR a.effective_to>?)
                 ORDER BY a.effective_from DESC, a.assignment_id DESC) AS position_name,
                COALESCE(TRY_CONVERT(decimal(10,4), JSON_VALUE(s.snapshot_json, '$.actualWorkDays')),
                    (SELECT COUNT(DISTINCT a.work_date)
                     FROM dbo.attendance_records a
                     JOIN dbo.work_schedules w ON w.schedule_id=a.schedule_id
                     WHERE a.employee_id=? AND a.work_date BETWEEN ? AND ?
                       AND a.verification_status='DA_XAC_NHAN' AND a.attendance_result='DI_LAM'
                       AND a.actual_start IS NOT NULL AND a.actual_end IS NOT NULL
                       AND a.invalidated_at IS NULL AND w.cancelled_at IS NULL)) AS actual_days,
                TRY_CONVERT(decimal(10,4), COALESCE(JSON_VALUE(s.snapshot_json, '$.standardWorkDays'),
                    JSON_VALUE(s.snapshot_json, '$.standardDays'))) AS standard_days
            FROM dbo.employees e
            OUTER APPLY (
                SELECT TOP (1) CASE WHEN ISJSON(input_snapshot_json)=1 THEN input_snapshot_json END AS snapshot_json
                FROM dbo.payroll_snapshots
                WHERE payroll_detail_id=?
                ORDER BY captured_at DESC
            ) s
            WHERE e.employee_id=?
            """, rs -> {
                dto.setEmployeeCode(rs.getString("employee_code"));
                dto.setEmployeeName(rs.getString("full_name"));
                dto.setDepartmentName(rs.getString("department_name"));
                dto.setPositionName(rs.getString("position_name"));
                dto.setActualWorkDays(rs.getBigDecimal("actual_days"));
                dto.setStandardWorkDays(rs.getBigDecimal("standard_days"));
            }, employeeId, end, start, employeeId, end, start, employeeId, start, end, detailId, employeeId);
    }
}
