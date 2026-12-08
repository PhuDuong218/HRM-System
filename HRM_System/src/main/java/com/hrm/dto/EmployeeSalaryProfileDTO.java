package com.hrm.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * DTO tổng hợp hồ sơ lương của một nhân viên phục vụ module tính lương (Payroll).
 * Bao gồm lương cơ bản, hình thức trả lương (tháng/ngày/giờ), danh sách phụ cấp cố định và phụ cấp dự án trong kỳ.
 */
public class EmployeeSalaryProfileDTO {
    private Long employeeId;
    private String employeeCode;
    private String fullName;
    private BigDecimal baseSalary;     // Lương cơ bản theo hợp đồng
    private String payBasis;           // THANG, NGAY, GIO
    private List<AllowanceItemDTO> allowances; // Danh sách phụ cấp hợp lệ
    private List<ProjectAllowanceItemDTO> projectAllowances; // Phụ cấp theo dự án tham gia trong kỳ

    /**
     * DTO lồng nhau mô tả từng khoản phụ cấp theo dự án mà nhân viên được hưởng trong kỳ lương.
     */
    public static class ProjectAllowanceItemDTO {
        private Long projectId;
        private String projectCode;
        private String projectName;
        // Vai trò của nhân viên trong dự án (ví dụ: PM, Dev, QA)
        private String projectRole;
        // Số tiền phụ cấp dự án
        private BigDecimal amount;

        public ProjectAllowanceItemDTO() {}

        /**
         * Constructor khởi tạo đầy đủ thông tin một khoản phụ cấp dự án.
         */
        public ProjectAllowanceItemDTO(Long projectId, String projectCode, String projectName, String projectRole, BigDecimal amount) {
            this.projectId = projectId;
            this.projectCode = projectCode;
            this.projectName = projectName;
            this.projectRole = projectRole;
            this.amount = amount;
        }

        public Long getProjectId() { return projectId; }
        public void setProjectId(Long projectId) { this.projectId = projectId; }
        public String getProjectCode() { return projectCode; }
        public void setProjectCode(String projectCode) { this.projectCode = projectCode; }
        public String getProjectName() { return projectName; }
        public void setProjectName(String projectName) { this.projectName = projectName; }
        public String getProjectRole() { return projectRole; }
        public void setProjectRole(String projectRole) { this.projectRole = projectRole; }
        public BigDecimal getAmount() { return amount; }
        public void setAmount(BigDecimal amount) { this.amount = amount; }
    }

    /**
     * DTO lồng nhau mô tả từng khoản phụ cấp thông thường (ăn trưa, xăng xe...) và cách tính tương ứng.
     */
    public static class AllowanceItemDTO {
        private String allowanceCode;  // Ví dụ: AN_TRUA, XANG_XE
        private String allowanceName;
        private BigDecimal amount;
        private String calculationBasis; // THEO_KY, THEO_NGAY_CONG, THEO_GIO

        public AllowanceItemDTO() {}

        /**
         * Constructor khởi tạo đầy đủ thông tin một khoản phụ cấp theo hợp đồng/chế độ.
         */
        public AllowanceItemDTO(String allowanceCode, String allowanceName, BigDecimal amount, String calculationBasis) {
            this.allowanceCode = allowanceCode;
            this.allowanceName = allowanceName;
            this.amount = amount;
            this.calculationBasis = calculationBasis;
        }

        public String getAllowanceCode() { return allowanceCode; }
        public void setAllowanceCode(String allowanceCode) { this.allowanceCode = allowanceCode; }
        public String getAllowanceName() { return allowanceName; }
        public void setAllowanceName(String allowanceName) { this.allowanceName = allowanceName; }
        public BigDecimal getAmount() { return amount; }
        public void setAmount(BigDecimal amount) { this.amount = amount; }
        public String getCalculationBasis() { return calculationBasis; }
        public void setCalculationBasis(String calculationBasis) { this.calculationBasis = calculationBasis; }
    }

    public EmployeeSalaryProfileDTO() {}

    public Long getEmployeeId() { return employeeId; }
    public void setEmployeeId(Long employeeId) { this.employeeId = employeeId; }
    public String getEmployeeCode() { return employeeCode; }
    public void setEmployeeCode(String employeeCode) { this.employeeCode = employeeCode; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public BigDecimal getBaseSalary() { return baseSalary; }
    public void setBaseSalary(BigDecimal baseSalary) { this.baseSalary = baseSalary; }
    public String getPayBasis() { return payBasis; }
    public void setPayBasis(String payBasis) { this.payBasis = payBasis; }
    public List<AllowanceItemDTO> getAllowances() { return allowances; }
    public void setAllowances(List<AllowanceItemDTO> allowances) { this.allowances = allowances; }
    public List<ProjectAllowanceItemDTO> getProjectAllowances() { return projectAllowances; }
    public void setProjectAllowances(List<ProjectAllowanceItemDTO> projectAllowances) { this.projectAllowances = projectAllowances; }
}