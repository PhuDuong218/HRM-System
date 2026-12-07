package com.hrm.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * DTO hiển thị chi tiết bảng lương của một nhân viên trong một đợt tính lương.
 * Bao gồm thông tin nhân sự, ngày công, tổng thu nhập/khấu trừ/thực nhận và danh sách từng khoản lương chi tiết.
 */
public class PayrollDetailViewDTO {
    // ID bản ghi chi tiết lương của nhân viên trong đợt tính lương
    private Long payrollDetailId;
    // ID nhân viên và thông tin cơ bản phục vụ hiển thị bảng lương
    private Long employeeId;
    private String employeeName;
    private String employeeCode;
    private String departmentName;
    // Lương cơ bản theo hợp đồng/cấu hình lương và số ngày công thực tế trong kỳ
    private BigDecimal baseSalary;
    private BigDecimal workDays;
    // ID phiếu lương tương ứng (có giá trị khi đợt lương đã phát hành phiếu lương)
    private Long payslipId;
    // Cờ báo nhân viên chưa có cấu hình/hợp đồng lương hợp lệ
    private boolean missingSalary;
    // Cờ báo số liệu tạm tính (chưa chốt/chưa khóa sổ chính thức)
    private boolean provisional;
    private BigDecimal totalGross;      // Tổng thu nhập
    private BigDecimal totalDeduction;  // Tổng khấu trừ
    private BigDecimal netSalary;       // Lương thực nhận
    private List<PayrollLineDTO> lines; // Chi tiết từng khoản

    public boolean isProvisional() { return provisional; }
    public void setProvisional(boolean provisional) { this.provisional = provisional; }

    public String getEmployeeCode() { return employeeCode; }
    public void setEmployeeCode(String employeeCode) { this.employeeCode = employeeCode; }

    public String getDepartmentName() { return departmentName; }
    public void setDepartmentName(String departmentName) { this.departmentName = departmentName; }

    public BigDecimal getBaseSalary() { return baseSalary; }
    public void setBaseSalary(BigDecimal baseSalary) { this.baseSalary = baseSalary; }

    public BigDecimal getWorkDays() { return workDays; }
    public void setWorkDays(BigDecimal workDays) { this.workDays = workDays; }

    public Long getPayslipId() { return payslipId; }
    public void setPayslipId(Long payslipId) { this.payslipId = payslipId; }

    public boolean isMissingSalary() { return missingSalary; }
    public void setMissingSalary(boolean missingSalary) { this.missingSalary = missingSalary; }

    /**
     * DTO lồng nhau biểu diễn một dòng khoản thu nhập hoặc khấu trừ trên bảng lương/phiếu lương.
     * Hỗ trợ chuẩn hóa nội dung giải thích và tính tỷ trọng phần trăm của khoản khấu trừ trên tổng thu nhập.
     */
    public static class PayrollLineDTO {
        // Mã khoản lương (ví dụ: BASE_SALARY, OT, BHXH, PIT...)
        private String code;
        // Tên hiển thị của khoản thu nhập hoặc khấu trừ
        private String name;
        // Chiều tác động: EARN (cộng thu nhập) hoặc DEDUCT (khấu trừ)
        private String direction;
        // Số tiền của khoản lương
        private BigDecimal amount;
        // Diễn giải cách tính hoặc ghi chú áp dụng
        private String explanation;
        // Chuỗi mô tả tỷ trọng % của khoản khấu trừ so với tổng thu nhập
        private String deductionShareText;

        /**
         * Chức năng: Khởi tạo một dòng chi tiết khoản lương và chuẩn hóa câu giải thích hiển thị.
         * Đầu vào: Mã khoản, tên khoản, chiều (EARN/DEDUCT), số tiền và chuỗi giải thích thô.
         * Xử lý & Kết quả: Gán các thuộc tính và gọi displayExplanation để định dạng lại diễn giải thân thiện cho người dùng.
         */
        public PayrollLineDTO(String code, String name, String direction, BigDecimal amount, String explanation) {
            this.code = code;
            this.name = name;
            this.direction = direction;
            this.amount = amount;
            this.explanation = displayExplanation(explanation);
        }

