
package com.hrm.repository;

import com.hrm.model.Employee;
import com.hrm.repository.projection.EmployeeStatisticsRow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Repository chuyên phục vụ các truy vấn thống kê nhân sự ({@link EmployeeStatisticsRow}) bằng Native SQL.
 * Kế thừa {@link JpaRepository} trên thực thể {@link Employee} để tổng hợp số lượng nhân viên theo phòng ban, chức vụ, trạng thái và trình độ.
 */
public interface EmployeeStatisticsRepository
        extends JpaRepository<Employee, Long> {

    /**
     * Chức năng: Thống kê số lượng nhân viên theo từng phòng ban tại một mốc ngày xác định.
     * Đầu vào: {@code asOfDate} (ngày xét phân công hiệu lực qua {@code @Param}); dùng {@code @Query} với {@code nativeQuery = true}.
     * Xử lý & Kết quả: Dùng CTE {@code effective_assignments} và {@code ROW_NUMBER()} chọn phân công mới nhất của mỗi nhân viên, nhóm chưa phân công gán nhãn mặc định, trả về danh sách {@link EmployeeStatisticsRow}.
     */
    // Thong ke nhan vien theo phong ban tai ngay duoc chon
    @Query(value = """
            WITH effective_assignments AS (
                SELECT ea.employee_id,
                       ea.department_id,
                       ROW_NUMBER() OVER (
                           PARTITION BY ea.employee_id
                           ORDER BY ea.effective_from DESC,
                                    ea.assignment_id DESC
                       ) AS assignmentRank
                FROM employee_assignments ea
                WHERE ea.effective_from <= :asOfDate
                  AND (
                      ea.effective_to IS NULL
                      OR ea.effective_to > :asOfDate
                  )
            )
            SELECT d.department_id AS groupId,
                   COALESCE(d.department_code, 'CHUA_PHAN_CONG') AS groupCode,
                   COALESCE(d.department_name, N'Chưa có phân công hiệu lực') AS groupName,
                   COUNT(DISTINCT e.employee_id) AS employeeCount
            FROM employees e
            LEFT JOIN effective_assignments ea
                ON ea.employee_id = e.employee_id
               AND ea.assignmentRank = 1
            LEFT JOIN departments d
                ON d.department_id = ea.department_id
            GROUP BY d.department_id,
                     d.department_code,
                     d.department_name
            ORDER BY d.department_name
            """, nativeQuery = true)
    List<EmployeeStatisticsRow> countByDepartment(
            @Param("asOfDate") LocalDate asOfDate);

    /**
     * Chức năng: Thống kê số lượng nhân viên theo phòng ban tại ngày hiện tại theo múi giờ Việt Nam.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Phương thức {@code default} lấy ngày hiện tại theo {@code Asia/Ho_Chi_Minh} rồi gọi {@link #countByDepartment(LocalDate)}.
     */
    // Tuong thich voi Service cu cua Nhi
    default List<EmployeeStatisticsRow> countByDepartment() {
        return countByDepartment(
                LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
    }

    /**
     * Chức năng: Thống kê số lượng nhân viên theo từng chức vụ tại một mốc ngày xác định.
     * Đầu vào: {@code asOfDate} (ngày xét hiệu lực qua {@code @Param}); dùng {@code @Query} với {@code nativeQuery = true}.
     * Xử lý & Kết quả: Dùng CTE và {@code ROW_NUMBER()} lấy phân công hiệu lực mới nhất của từng nhân viên, tổng hợp theo chức vụ và trả về danh sách {@link EmployeeStatisticsRow}.
     */
    // Thong ke nhan vien theo chuc vu tai ngay duoc chon
    @Query(value = """
            WITH effective_assignments AS (
                SELECT ea.employee_id,
                       ea.position_id,
                       ROW_NUMBER() OVER (
                           PARTITION BY ea.employee_id
                           ORDER BY ea.effective_from DESC,
                                    ea.assignment_id DESC
                       ) AS assignmentRank
                FROM employee_assignments ea
                WHERE ea.effective_from <= :asOfDate
                  AND (
                      ea.effective_to IS NULL
                      OR ea.effective_to > :asOfDate
                  )
            )
            SELECT p.position_id AS groupId,
                   COALESCE(p.position_code, 'CHUA_PHAN_CONG') AS groupCode,
                   COALESCE(p.position_name, N'Chưa có phân công hiệu lực') AS groupName,
                   COUNT(DISTINCT e.employee_id) AS employeeCount
            FROM employees e
            LEFT JOIN effective_assignments ea
                ON ea.employee_id = e.employee_id
               AND ea.assignmentRank = 1
            LEFT JOIN positions p
                ON p.position_id = ea.position_id
            GROUP BY p.position_id,
                     p.position_code,
                     p.position_name
            ORDER BY p.position_name
            """, nativeQuery = true)
    List<EmployeeStatisticsRow> countByPosition(
            @Param("asOfDate") LocalDate asOfDate);

    /**
     * Chức năng: Thống kê số lượng nhân viên theo chức vụ tại ngày hiện tại theo múi giờ Việt Nam.
     * Đầu vào: Không có.
     * Xử lý & Kết quả: Phương thức {@code default} lấy ngày hiện tại theo {@code Asia/Ho_Chi_Minh} rồi gọi {@link #countByPosition(LocalDate)}.
     */
    // Tuong thich voi Service cu cua Nhi
    default List<EmployeeStatisticsRow> countByPosition() {
        return countByPosition(
                LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
    }

    /**
     * Chức năng: Thống kê tổng số nhân viên phân nhóm theo trạng thái làm việc (đang làm, thử việc, đã nghỉ...).
     * Đầu vào: Không có; dùng {@code @Query} với {@code nativeQuery = true}.
     * Xử lý & Kết quả: Nhóm bảng {@code employees} theo cột {@code employment_status}, trả về danh sách {@link EmployeeStatisticsRow}.
     */
    // Thong ke theo trang thai lam viec
    @Query(value = """
            SELECT CAST(NULL AS BIGINT) AS groupId,
                   e.employment_status AS groupCode,
                   e.employment_status AS groupName,
                   COUNT(DISTINCT e.employee_id) AS employeeCount
            FROM employees e
            GROUP BY e.employment_status
            ORDER BY e.employment_status
            """, nativeQuery = true)
    List<EmployeeStatisticsRow> countByEmploymentStatus();

    /**
     * Chức năng: Thống kê số lượng nhân viên theo bậc trình độ chuyên môn chính.
     * Đầu vào: Không có; dùng {@code @Query} với {@code nativeQuery = true}.
     * Xử lý & Kết quả: Kết nối bảng nhân viên với bằng cấp chính ({@code is_primary = 1}) và bậc trình độ, trả về danh sách {@link EmployeeStatisticsRow}.
     */
    // Thong ke theo trinh do chuyen mon
    @Query(value = """
            SELECT ql.qualification_level_id AS groupId,
                   ql.level_code AS groupCode,
                   ql.level_name AS groupName,
                   COUNT(DISTINCT e.employee_id) AS employeeCount
            FROM employees e
            JOIN employee_qualifications eq
                ON eq.employee_id = e.employee_id
               AND eq.is_primary = 1
            JOIN qualification_levels ql
                ON ql.qualification_level_id = eq.qualification_level_id
            GROUP BY ql.qualification_level_id,
                     ql.level_code,
                     ql.level_name
            ORDER BY ql.level_name
            """, nativeQuery = true)
    List<EmployeeStatisticsRow> countByQualification();
}
