package com.hrm.model;

import com.hrm.enums.SalaryComponentDirection;
import jakarta.persistence.*;

/**
 * Entity định nghĩa các thành phần cấu thành bảng lương (khoản thu nhập cộng thêm hoặc khoản khấu trừ).
 * Sử dụng @Entity, @Table(name = "salary_components") và kế thừa BaseEntity để theo dõi thông tin audit.
 */
@Entity
@Table(name = "salary_components")
public class SalaryComponent extends BaseEntity {

    /** Khóa chính tự tăng định danh thành phần lương. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "component_id")
    private Long componentId;

    /** Mã thành phần lương duy nhất trên toàn hệ thống (unique = true, bắt buộc). */
    @Column(name = "component_code", unique = true, nullable = false, length = 50)
    private String componentCode;

    /** Tên thành phần lương hiển thị trên bảng lương và phiếu lương nhân viên. */
    @Column(name = "component_name", nullable = false, length = 200)
    private String componentName;

    /** Hướng tác động vào thu nhập (@Enumerated(STRING) lưu dạng chuỗi cộng/trừ theo SalaryComponentDirection). */
    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 10)
    private SalaryComponentDirection direction;

    /** Cờ trạng thái thành phần lương còn được áp dụng tính lương hay không (mặc định true). */
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    // --- CONSTRUCTORS ---
    /**
     * Chức năng: Constructor mặc định không tham số phục vụ JPA/Hibernate khởi tạo entity.
     */
    public SalaryComponent() {
    }

    /**
     * Chức năng: Khởi tạo nhanh một thành phần lương mới với đầy đủ thuộc tính nghiệp vụ.
     * Đầu vào: Mã thành phần, tên thành phần, hướng tác động (cộng/trừ) và trạng thái kích hoạt.
     * Xử lý & Kết quả: Gán các giá trị đầu vào, mặc định isActive là true nếu tham số truyền vào null.
     */
    public SalaryComponent(String componentCode, String componentName, SalaryComponentDirection direction, Boolean isActive) {
        this.componentCode = componentCode;
        this.componentName = componentName;
        this.direction = direction;
        this.isActive = isActive != null ? isActive : true;
    }

    // --- GETTERS & SETTERS ---
    public Long getComponentId() {
        return componentId;
    }

    public void setComponentId(Long componentId) {
        this.componentId = componentId;
    }

    public String getComponentCode() {
        return componentCode;
    }

    public void setComponentCode(String componentCode) {
        this.componentCode = componentCode;
    }

    public String getComponentName() {
        return componentName;
    }

    public void setComponentName(String componentName) {
        this.componentName = componentName;
    }

    public SalaryComponentDirection getDirection() {
        return direction;
    }

    public void setDirection(SalaryComponentDirection direction) {
        this.direction = direction;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }
}