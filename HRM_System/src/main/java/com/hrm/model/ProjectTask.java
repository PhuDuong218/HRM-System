package com.hrm.model;

import com.hrm.enums.ProjectPriority;
import com.hrm.enums.ProjectTaskStatus;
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
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Entity quản lý từng công việc (task) thuộc một dự án trong hệ thống HRM.
 * Sử dụng @Entity để ánh xạ JPA và @Table(name = "project_tasks") liên kết với bảng công việc dự án.
 */
@Entity
@Table(name = "project_tasks")
public class ProjectTask {

    /** Khóa chính tự tăng định danh công việc. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "task_id")
    private Long taskId;

    /** Dự án chứa công việc này (@ManyToOne tải trễ LAZY, bắt buộc có project_id). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /** Nhân viên được phân công thực hiện công việc (@ManyToOne tải trễ LAZY, có thể chưa gán). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private Employee assignee;

    /** Tiêu đề ngắn gọn của công việc (bắt buộc, tối đa 250 ký tự). */
    @Column(name = "title", nullable = false, length = 250)
    private String title;

    /** Mô tả chi tiết yêu cầu và phạm vi thực hiện công việc. */
    @Column(name = "description", length = 2000)
    private String description;

    /** Mức độ ưu tiên của công việc (@Enumerated(STRING) lưu tên enum vào DB, mặc định TRUNG_BINH). */
    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 20)
    private ProjectPriority priority = ProjectPriority.TRUNG_BINH;

    /** Trạng thái xử lý công việc (@Enumerated(STRING) lưu tên enum vào DB, mặc định CAN_LAM). */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProjectTaskStatus status = ProjectTaskStatus.CAN_LAM;

    /** Ngày hạn chót (deadline) hoàn thành công việc. */
    @Column(name = "due_date")
    private LocalDate dueDate;

    /** Thời điểm công việc được đánh dấu hoàn thành thực tế. */
    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    /** Đường dẫn liên kết tới tài liệu hoặc sản phẩm bàn giao của công việc. */
    @Column(name = "deliverable_url", length = 500)
    private String deliverableUrl;

    /** ID nhân viên hoặc tài khoản đã tạo công việc. */
    @Column(name = "created_by")
    private Long createdBy;

    /** Thời điểm bản ghi công việc được tạo. */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /**
     * Chức năng: Gán các giá trị mặc định cho công việc trước khi lưu mới xuống cơ sở dữ liệu.
     * Annotation: @PrePersist tự động chạy trước thao tác persist của JPA.
     * Xử lý & Kết quả: Thiết lập createdAt, mức ưu tiên TRUNG_BINH và trạng thái CAN_LAM nếu bị null.
     */
    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.priority == null) {
            this.priority = ProjectPriority.TRUNG_BINH;
        }
        if (this.status == null) {
            this.status = ProjectTaskStatus.CAN_LAM;
        }
    }

    public Long getTaskId() { return taskId; }
    public void setTaskId(Long taskId) { this.taskId = taskId; }
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }
    public Employee getAssignee() { return assignee; }
    public void setAssignee(Employee assignee) { this.assignee = assignee; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public ProjectPriority getPriority() { return priority; }
    public void setPriority(ProjectPriority priority) { this.priority = priority; }
    public ProjectTaskStatus getStatus() { return status; }
    public void setStatus(ProjectTaskStatus status) { this.status = status; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
    public String getDeliverableUrl() { return deliverableUrl; }
    public void setDeliverableUrl(String deliverableUrl) { this.deliverableUrl = deliverableUrl; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
