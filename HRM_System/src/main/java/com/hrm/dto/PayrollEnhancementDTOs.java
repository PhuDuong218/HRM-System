package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Lớp tiện ích gom nhóm các DTO dạng Java record cho các màn hình nâng cao của phân hệ Lương.
 * Bao gồm: minh chứng ngày công, thống kê phụ cấp, lịch sử lương nhân viên, chi phí theo phòng ban và kiểm tra điều kiện sẵn sàng tính/chốt lương.
 */
public final class PayrollEnhancementDTOs {

    /**
     * Chức năng: Ngăn khởi tạo thể hiện vì lớp chỉ đóng vai trò namespace chứa các record DTO lồng nhau.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Constructor private không thực hiện thao tác nào.
     */
    private PayrollEnhancementDTOs() {}

    // --- 1. MINH CHỨNG NGÀY CÔNG CHI TIẾT CỦA NHÂN VIÊN ---
    /**
     * Record lưu minh chứng chấm công từng ngày/ca làm việc của nhân viên để đối chiếu khi tính lương.
     * Chứa lịch ca dự kiến, giờ vào/ra thực tế, số phút đi muộn/về sớm, trạng thái mất phụ cấp ăn trưa và kết quả xác nhận công.
     */
    public record DailyWorkEvidenceDTO(
            Long scheduleId,
            Long attendanceId,
            LocalDate workDate,
            String shiftName,
            LocalDateTime plannedStart,
            LocalDateTime plannedEnd,
            LocalDateTime actualStart,
            LocalDateTime actualEnd,
            int actualBreakMinutes,
            BigDecimal plannedHours,
            BigDecimal workedHours,
            long lateMinutes,
            long earlyLeaveMinutes,
            boolean lunchAllowanceForfeited,
            String attendanceResult,
            String verificationStatus,
            String evidenceNote
    ) {}

    /**
     * Record tổng hợp dữ liệu công làm việc của một nhân viên trong một đợt tính lương.
     * Gồm công chuẩn, công thực tế, tổng giờ làm, đi muộn, ngày mất ăn trưa, nghỉ không phép, nghỉ hưởng lương, OT và chi tiết từng ngày.
     */
    public record EmployeePayrollWorkDetailDTO(
            Long batchId,
            Long employeeId,
            String employeeCode,
            String fullName,
            String departmentName,
            BigDecimal standardWorkDays,
            BigDecimal actualWorkDays,
            BigDecimal totalWorkedHours,
            long totalLateMinutes,
            BigDecimal totalLateHours,
            int forfeitedLunchDays,
            BigDecimal unexcusedAbsenceDays,
            BigDecimal paidLeaveDays,
            BigDecimal overtimeHours,
            List<DailyWorkEvidenceDTO> dailyRecords
    ) {}

    // --- 2. PHỤ CẤP THEO THÁNG & PHÒNG BAN ---
    /**
     * Record biểu diễn một khoản phụ cấp cụ thể được áp dụng cho nhân viên trong kỳ lương.
     * Lưu thông tin cơ sở tính, mức cấu hình, giá trị ước tính trong kỳ, thời gian hiệu lực và cờ chịu thuế/tính đóng BHXH.
     */
    public record PeriodAllowanceItemDTO(
            Long employeeAllowanceId,
            Long employeeId,
            String employeeCode,
            String fullName,
            Long departmentId,
            String departmentName,
            String allowanceCode,
            String allowanceName,
            String calculationBasis,
            String amountType,
            BigDecimal configuredAmount,
            BigDecimal estimatedPeriodAmount,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            boolean isTaxable,
            boolean countsForSocialInsurance,
            String conditionNote
    ) {}

    /**
     * Record tổng hợp chi phí phụ cấp theo từng phòng ban trong kỳ lương.
     * Cung cấp số lượng nhân sự, số khoản phụ cấp, tổng tiền và phân rã số tiền theo từng loại phụ cấp.
     */
    public record DepartmentAllowanceSummaryDTO(
            Long departmentId,
            String departmentCode,
            String departmentName,
            int employeeCount,
            int allowanceCount,
            BigDecimal totalAllowanceAmount,
            Map<String, BigDecimal> amountByAllowanceType
    ) {}

