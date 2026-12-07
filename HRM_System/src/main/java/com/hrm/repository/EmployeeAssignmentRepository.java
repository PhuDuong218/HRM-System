package com.hrm.repository;

import java.util.Collection;
import java.util.List;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.hrm.model.EmployeeAssignment;

/**
 * Repository truy vấn dữ liệu phân công công tác của nhân viên ({@link EmployeeAssignment}).
 * Kế thừa {@link JpaRepository} để quản lý lịch sử điều chuyển, chức vụ, phòng ban theo mốc thời gian hiệu lực.
 */
public interface EmployeeAssignmentRepository
                extends JpaRepository<EmployeeAssignment, Long> {

        /**
         * Chức năng: Tìm danh sách trưởng phòng đang giữ chức tại các phòng ban chỉ định ở một ngày cụ thể.
         * Đầu vào: {@code departmentIds} (tập mã phòng ban), {@code asOf} (ngày xét hiệu lực); dùng {@code @Query} với {@code JOIN FETCH} và {@code @Param}.
         * Xử lý & Kết quả: Lọc phân công có mã chức vụ {@code TRUONG_PHONG} còn hiệu lực tại ngày {@code asOf}, trả về danh sách {@link EmployeeAssignment} kèm thông tin nhân viên, phòng ban, chức vụ.
         */
        @Query("""
                        SELECT a FROM EmployeeAssignment a
                        JOIN FETCH a.employee JOIN FETCH a.department JOIN FETCH a.position
                        WHERE a.department.departmentId IN :departmentIds AND a.position.positionCode='TRUONG_PHONG'
                          AND a.effectiveFrom<=:asOf AND (a.effectiveTo IS NULL OR a.effectiveTo>:asOf)
                        """)
        List<EmployeeAssignment> findHeadsAt(@Param("departmentIds") Collection<Long> departmentIds,
                        @Param("asOf") java.time.LocalDate asOf);

        /**
         * Chức năng: Lấy toàn bộ bản ghi phân công công tác trong hệ thống kèm thông tin chi tiết.
         * Đầu vào: Không có; dùng {@code @Query} với {@code JOIN FETCH} để tải sẵn nhân viên, phòng ban và chức vụ.
         * Xử lý & Kết quả: Sắp xếp theo mã nhân viên tăng dần và ngày hiệu lực giảm dần, trả về danh sách {@link EmployeeAssignment}.
         */
        @Query("""
                        SELECT ea
                        FROM EmployeeAssignment ea
                        JOIN FETCH ea.employee
                        JOIN FETCH ea.department
                        JOIN FETCH ea.position
                        ORDER BY ea.employee.employeeId, ea.effectiveFrom DESC
                        """)
        List<EmployeeAssignment> findAllWithDetails();

        /**
         * Chức năng: Lấy toàn bộ lịch sử phân công công tác của một nhân viên theo thứ tự mới nhất trước.
         * Đầu vào: {@code employeeId} (mã nhân viên cần tra cứu), truyền qua {@code @Param}.
         * Xử lý & Kết quả: Truy vấn bằng {@code @Query} kèm {@code JOIN FETCH}, sắp xếp theo {@code effectiveFrom} và {@code assignmentId} giảm dần, trả về danh sách {@link EmployeeAssignment}.
         */
        @Query("""
                        SELECT ea
                        FROM EmployeeAssignment ea
                        JOIN FETCH ea.employee
                        JOIN FETCH ea.department
                        JOIN FETCH ea.position
                        WHERE ea.employee.employeeId = :employeeId
                        ORDER BY ea.effectiveFrom DESC, ea.assignmentId DESC
                        """)
        List<EmployeeAssignment> findHistoryByEmployeeId(
                        @Param("employeeId") Long employeeId);

        /**
         * Chức năng: Lấy các phân công đang còn hiệu lực của một nhân viên tại mốc ngày xác định.
         * Đầu vào: {@code employeeId} (mã nhân viên), {@code asOf} (ngày kiểm tra hiệu lực), truyền qua {@code @Param}.
         * Xử lý & Kết quả: Kiểm tra điều kiện {@code effectiveFrom <= asOf} và chưa hết hạn ({@code effectiveTo} rỗng hoặc sau {@code asOf}), trả về danh sách {@link EmployeeAssignment}.
         */
        @Query("""
                        SELECT ea
                        FROM EmployeeAssignment ea
                        JOIN FETCH ea.employee
                        JOIN FETCH ea.department
                        JOIN FETCH ea.position
                        WHERE ea.employee.employeeId = :employeeId
                        AND ea.effectiveFrom <= :asOf
                        AND (
                            ea.effectiveTo IS NULL
                            OR ea.effectiveTo > :asOf
                        )
                        """)
        List<EmployeeAssignment> findCurrentAssignments(
                        @Param("employeeId") Long employeeId,
                        @Param("asOf") LocalDate asOf);

        /**
         * Chức năng: Lấy hàng loạt phân công đang hiệu lực của nhiều nhân viên tại cùng một mốc ngày.
         * Đầu vào: {@code employeeIds} (tập mã nhân viên), {@code asOf} (ngày xét hiệu lực), truyền qua {@code @Param}.
         * Xử lý & Kết quả: Dùng {@code @Query} tải sẵn phòng ban và chức vụ cho các nhân viên trong danh sách, trả về danh sách {@link EmployeeAssignment}.
         */
        @Query("""
        SELECT a
        FROM EmployeeAssignment a
        JOIN FETCH a.department
        JOIN FETCH a.position
        WHERE a.employee.employeeId IN :employeeIds
        AND a.effectiveFrom <= :asOf
        AND (
            a.effectiveTo IS NULL
            OR a.effectiveTo > :asOf
        )
        """)
List<EmployeeAssignment> findCurrentByEmployeeIds(
        @Param("employeeIds") Collection<Long> employeeIds,
        @Param("asOf") LocalDate asOf);

        /**
         * Chức năng: Truy vấn phân trang toàn bộ lịch sử phân công công tác kèm chi tiết nhân viên, phòng ban, chức vụ.
         * Đầu vào: {@code pageable} (thông tin phân trang và sắp xếp); dùng {@code @Query} tách riêng {@code countQuery} để đếm tổng chính xác.
         * Xử lý & Kết quả: Thực thi truy vấn có {@code JOIN FETCH} và trả về {@link Page} chứa các {@link EmployeeAssignment}.
         */
        // Phân trang toàn bộ lịch sử phân công
        @Query(value = """
                        SELECT ea
                        FROM EmployeeAssignment ea
                        JOIN FETCH ea.employee
                        JOIN FETCH ea.department
                        JOIN FETCH ea.position
                        """, countQuery = """
                        SELECT COUNT(ea)
                        FROM EmployeeAssignment ea
                        """)
        Page<EmployeeAssignment> findAllPagedWithDetails(
                        Pageable pageable);

        /**
         * Chức năng: Truy vấn phân trang lịch sử phân công công tác của một nhân viên cụ thể.
         * Đầu vào: {@code employeeId} (mã nhân viên qua {@code @Param}), {@code pageable} (cấu hình trang); dùng {@code @Query} với {@code countQuery}.
         * Xử lý & Kết quả: Tải chi tiết phòng ban, chức vụ và trả về {@link Page} các bản ghi {@link EmployeeAssignment} của nhân viên đó.
         */
        // Phân trang lịch sử của một nhân viên
        @Query(value = """
                        SELECT ea
                        FROM EmployeeAssignment ea
                        JOIN FETCH ea.employee
                        JOIN FETCH ea.department
                        JOIN FETCH ea.position
                        WHERE ea.employee.employeeId = :employeeId
                        """, countQuery = """
                        SELECT COUNT(ea)
                        FROM EmployeeAssignment ea
                        WHERE ea.employee.employeeId = :employeeId
                        """)
        Page<EmployeeAssignment> findHistoryPagedByEmployeeId(
                        @Param("employeeId") Long employeeId,
                        Pageable pageable);

        /**
         * Chức năng: Lấy các phân công đang có hiệu lực của một nhân viên tại ngày hiện tại theo múi giờ Việt Nam.
         * Đầu vào: {@code employeeId} (mã nhân viên cần kiểm tra).
         * Xử lý & Kết quả: Phương thức {@code default} lấy ngày hiện tại theo {@code Asia/Ho_Chi_Minh} rồi gọi lại {@link #findCurrentAssignments(Long, LocalDate)}.
         */
        default List<EmployeeAssignment> findCurrentAssignments(
        Long employeeId) {

    return findCurrentAssignments(
            employeeId,
            LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
}

/**
 * Chức năng: Lấy các phân công đang có hiệu lực của nhiều nhân viên tại ngày hiện tại theo múi giờ Việt Nam.
 * Đầu vào: {@code employeeIds} (danh sách mã nhân viên).
 * Xử lý & Kết quả: Phương thức {@code default} lấy ngày hiện tại theo {@code Asia/Ho_Chi_Minh} và ủy quyền cho {@link #findCurrentByEmployeeIds(Collection, LocalDate)}.
 */
default List<EmployeeAssignment> findCurrentByEmployeeIds(
        Collection<Long> employeeIds) {

    return findCurrentByEmployeeIds(
            employeeIds,
            LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
}
    /**
     * Chức năng: Truy vấn phân trang các phân công trong phạm vi nhân viên và phòng ban được phép xem (phân quyền dữ liệu).
     * Đầu vào: {@code ids} (tập mã nhân viên), {@code departments} (tập mã phòng ban), {@code pageable} (phân trang); dùng {@code @Query} kèm {@code countQuery} và {@code @Param}.
     * Xử lý & Kết quả: Lọc giao của tập nhân viên và phòng ban được cấp quyền, trả về {@link Page} {@link EmployeeAssignment}.
     */
    @Query(value="SELECT a FROM EmployeeAssignment a JOIN FETCH a.employee JOIN FETCH a.department JOIN FETCH a.position WHERE a.employee.employeeId IN :ids AND a.department.departmentId IN :departments",countQuery="SELECT COUNT(a) FROM EmployeeAssignment a WHERE a.employee.employeeId IN :ids AND a.department.departmentId IN :departments")
    Page<EmployeeAssignment> findScoped(@Param("ids") Collection<Long> ids,@Param("departments") Collection<Long> departments,Pageable pageable);

    /**
     * Chức năng: Truy vấn phân trang lịch sử phân công của một nhân viên nhưng giới hạn trong các phòng ban thuộc phạm vi quản lý.
     * Đầu vào: {@code employeeId} (mã nhân viên), {@code departments} (tập mã phòng ban được phép xem), {@code pageable} (phân trang); dùng {@code @Query} và {@code @Param}.
     * Xử lý & Kết quả: Lọc theo nhân viên và phòng ban cho phép, trả về {@link Page} {@link EmployeeAssignment}.
     */
    @Query(value="SELECT a FROM EmployeeAssignment a JOIN FETCH a.employee JOIN FETCH a.department JOIN FETCH a.position WHERE a.employee.employeeId=:employeeId AND a.department.departmentId IN :departments",countQuery="SELECT COUNT(a) FROM EmployeeAssignment a WHERE a.employee.employeeId=:employeeId AND a.department.departmentId IN :departments")
    Page<EmployeeAssignment> findHistoryScoped(@Param("employeeId") Long employeeId,@Param("departments") Collection<Long> departments,Pageable pageable);
    /**
     * Chức năng: Lấy các phân công bắt đầu trước hoặc đúng ngày nghỉ việc của danh sách nhân viên.
     * Đầu vào: {@code ids} (danh sách mã nhân viên), truyền qua {@code @Param}.
     * Xử lý & Kết quả: Dùng {@code @Query} kiểm tra {@code effectiveFrom <= terminationDate} để phục vụ tính công/lương hoặc quyết toán thôi việc, trả về danh sách {@link EmployeeAssignment}.
     */
    @org.springframework.data.jpa.repository.Query("""
        select a from EmployeeAssignment a
        join fetch a.employee e join fetch a.department join fetch a.position
        where e.employeeId in :ids and a.effectiveFrom <= e.terminationDate
        """)
    List<EmployeeAssignment> findAssignmentsBeforeTermination(
        @org.springframework.data.repository.query.Param("ids") List<Long> ids);
}
