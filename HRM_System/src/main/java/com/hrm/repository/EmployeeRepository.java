
package com.hrm.repository;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.hrm.enums.EmploymentStatus;
import com.hrm.model.Employee;

import jakarta.persistence.LockModeType;

/**
 * Repository quản lý dữ liệu hồ sơ nhân viên ({@link Employee}).
 * Đánh dấu {@link Repository} để Spring quản lý bean truy cập dữ liệu và kế thừa {@link JpaRepository} cho thao tác CRUD, tìm kiếm và khóa bản ghi.
 */
@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    /**
     * Chức năng: Tìm kiếm phân trang các nhân viên theo trạng thái làm việc nhưng chưa được cấp tài khoản đăng nhập.
     * Đầu vào: {@code keyword} (từ khóa tìm mã/họ tên), {@code status} (trạng thái làm việc), {@code pageable} (phân trang); dùng {@code @Query} và {@code @Param}.
     * Xử lý & Kết quả: Kiểm tra {@code NOT EXISTS} trong bảng {@code Account}, trả về {@link Page} các {@link Employee} đủ điều kiện tạo tài khoản.
     */
    @Query("""
            SELECT e FROM Employee e
            WHERE e.employmentStatus = :status
              AND (LOWER(e.employeeCode) LIKE :keyword ESCAPE '!' OR LOWER(e.fullName) LIKE :keyword ESCAPE '!')
              AND NOT EXISTS (SELECT a.accountId FROM Account a WHERE a.employeeId = e.employeeId)
            """)
    Page<Employee> findWithoutAccount(@Param("keyword") String keyword,
            @Param("status") EmploymentStatus status, Pageable pageable);

    /**
     * Chức năng: Kiểm tra mã nhân viên đã tồn tại trong cơ sở dữ liệu hay chưa.
     * Đầu vào: {@code employeeCode} (mã nhân viên cần kiểm tra tính duy nhất).
     * Xử lý & Kết quả: Spring Data JPA tự sinh câu lệnh đếm/tồn tại, trả về {@code true} nếu mã đã được sử dụng.
     */
    // Kiem tra ma nhan vien da ton tai hay chua
    boolean existsByEmployeeCode(String employeeCode);

    /**
     * Chức năng: Kiểm tra một nhân viên có tồn tại với trạng thái làm việc chỉ định hay không.
     * Đầu vào: {@code employeeId} (mã nhân viên), {@code employmentStatus} (trạng thái làm việc như đang làm, đã nghỉ).
     * Xử lý & Kết quả: Truy vấn tự động từ tên hàm và trả về {@code boolean}.
     */
    // Kiem tra nhan vien theo ID va trang thai lam viec
    boolean existsByEmployeeIdAndEmploymentStatus(
            Long employeeId,
            EmploymentStatus employmentStatus);

    /**
     * Chức năng: Lấy danh sách tất cả nhân viên kèm toàn bộ lịch sử phân công công tác.
     * Đầu vào: Không có; dùng {@code @Query} với {@code LEFT JOIN FETCH} qua phân công, phòng ban và chức vụ.
     * Xử lý & Kết quả: Loại bỏ trùng lặp bằng {@code DISTINCT} và trả về danh sách {@link Employee} đầy đủ quan hệ.
     */
    // Lay tat ca nhan vien kem lich su phan cong
    @Query("""
            SELECT DISTINCT e FROM Employee e
            LEFT JOIN FETCH e.assignments a
            LEFT JOIN FETCH a.department
            LEFT JOIN FETCH a.position
            """)
    List<Employee> findAllWithAssignments();

    /**
     * Chức năng: Lấy thông tin chi tiết một nhân viên theo ID kèm toàn bộ lịch sử phân công của nhân viên đó.
     * Đầu vào: {@code employeeId} (mã nhân viên), truyền qua {@code @Param}.
     * Xử lý & Kết quả: Dùng {@code @Query} với {@code LEFT JOIN FETCH}, trả về {@link Optional} chứa {@link Employee} nếu tồn tại.
     */
    // Lay nhan vien theo ID kem lich su phan cong
    @Query("""
            SELECT DISTINCT e FROM Employee e
            LEFT JOIN FETCH e.assignments a
            LEFT JOIN FETCH a.department
            LEFT JOIN FETCH a.position
            WHERE e.employeeId = :employeeId
            """)
    Optional<Employee> findByIdWithAssignments(
            @Param("employeeId") Long employeeId);

    /**
     * Chức năng: Lấy danh sách nhân viên kèm các phân công hiện hành (chưa có ngày kết thúc) hoặc nhân viên chưa phân công.
     * Đầu vào: Không có; dùng {@code @Query} với {@code LEFT JOIN FETCH}.
     * Xử lý & Kết quả: Lọc {@code effectiveTo IS NULL OR a IS NULL}, trả về danh sách {@link Employee} phục vụ hiển thị hiện trạng nhân sự.
     */
    // Lay danh sach nhan vien kem phan cong chua co ngay ket thuc
    @Query("""
            SELECT DISTINCT e FROM Employee e
            LEFT JOIN FETCH e.assignments a
            LEFT JOIN FETCH a.department
            LEFT JOIN FETCH a.position
            WHERE a.effectiveTo IS NULL OR a IS NULL
            """)
    List<Employee> findAllWithCurrentAssignments();

    /**
     * Chức năng: Lấy bản ghi nhân viên theo ID và khóa ghi bi quan để tránh xung đột khi cập nhật đồng thời.
     * Đầu vào: {@code id} (mã nhân viên qua {@code @Param}); dùng {@code @Lock(LockModeType.PESSIMISTIC_WRITE)} và {@code @Query}.
     * Xử lý & Kết quả: Giữ khóa dòng dữ liệu trong suốt transaction, trả về {@link Optional} {@link Employee}.
     */
    // Khoa ban ghi nhan vien khi cap nhat
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Employee e WHERE e.employeeId = :id")
    Optional<Employee> findByIdForUpdate(@Param("id") Long id);

    /**
     * Chức năng: Lấy danh sách nhân viên có thời gian làm việc giao với khoảng ngày chỉ định (phục vụ tổng hợp công/lương kỳ).
     * Đầu vào: {@code from} (ngày bắt đầu kỳ), {@code to} (ngày kết thúc kỳ), truyền qua {@code @Param}.
     * Xử lý & Kết quả: Dùng {@code @Query} kiểm tra {@code hireDate <= :to} và chưa nghỉ việc trước {@code :from}, trả về danh sách {@link Employee} sắp theo ID.
     */
    @Query("""
            select e from Employee e
            where e.hireDate <= :to
              and (e.terminationDate is null or e.terminationDate >= :from)
            order by e.employeeId
            """)
    List<Employee> findEmployedDuring(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /**
     * Chức năng: Tìm kiếm và phân trang nhân viên theo từ khóa, trạng thái, phòng ban, chức vụ tại một mốc ngày hiệu lực.
     * Đầu vào: {@code keyword}, {@code status}, {@code departmentId}, {@code positionId}, {@code asOf}, {@code pageable}; dùng {@code @Query} kèm {@code countQuery} và {@code @Param}.
     * Xử lý & Kết quả: Nếu có lọc phòng ban/chức vụ thì đối chiếu phân công hiệu lực tại {@code asOf} bằng subquery {@code EXISTS}, trả về {@link Page} {@link Employee}.
     */
    // Tim kiem nhan vien co loc theo trang thai,
    // phong ban, chuc vu va thoi diem hieu luc
    @Query(value = """
            SELECT e
            FROM Employee e
            WHERE (
                LOWER(e.fullName) LIKE :keyword
                OR LOWER(e.employeeCode) LIKE :keyword
            )
            AND (:status IS NULL OR e.employmentStatus = :status)
            AND (
                (:departmentId IS NULL AND :positionId IS NULL)
                OR EXISTS (
                    SELECT a.assignmentId
                    FROM EmployeeAssignment a
                    WHERE a.employee = e
                    AND a.effectiveFrom <= :asOf
                    AND (a.effectiveTo IS NULL OR a.effectiveTo > :asOf)
                    AND (:departmentId IS NULL OR a.department.departmentId = :departmentId)
                    AND (:positionId IS NULL OR a.position.positionId = :positionId)
                )
            )
            """, countQuery = """
            SELECT COUNT(e)
            FROM Employee e
            WHERE (
                LOWER(e.fullName) LIKE :keyword
                OR LOWER(e.employeeCode) LIKE :keyword
            )
            AND (:status IS NULL OR e.employmentStatus = :status)
            AND (
                (:departmentId IS NULL AND :positionId IS NULL)
                OR EXISTS (
                    SELECT a.assignmentId
                    FROM EmployeeAssignment a
                    WHERE a.employee = e
                    AND a.effectiveFrom <= :asOf
                    AND (a.effectiveTo IS NULL OR a.effectiveTo > :asOf)
                    AND (:departmentId IS NULL OR a.department.departmentId = :departmentId)
                    AND (:positionId IS NULL OR a.position.positionId = :positionId)
                )
            )
            """)
    Page<Employee> searchEmployees(
            @Param("keyword") String keyword,
            @Param("status") EmploymentStatus status,
            @Param("departmentId") Long departmentId,
            @Param("positionId") Long positionId,
            @Param("asOf") LocalDate asOf,
            Pageable pageable);

    /**
     * Chức năng: Tìm kiếm và phân trang nhân viên tương tự {@link #searchEmployees} nhưng giới hạn trong tập nhân viên được cấp quyền xem.
     * Đầu vào: {@code keyword}, {@code status}, {@code departmentId}, {@code positionId}, {@code asOf}, {@code scopeIds} (danh sách ID nhân viên thuộc phạm vi), {@code pageable}; dùng {@code @Query} và {@code @Param}.
     * Xử lý & Kết quả: Ràng buộc thêm {@code e.employeeId IN :scopeIds} để đảm bảo phân quyền dữ liệu theo phòng ban/đơn vị, trả về {@link Page} {@link Employee}.
     */
    @Query(value = """
            SELECT e
            FROM Employee e
            WHERE e.employeeId IN :scopeIds AND (
                LOWER(e.fullName) LIKE :keyword
                OR LOWER(e.employeeCode) LIKE :keyword
            )
            AND (:status IS NULL OR e.employmentStatus = :status)
            AND (
                (:departmentId IS NULL AND :positionId IS NULL)
                OR EXISTS (
                    SELECT a.assignmentId
                    FROM EmployeeAssignment a
                    WHERE a.employee = e
                    AND a.effectiveFrom <= :asOf
                    AND (a.effectiveTo IS NULL OR a.effectiveTo > :asOf)
                    AND (:departmentId IS NULL OR a.department.departmentId = :departmentId)
                    AND (:positionId IS NULL OR a.position.positionId = :positionId)
                )
            )
            """, countQuery = """
            SELECT COUNT(e)
            FROM Employee e
            WHERE e.employeeId IN :scopeIds AND (
                LOWER(e.fullName) LIKE :keyword
                OR LOWER(e.employeeCode) LIKE :keyword
            )
            AND (:status IS NULL OR e.employmentStatus = :status)
            AND (
                (:departmentId IS NULL AND :positionId IS NULL)
                OR EXISTS (
                    SELECT a.assignmentId
                    FROM EmployeeAssignment a
                    WHERE a.employee = e
                    AND a.effectiveFrom <= :asOf
                    AND (a.effectiveTo IS NULL OR a.effectiveTo > :asOf)
                    AND (:departmentId IS NULL OR a.department.departmentId = :departmentId)
                    AND (:positionId IS NULL OR a.position.positionId = :positionId)
                )
            )
            """)
    Page<Employee> searchEmployeesScoped(
            @Param("keyword") String keyword,
            @Param("status") EmploymentStatus status,
            @Param("departmentId") Long departmentId,
            @Param("positionId") Long positionId,
            @Param("asOf") LocalDate asOf,
            @org.springframework.data.repository.query.Param("scopeIds") java.util.Collection<Long> scopeIds, org.springframework.data.domain.Pageable pageable);

    /**
     * Chức năng: Tìm kiếm phân trang nhân viên theo các tiêu chí lọc, mặc định lấy mốc hiệu lực là ngày hiện tại ở Việt Nam.
     * Đầu vào: {@code keyword}, {@code status}, {@code departmentId}, {@code positionId}, {@code pageable}.
     * Xử lý & Kết quả: Phương thức {@code default} xác định ngày hiện tại theo múi giờ {@code Asia/Ho_Chi_Minh} và gọi {@link #searchEmployees(String, EmploymentStatus, Long, Long, LocalDate, Pageable)}.
     */
    // Ham tien ich: mac dinh tim kiem theo ngay hien tai tai Viet Nam
    default Page<Employee> searchEmployees(
            String keyword,
            EmploymentStatus status,
            Long departmentId,
            Long positionId,
            Pageable pageable) {

        LocalDate today = LocalDate.now(
                ZoneId.of("Asia/Ho_Chi_Minh"));

        return searchEmployees(
                keyword,
                status,
                departmentId,
                positionId,
                today,
                pageable);
    }
}
