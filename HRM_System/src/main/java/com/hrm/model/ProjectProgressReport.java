package com.hrm.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * Entity lưu trữ các bản báo cáo tiến độ định kỳ của dự án.
 * Sử dụng @Entity để ánh xạ JPA và @Table(name = "project_progress_reports") trỏ tới bảng lưu lịch sử báo cáo tiến độ.
 */
@Entity
@Table(name = "project_progress_reports")
public class ProjectProgressReport {

    /** Khóa chính tự tăng định danh bản báo cáo tiến độ. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "report_id")
    private Long reportId;

    /** Dự án được báo cáo tiến độ (@ManyToOne tải trễ LAZY, bắt buộc có project_id). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /** Nhân viên lập báo cáo (@ManyToOne tải trễ LAZY, bắt buộc có reporter_id). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    private Employee reporter;

    /** Ngày ghi nhận báo cáo tiến độ (mặc định là ngày hiện tại nếu chưa truyền). */
    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;

    /** Tỷ lệ phần trăm hoàn thành dự án tại thời điểm báo cáo (mặc định 0%). */
    @Column(name = "progress_percent", nullable = false)
    private Integer progressPercent = 0;

    /** Nội dung công việc đã hoàn thành trong kỳ báo cáo (bắt buộc, tối đa 2000 ký tự). */
    @Column(name = "work_done", nullable = false, length = 2000)
    private String workDone;

    /** Kế hoạch công việc dự kiến cho giai đoạn tiếp theo. */
    @Column(name = "next_plan", length = 2000)
    private String nextPlan;

    /** Các khó khăn, vướng mắc đang gặp phải cần hỗ trợ xử lý. */
    @Column(name = "blockers", length = 1000)
    private String blockers;

    /** Thời điểm bản ghi báo cáo được tạo trong hệ thống. */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /**
     * Chức năng: Khởi tạo giá trị mặc định cho báo cáo trước khi chèn mới vào cơ sở dữ liệu.
     * Annotation: @PrePersist tự động kích hoạt ngay trước thao tác persist của JPA.
     * Xử lý & Kết quả: Gán thời điểm tạo, ngày báo cáo hiện tại và tiến độ 0% nếu các trường này đang null.
     */
    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.reportDate == null) {
            this.reportDate = LocalDate.now();
        }
        if (this.progressPercent == null) {
            this.progressPercent = 0;
        }
    }

    public Long getReportId() { return reportId; }
    public void setReportId(Long reportId) { this.reportId = reportId; }
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }
    public Employee getReporter() { return reporter; }
    public void setReporter(Employee reporter) { this.reporter = reporter; }
    public LocalDate getReportDate() { return reportDate; }
    public void setReportDate(LocalDate reportDate) { this.reportDate = reportDate; }
    public Integer getProgressPercent() { return progressPercent; }
    public void setProgressPercent(Integer progressPercent) { this.progressPercent = progressPercent; }
    public String getWorkDone() { return workDone; }
    public void setWorkDone(String workDone) { this.workDone = workDone; }
    public String getNextPlan() { return nextPlan; }
    public void setNextPlan(String nextPlan) { this.nextPlan = nextPlan; }
    public String getBlockers() { return blockers; }
    public void setBlockers(String blockers) { this.blockers = blockers; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
