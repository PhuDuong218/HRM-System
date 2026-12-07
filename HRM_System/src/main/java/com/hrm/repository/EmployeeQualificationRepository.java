package com.hrm.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.hrm.model.EmployeeQualification;

/**
 * Repository truy vấn thông tin trình độ chuyên môn, bằng cấp của nhân viên ({@link EmployeeQualification}).
 * Kế thừa {@link JpaRepository} và chỉ lấy các bản ghi chưa bị xóa mềm ({@code isDeleted = false} hoặc {@code NULL}).
 */
public interface EmployeeQualificationRepository extends JpaRepository<EmployeeQualification, Long> {
 /**
  * Chức năng: Lấy tất cả bằng cấp/trình độ chưa bị xóa mềm kèm thông tin nhân viên và bậc trình độ.
  * Đầu vào: Không có; dùng {@code @Query} với {@code JOIN FETCH}.
  * Xử lý & Kết quả: Lọc bản ghi hợp lệ ({@code isDeleted = false} hoặc {@code NULL}), sắp xếp mới nhất trước và trả về danh sách {@link EmployeeQualification}.
  */
 @Query("SELECT q FROM EmployeeQualification q JOIN FETCH q.employee JOIN FETCH q.qualificationLevel WHERE q.isDeleted = false OR q.isDeleted IS NULL ORDER BY q.employeeQualificationId DESC")
 List<EmployeeQualification> findAllVisibleWithDetails();


       /**
        * Chức năng: Lấy danh sách bằng cấp còn hiệu lực của một nhân viên kèm bậc trình độ tương ứng.
        * Đầu vào: {@code employeeId} (mã nhân viên), truyền qua {@code @Param}.
        * Xử lý & Kết quả: Dùng {@code @Query} ưu tiên sắp xếp bằng cấp chính ({@code isPrimary DESC}) lên đầu rồi đến mới nhất, trả về danh sách {@link EmployeeQualification}.
        */
       @Query("SELECT q FROM EmployeeQualification q JOIN FETCH q.qualificationLevel " +
                     "WHERE q.employee.employeeId = :employeeId AND (q.isDeleted = false OR q.isDeleted IS NULL) " +
                     "ORDER BY q.isPrimary DESC, q.employeeQualificationId DESC")
       List<EmployeeQualification> findAllByEmployeeWithLevel(@Param("employeeId") Long employeeId);

       /**
        * Chức năng: Tìm chi tiết một bản ghi bằng cấp chưa bị xóa mềm theo ID kèm thông tin bậc trình độ.
        * Đầu vào: {@code id} (mã bản ghi trình độ nhân viên), truyền qua {@code @Param}.
        * Xử lý & Kết quả: Dùng {@code @Query} với {@code JOIN FETCH}, trả về {@link Optional} chứa {@link EmployeeQualification} nếu tồn tại.
        */
       @Query("SELECT q FROM EmployeeQualification q JOIN FETCH q.qualificationLevel " +
                     "WHERE q.employeeQualificationId = :id AND (q.isDeleted = false OR q.isDeleted IS NULL)")
       Optional<EmployeeQualification> findByIdWithLevel(@Param("id") Long id);

       /**
        * Chức năng: Lấy bằng cấp chính (cao nhất/đại diện) đang còn hiệu lực của một nhân viên.
        * Đầu vào: {@code employeeId} (mã nhân viên), truyền qua {@code @Param}.
        * Xử lý & Kết quả: Dùng {@code @Query} lọc điều kiện {@code isPrimary = true} và chưa xóa mềm, trả về {@link Optional} {@link EmployeeQualification}.
        */
       @Query("SELECT q FROM EmployeeQualification q " +
                     "WHERE q.employee.employeeId = :employeeId AND q.isPrimary = true AND (q.isDeleted = false OR q.isDeleted IS NULL)")
       Optional<EmployeeQualification> findPrimaryByEmployeeId(@Param("employeeId") Long employeeId);

       /**
        * Chức năng: Truy vấn phân trang danh sách bằng cấp chưa bị xóa mềm của một nhân viên.
        * Đầu vào: {@code employeeId} (mã nhân viên qua {@code @Param}), {@code pageable} (cấu hình trang); dùng {@code @Query} tách {@code countQuery}.
        * Xử lý & Kết quả: Tải sẵn bậc trình độ qua {@code JOIN FETCH} và trả về {@link Page} các {@link EmployeeQualification}.
        */
       @Query(value = """
                     SELECT q
                     FROM EmployeeQualification q
                     JOIN FETCH q.qualificationLevel
                     WHERE q.employee.employeeId = :employeeId
                     AND (q.isDeleted = false OR q.isDeleted IS NULL)
                     """, countQuery = """
                     SELECT COUNT(q)
                     FROM EmployeeQualification q
                     WHERE q.employee.employeeId = :employeeId
                     AND (q.isDeleted = false OR q.isDeleted IS NULL)
                     """)
       Page<EmployeeQualification> findPagedByEmployeeId(
                     @Param("employeeId") Long employeeId,
                     Pageable pageable);

}
