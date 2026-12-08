package com.hrm.model;

import com.hrm.enums.ProjectExpenseStatus;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Entity đại diện cho Khoản chi phí phát sinh của dự án (ProjectExpense).
 * {@code @Entity} và {@code @Table(name = "project_expenses")} ánh xạ lớp tới bảng {@code project_expenses},
 * hỗ trợ quản lý đề xuất chi, phê duyệt chi phí và đối chiếu với ngân sách dự án.
 */
@Entity
@Table(name = "project_expenses")
public class ProjectExpense {

    /** Khóa chính tự tăng của khoản chi phí dự án. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "expense_id")
    private Long expenseId;

    /** Dự án sở hữu khoản chi; dùng {@code @ManyToOne(LAZY)} và {@code @JoinColumn} liên kết bắt buộc qua {@code project_id}. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /** Tiêu đề hoặc nội dung tóm tắt của khoản chi. */
    @Column(name = "title", nullable = false, length = 250)
    private String title;

    /** Danh mục chi phí (ví dụ: Thiết bị, Hạ tầng, Công tác phí). */
    @Column(name = "category", length = 100)
    private String category;

    /** Số tiền chi phí, lưu độ chính xác 4 chữ số thập phân ({@code precision = 19, scale = 4}). */
    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    /** Ngày phát sinh thực tế của khoản chi. */
    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    /** Trạng thái phê duyệt khoản chi lưu dạng chuỗi enum (mặc định: CHO_DUYET). */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProjectExpenseStatus status = ProjectExpenseStatus.CHO_DUYET;

    /** Ghi chú bổ sung hoặc lý do chi/từ chối duyệt. */
    @Column(name = "note", length = 1000)
    private String note;

    /** ID người tạo đề xuất khoản chi. */
    @Column(name = "created_by")
    private Long createdBy;

    /** ID người phê duyệt hoặc từ chối khoản chi. */
    @Column(name = "approved_by")
    private Long approvedBy;

    /** Thời điểm tạo bản ghi chi phí. */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /**
     * Chức năng: Hook vòng đời JPA tự động chạy trước khi lưu mới khoản chi phí.
     * Annotation: {@code @PrePersist} kích hoạt trước thao tác INSERT.
     * Xử lý & Kết quả: Gán thời điểm tạo {@code createdAt} và trạng thái mặc định {@code CHO_DUYET} nếu bị null.
     */
    @PrePersist
    protected void onCreate() {
        // Đảm bảo khoản chi mới tạo luôn có thời gian ghi nhận và trạng thái chờ duyệt
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.status == null) {
            this.status = ProjectExpenseStatus.CHO_DUYET;
        }
    }

    public Long getExpenseId() { return expenseId; }
    public void setExpenseId(Long expenseId) { this.expenseId = expenseId; }
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public LocalDate getExpenseDate() { return expenseDate; }
    public void setExpenseDate(LocalDate expenseDate) { this.expenseDate = expenseDate; }
    public ProjectExpenseStatus getStatus() { return status; }
    public void setStatus(ProjectExpenseStatus status) { this.status = status; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    public Long getApprovedBy() { return approvedBy; }
    public void setApprovedBy(Long approvedBy) { this.approvedBy = approvedBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