        /**
         * Chức năng: Chuẩn hóa nội dung giải thích của khoản lương trước khi hiển thị lên giao diện.
         * Đầu vào: explanation - chuỗi diễn giải thô được lưu trong cơ sở dữ liệu hoặc sinh lúc tính lương.
         * Xử lý & Kết quả: Trả về null nếu rỗng; ngược lại thay thế các cụm từ nháp/nội bộ sang mô tả nghiệp vụ rõ ràng.
         */
        private static String displayExplanation(String explanation) {
            // Bỏ qua chuẩn hóa nếu khoản lương không có ghi chú diễn giải
            if (explanation == null) return null;
            // Chuyển các nhãn tạm tính nội bộ thành thông tin tham chiếu chuẩn nghiệp vụ BHXH và thuế TNCN
            return explanation.replaceAll("(?iu)hệ số nháp\\s+", "hệ số nhân ×")
                .replace("Bảo hiểm tạm tính theo chính sách đồ án",
                         "Mức đóng tham chiếu theo quy định: BHXH 8% · BHYT 1,5% · BHTN 1% trên căn cứ đóng tương ứng. Khoản trừ theo phiếu đã lưu.")
                .replace("Thuế tạm tính theo chính sách đồ án",
                         "Thuế TNCN đã khấu trừ theo phiếu đã lưu. Tỷ trọng trên tổng thu nhập khác với thuế suất.");
        }

        /**
         * Chức năng: Tính và gán văn bản thể hiện tỷ trọng phần trăm của khoản khấu trừ so với tổng thu nhập (gross).
         * Đầu vào: gross - tổng thu nhập chịu tính tỷ trọng của nhân viên trong kỳ.
         * Xử lý & Kết quả: Chỉ áp dụng cho dòng DEDUCT hợp lệ với gross > 0; cập nhật deductionShareText theo định dạng dấu phẩy Việt Nam.
         */
        public void describeDeductionShare(BigDecimal gross) {
            // Chỉ tính tỷ trọng cho khoản khấu trừ có số tiền và tổng thu nhập dương hợp lệ
            if (!"DEDUCT".equalsIgnoreCase(direction) || amount == null || gross == null || gross.signum() <= 0) return;
            // Quy đổi (amount / gross) * 100, làm tròn 2 chữ số thập phân và đổi dấu chấm sang dấu phẩy
            String percent = amount.movePointRight(2).divide(gross, 2, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString().replace('.', ',');
            deductionShareText = percent + "% tổng thu nhập";
        }

        public String getCode() { return code; }
        public String getName() { return name; }
        public String getDirection() { return direction; }
        public BigDecimal getAmount() { return amount; }
        public String getDeductionShareText() { return deductionShareText; }
        public String getExplanation() { return explanation; }
    }

    public String getEmployeeName() { return employeeName; }
    public void setEmployeeName(String employeeName) { this.employeeName = employeeName; }
    public Long getPayrollDetailId() { return payrollDetailId; }
    public void setPayrollDetailId(Long payrollDetailId) { this.payrollDetailId = payrollDetailId; }
    public Long getEmployeeId() { return employeeId; }
    public void setEmployeeId(Long employeeId) { this.employeeId = employeeId; }
    public BigDecimal getTotalGross() { return totalGross; }
    public void setTotalGross(BigDecimal totalGross) { this.totalGross = totalGross; }
    public BigDecimal getTotalDeduction() { return totalDeduction; }
    public void setTotalDeduction(BigDecimal totalDeduction) { this.totalDeduction = totalDeduction; }
    public BigDecimal getNetSalary() { return netSalary; }
    public void setNetSalary(BigDecimal netSalary) { this.netSalary = netSalary; }
    public List<PayrollLineDTO> getLines() { return lines; }
    public void setLines(List<PayrollLineDTO> lines) { this.lines = lines; }
}
