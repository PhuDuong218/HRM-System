package com.hrm.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Thực thể đại diện cho bản ghi chấm công của nhân viên, ánh xạ tới bảng {@code attendance_records}.
 * Dùng {@code @Entity} và {@code @Table} để khai báo ánh xạ ORM trong JPA/Hibernate.
 */
@Entity
@Table(name = "attendance_records")
public class AttendanceRecord {

    // Khóa chính định danh bản ghi chấm công
    @Id
    private Long attendanceId;
}
