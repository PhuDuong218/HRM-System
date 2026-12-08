package com.hrm.model;

import com.hrm.enums.ProjectPriority;
import com.hrm.enums.ProjectStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Entity đại diện cho Dự án (Project) trong hệ thống HRM, lưu thông tin tổng quan,
 * mốc thời gian, ngân sách dự toán, tiến độ và mức độ ưu tiên thực hiện.
 * {@code @Entity} và {@code @Table(name = "projects")} ánh xạ trực tiếp tới bảng {@code projects}.
 */
@Entity
@Table(name = "projects")
public class Project {

    /** Khóa chính tự tăng của dự án. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "project_id")
    private Long projectId;

    /** Mã dự án duy nhất ({@code unique = true}) dùng để tra cứu và phân biệt dự án. */
    @Column(name = "project_code", nullable = false, unique = true, length = 50)
    private String projectCode;

    /** Tên dự án. */
    @Column(name = "project_name", nullable = false, length = 200)
    private String projectName;

    /** Mô tả mục tiêu và phạm vi thực hiện dự án. */
    @Column(name = "description", length = 1000)
    private String description;

    /** Ngày bắt đầu thực hiện dự án (bắt buộc). */
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Ngày kết thúc dự kiến hoặc thực tế của dự án. */
    @Column(name = "end_date")
    private LocalDate endDate;

    /** Trạng thái dự án; {@code @Enumerated(EnumType.STRING)} lưu tên enum dạng chuỗi trong DB (mặc định: CHUAN_BI). */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ProjectStatus status = ProjectStatus.CHUAN_BI;

    /** Ngân sách dự kiến của dự án, dùng {@code precision = 19, scale = 4} để đảm bảo chính xác tiền tệ. */
    @Column(name = "budget_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal budgetAmount = BigDecimal.ZERO;

    /** Tỷ lệ phần trăm hoàn thành tiến độ dự án (mặc định 0%). */
    @Column(name = "progress_percent", nullable = false)
    private Integer progressPercent = 0;

    /** Mức độ ưu tiên của dự án lưu dạng chuỗi enum (mặc định: TRUNG_BINH). */
    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 20)
    private ProjectPriority priority = ProjectPriority.TRUNG_BINH;

    /** ID nhân viên/tài khoản tạo dự án. */
    @Column(name = "created_by")
    private Long createdBy;

    /** Thời điểm tạo bản ghi dự án. */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** Thời điểm cập nhật thông tin dự án gần nhất. */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /**
     * Chức năng: Hook vòng đời JPA tự động chạy trước khi chèn bản ghi mới vào CSDL.
     * Annotation: {@code @PrePersist} kích hoạt phương thức trước thao tác INSERT.
     * Xử lý & Kết quả: Khởi tạo {@code createdAt} và gán các giá trị mặc định cho trạng thái, ngân sách, tiến độ, độ ưu tiên nếu còn null.
     */
    @PrePersist
    protected void onCreate() {
        // Đảm bảo các trường bắt buộc luôn có giá trị mặc định an toàn khi lưu mới
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.status == null) {
            this.status = ProjectStatus.CHUAN_BI;
        }
        if (this.budgetAmount == null) {
            this.budgetAmount = BigDecimal.ZERO;
        }
        if (this.progressPercent == null) {
            this.progressPercent = 0;
        }
        if (this.priority == null) {
            this.priority = ProjectPriority.TRUNG_BINH;
        }
    }

    /**
     * Chức năng: Hook vòng đời JPA tự động cập nhật dấu thời gian chỉnh sửa dự án.
     * Annotation: {@code @PreUpdate} kích hoạt phương thức trước thao tác UPDATE xuống CSDL.
     * Xử lý & Kết quả: Gán {@code updatedAt} bằng thời gian hiện tại của hệ thống.
     */
    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getProjectId() {
        return projectId;
    }

    public void setProjectId(Long projectId) {
        this.projectId = projectId;
    }

    public String getProjectCode() {
        return projectCode;
    }

    public void setProjectCode(String projectCode) {
        this.projectCode = projectCode;
    }

    public String getProjectName() {
        return projectName;
    }

    public void setProjectName(String projectName) {
        this.projectName = projectName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public ProjectStatus getStatus() {
        return status;
    }

    public void setStatus(ProjectStatus status) {
        this.status = status;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(Long createdBy) {
        this.createdBy = createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public BigDecimal getBudgetAmount() {
        return budgetAmount;
    }

    public void setBudgetAmount(BigDecimal budgetAmount) {
        this.budgetAmount = budgetAmount;
    }

    public Integer getProgressPercent() {
        return progressPercent;
    }

    public void setProgressPercent(Integer progressPercent) {
        this.progressPercent = progressPercent;
    }

    public ProjectPriority getPriority() {
        return priority;
    }

    public void setPriority(ProjectPriority priority) {
        this.priority = priority;
    }
}
