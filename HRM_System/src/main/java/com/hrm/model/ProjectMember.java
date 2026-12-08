package com.hrm.model;

import com.hrm.enums.ProjectMemberRole;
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

/**
 * Entity đại diện cho Thành viên tham gia dự án (ProjectMember), đóng vai trò bảng liên kết
 * giữa Dự án và Nhân viên kèm vai trò, thời gian tham gia và mức phụ cấp dự án.
 * {@code @Entity} và {@code @Table(name = "project_members")} ánh xạ tới bảng {@code project_members}.
 */
@Entity
@Table(name = "project_members")
public class ProjectMember {

    /** Khóa chính tự tăng của bản ghi thành viên dự án. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "project_member_id")
    private Long projectMemberId;

    /** Dự án mà nhân viên tham gia; {@code @ManyToOne(LAZY)} liên kết bắt buộc qua {@code project_id}. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    /** Nhân viên được phân công vào dự án; {@code @ManyToOne(LAZY)} liên kết bắt buộc qua {@code employee_id}. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    /** Vai trò của nhân viên trong dự án lưu dạng chuỗi enum (mặc định: THANH_VIEN). */
    @Enumerated(EnumType.STRING)
    @Column(name = "project_role", nullable = false, length = 30)
    private ProjectMemberRole projectRole = ProjectMemberRole.THANH_VIEN;

    /** Ngày nhân viên bắt đầu tham gia dự án. */
    @Column(name = "joined_date", nullable = false)
    private LocalDate joinedDate;

    /** Ngày nhân viên rời khỏi dự án (null nếu vẫn đang tham gia). */
    @Column(name = "left_date")
    private LocalDate leftDate;

    /** Khoản phụ cấp dự án dành cho thành viên, dùng để cộng vào kỳ tính lương (mặc định 0). */
    @Column(name = "project_allowance", nullable = false, precision = 19, scale = 4)
    private BigDecimal projectAllowance = BigDecimal.ZERO;

    /** Ghi chú về nhiệm vụ hoặc thông tin phân công thành viên. */
    @Column(name = "note", length = 500)
    private String note;

    /**
     * Chức năng: Hook vòng đời JPA tự động chạy trước khi lưu mới thành viên dự án.
     * Annotation: {@code @PrePersist} kích hoạt trước thao tác INSERT.
     * Xử lý & Kết quả: Gán vai trò {@code THANH_VIEN} và phụ cấp mặc định {@code BigDecimal.ZERO} nếu giá trị đang là null.
     */
    @PrePersist
    protected void onCreate() {
        // Đảm bảo vai trò và phụ cấp không bị null khi thêm thành viên mới
        if (this.projectRole == null) {
            this.projectRole = ProjectMemberRole.THANH_VIEN;
        }
        if (this.projectAllowance == null) {
            this.projectAllowance = BigDecimal.ZERO;
        }
    }

    public Long getProjectMemberId() {
        return projectMemberId;
    }

    public void setProjectMemberId(Long projectMemberId) {
        this.projectMemberId = projectMemberId;
    }

    public Project getProject() {
        return project;
    }

    public void setProject(Project project) {
        this.project = project;
    }

    public Employee getEmployee() {
        return employee;
    }

    public void setEmployee(Employee employee) {
        this.employee = employee;
    }

    public ProjectMemberRole getProjectRole() {
        return projectRole;
    }

    public void setProjectRole(ProjectMemberRole projectRole) {
        this.projectRole = projectRole;
    }

    public LocalDate getJoinedDate() {
        return joinedDate;
    }

    public void setJoinedDate(LocalDate joinedDate) {
        this.joinedDate = joinedDate;
    }

    public LocalDate getLeftDate() {
        return leftDate;
    }

    public void setLeftDate(LocalDate leftDate) {
        this.leftDate = leftDate;
    }

    public BigDecimal getProjectAllowance() {
        return projectAllowance;
    }

    public void setProjectAllowance(BigDecimal projectAllowance) {
        this.projectAllowance = projectAllowance;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
