package com.hrm.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTO trả về đầy đủ thông tin của một phiếu lương (payslip) khi nhân viên hoặc HR xem chi tiết.
 * Kết hợp thông tin hồ sơ nhân sự, ngày công chuẩn/thực tế, số hiệu phiếu và toàn bộ các khoản thu nhập/khấu trừ.
 */
public class PayslipDetailDTO {
    // Thông tin nhân sự và phòng ban/chức vụ tại thời điểm phát hành phiếu lương
    private String employeeCode;
    private String employeeName;
    private String departmentName;
    private String positionName;
    // Số ngày công thực tế và số ngày công chuẩn trong kỳ lương
    private BigDecimal actualWorkDays;
    private BigDecimal standardWorkDays;

    public String getEmployeeCode() { return employeeCode; }
    public void setEmployeeCode(String employeeCode) { this.employeeCode = employeeCode; }
    public String getEmployeeName() { return employeeName; }
    public void setEmployeeName(String employeeName) { this.employeeName = employeeName; }
    public String getDepartmentName() { return departmentName; }
    public void setDepartmentName(String departmentName) { this.departmentName = departmentName; }
    public String getPositionName() { return positionName; }
    public void setPositionName(String positionName) { this.positionName = positionName; }
    public BigDecimal getActualWorkDays() { return actualWorkDays; }
    public void setActualWorkDays(BigDecimal actualWorkDays) { this.actualWorkDays = actualWorkDays; }
    public BigDecimal getStandardWorkDays() { return standardWorkDays; }
    public void setStandardWorkDays(BigDecimal standardWorkDays) { this.standardWorkDays = standardWorkDays; }

    // Thông tin định danh phiếu lương, thời điểm phát hành và mã nhân viên
    private Long payslipId;
    private String payslipNumber;
    private LocalDateTime issuedAt;
    private Long employeeId;
    // Mã kỳ lương và phiên bản đợt tính lương tương ứng
    private String periodCode;
    private Integer versionNo;
    // Tổng thu nhập, tổng khấu trừ, lương thực nhận và danh sách chi tiết từng khoản lương
    private BigDecimal totalGross;
    private BigDecimal totalDeduction;
    private BigDecimal netSalary;
    private List<PayrollDetailViewDTO.PayrollLineDTO> lines;

    public Long getPayslipId() { return payslipId; }
    public void setPayslipId(Long payslipId) { this.payslipId = payslipId; }
    public String getPayslipNumber() { return payslipNumber; }
    public void setPayslipNumber(String payslipNumber) { this.payslipNumber = payslipNumber; }
    public LocalDateTime getIssuedAt() { return issuedAt; }
    public void setIssuedAt(LocalDateTime issuedAt) { this.issuedAt = issuedAt; }
    public Long getEmployeeId() { return employeeId; }
    public void setEmployeeId(Long employeeId) { this.employeeId = employeeId; }
    public String getPeriodCode() { return periodCode; }
    public void setPeriodCode(String periodCode) { this.periodCode = periodCode; }
    public Integer getVersionNo() { return versionNo; }
    public void setVersionNo(Integer versionNo) { this.versionNo = versionNo; }
    public BigDecimal getTotalGross() { return totalGross; }
    public void setTotalGross(BigDecimal totalGross) { this.totalGross = totalGross; }
    public BigDecimal getTotalDeduction() { return totalDeduction; }
    public void setTotalDeduction(BigDecimal totalDeduction) { this.totalDeduction = totalDeduction; }
    public BigDecimal getNetSalary() { return netSalary; }
    public void setNetSalary(BigDecimal netSalary) { this.netSalary = netSalary; }
    public List<PayrollDetailViewDTO.PayrollLineDTO> getLines() { return lines; }
    public void setLines(List<PayrollDetailViewDTO.PayrollLineDTO> lines) { this.lines = lines; }
}
