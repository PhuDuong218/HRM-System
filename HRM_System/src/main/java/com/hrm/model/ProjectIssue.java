package com.hrm.model;

import com.hrm.enums.ProjectIssueSeverity;
import com.hrm.enums.ProjectIssueStatus;
import com.hrm.enums.ProjectIssueType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Entity đại diện cho Vấn đề / Sự cố phát sinh trong dự án (ProjectIssue).
 * {@code @Entity} và {@code @Table(name = "project_issues")} ánh xạ lớp tới bảng {@code project_issues},
 * giúp ghi nhận lỗi, rủi ro, phân công người xử lý và theo dõi kết quả khắc phục.
 */
@Entity
@Table(name = "project_issues")
public class ProjectIssue {

    /** Khóa chính tự tăng của vấn đề/sự cố dự án. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "issue_id")
    private Long issueId;

    /** Dự án phát sinh sự cố; {@code @ManyToOne(LAZY)} liên kết bắt buộc qua khóa ngoại {@code project_id}. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /** Nhân viên báo cáo sự cố; {@code @ManyToOne(LAZY)} liên kết bắt buộc qua {@code reported_by}. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reported_by", nullable = false)
    private Employee reporter;

    /** Nhân viên được giao phụ trách xử lý sự cố (có thể null nếu chưa phân công). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private Employee assignee;

    /** Tiêu đề tóm tắt của vấn đề/sự cố. */
    @Column(name = "title", nullable = false, length = 250)
    private String title;

    /** Mô tả chi tiết nguyên nhân và hiện trạng vấn đề. */
    @Column(name = "description", length = 2000)
    private String description;

    /** Loại vấn đề lưu dạng chuỗi enum (mặc định: PHAT_SINH). */
    @Enumerated(EnumType.STRING)
    @Column(name = "issue_type", nullable = false, length = 20)
    private ProjectIssueType issueType = ProjectIssueType.PHAT_SINH;

    /** Mức độ nghiêm trọng của sự cố lưu dạng chuỗi enum (mặc định: TRUNG_BINH). */
    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private ProjectIssueSeverity severity = ProjectIssueSeverity.TRUNG_BINH;

    /** Trạng thái xử lý sự cố lưu dạng chuỗi enum (mặc định: MO). */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProjectIssueStatus status = ProjectIssueStatus.MO;

    /** Ghi chú phương án khắc phục hoặc kết luận sau khi xử lý xong. */
    @Column(name = "resolution_note", length = 1500)
    private String resolutionNote;

    /** Thời điểm báo cáo/tạo sự cố. */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** Thời điểm sự cố được đánh dấu đã giải quyết. */
    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    /**
     * Chức năng: Hook vòng đời JPA tự động chạy trước khi lưu mới sự cố vào CSDL.
     * Annotation: {@code @PrePersist} kích hoạt trước thao tác INSERT.
     * Xử lý & Kết quả: Thiết lập thời gian tạo và các giá trị mặc định cho loại, mức độ và trạng thái sự cố nếu còn null.
     */
    @PrePersist
    protected void onCreate() {
        // Đảm bảo thông tin phân loại và trạng thái ban đầu luôn hợp lệ khi lưu mới
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.issueType == null) {
            this.issueType = ProjectIssueType.PHAT_SINH;
        }
        if (this.severity == null) {
            this.severity = ProjectIssueSeverity.TRUNG_BINH;
        }
        if (this.status == null) {
            this.status = ProjectIssueStatus.MO;
        }
    }

    public Long getIssueId() { return issueId; }
    public void setIssueId(Long issueId) { this.issueId = issueId; }
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }
    public Employee getReporter() { return reporter; }
    public void setReporter(Employee reporter) { this.reporter = reporter; }
    public Employee getAssignee() { return assignee; }
    public void setAssignee(Employee assignee) { this.assignee = assignee; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public ProjectIssueType getIssueType() { return issueType; }
    public void setIssueType(ProjectIssueType issueType) { this.issueType = issueType; }
    public ProjectIssueSeverity getSeverity() { return severity; }
    public void setSeverity(ProjectIssueSeverity severity) { this.severity = severity; }
    public ProjectIssueStatus getStatus() { return status; }
    public void setStatus(ProjectIssueStatus status) { this.status = status; }
    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String resolutionNote) { this.resolutionNote = resolutionNote; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(LocalDateTime resolvedAt) { this.resolvedAt = resolvedAt; }
}