    /**
     * Record tổng quan toàn bộ phụ cấp của công ty trong một kỳ lương.
     * Kết hợp tổng chi phí phụ cấp toàn công ty, bảng tổng hợp theo phòng ban và danh sách chi tiết từng nhân viên.
     */
    public record PeriodAllowanceOverviewDTO(
            Long periodId,
            String periodCode,
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal totalCompanyAllowance,
            List<DepartmentAllowanceSummaryDTO> departmentSummaries,
            List<PeriodAllowanceItemDTO> items
    ) {}

    // --- 4. LỊCH SỬ LƯƠNG NHÂN VIÊN & CHI PHÍ THEO PHÒNG BAN ---
    /**
     * Record biểu diễn một bản ghi lịch sử lương của nhân viên qua từng kỳ và từng phiên bản đợt lương.
     * Phục vụ màn hình tra cứu quá trình lương với các chỉ số công, tăng ca, phụ cấp, thu nhập, khấu trừ và thực nhận.
     */
    public record EmployeePayrollHistoryItemDTO(
            Long payrollDetailId,
            Long batchId,
            Long periodId,
            String periodCode,
            LocalDate periodStart,
            LocalDate periodEnd,
            int versionNo,
            String batchStatus,
            boolean published,
            Long employeeId,
            String employeeCode,
            String fullName,
            Long departmentId,
            String departmentName,
            String positionName,
            BigDecimal actualWorkDays,
            BigDecimal overtimeHours,
            BigDecimal totalAllowance,
            BigDecimal seniorityAllowance,
            BigDecimal totalGross,
            BigDecimal totalDeduction,
            BigDecimal netSalary,
            Long payslipId
    ) {}

    /**
     * Record thống kê tổng hợp chi phí tiền lương theo từng phòng ban trong đợt tính lương.
     * Phân tách lương công, tiền tăng ca, phụ cấp, thưởng, tổng thu nhập, khấu trừ, thực nhận và tỷ trọng chi phí (%).
     */
    public record DepartmentPayrollCostDTO(
            Long departmentId,
            String departmentCode,
            String departmentName,
            int employeeCount,
            BigDecimal totalWorkSalary,
            BigDecimal totalOvertimePay,
            BigDecimal totalAllowance,
            BigDecimal totalBonus,
            BigDecimal totalGross,
            BigDecimal totalDeduction,
            BigDecimal totalNet,
            BigDecimal costSharePercent
    ) {}

    // --- 5. CHI TIẾT LÝ DO CHẶN TÍNH LƯƠNG / CHỐT LƯƠNG ---
    /**
     * Record mô tả một vướng mắc cụ thể đang chặn thao tác tính lương hoặc khóa bảng lương.
     * Kèm thông tin nhân viên/ngày liên quan, mô tả chi tiết và đường dẫn UI (actionRoute) để HR điều hướng xử lý nhanh.
     */
    public record PayrollBlockerItemDTO(
            String category,
            String categoryLabel,
            Long employeeId,
            String employeeCode,
            String fullName,
            String departmentName,
            String referenceCode,
            String dateInfo,
            String detail,
            String actionRoute
    ) {}

    /**
     * Record báo cáo kết quả kiểm tra điều kiện sẵn sàng trước khi tính lương hoặc chốt/khóa bảng lương.
     * Trả về các cờ readyForCalculate, readyForLock, thông điệp tóm tắt và danh sách toàn bộ nguyên nhân chặn nếu có.
     */
    public record PayrollReadinessReportDTO(
            Long batchId,
            Long periodId,
            String periodCode,
            boolean readyForCalculate,
            boolean readyForLock,
            String summaryMessage,
            List<PayrollBlockerItemDTO> blockers
    ) {}
}