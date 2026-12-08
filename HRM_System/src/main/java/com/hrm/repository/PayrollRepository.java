
package com.hrm.repository;

import com.hrm.model.PayrollDetail;
import com.hrm.repository.projection.EmployeePayrollLineView;
import com.hrm.repository.projection.EmployeePayslipView;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Repository JPA phục vụ nhân viên tự tra cứu các dòng khoản lương và phiếu lương đã được chốt và công bố chính thức ({@link PayrollDetail}).
 * Kế thừa {@link JpaRepository} với các truy vấn native SQL đối chiếu chặt trạng thái chốt và công bố của đợt lương.
 */
public interface PayrollRepository
    extends JpaRepository<PayrollDetail, Long> {

  /**
   * Chức năng: Truy vấn chi tiết từng dòng thu nhập/khấu trừ đã được công bố chính thức của một nhân viên.
   * Đầu vào: {@code @Param("employeeId")} là ID nhân viên; dùng {@code @Query(nativeQuery = true)}.
   * Xử lý & Kết quả: JOIN {@code payroll_details}, {@code payroll_batches}, {@code payroll_periods}, {@code payroll_lines}, chỉ lấy đợt lương đã chốt ({@code DA_CHOT}), đã khóa và công bố ({@code published_at >= locked_at}), trả về {@code List<EmployeePayrollLineView>}.
   */
  // Lay cac dong luong cua nhan vien da duoc cong bo
  @Query(value = """
      select pd.payroll_detail_id as payrollDetailId,
             pp.period_code as periodCode,
             pp.period_start as periodStart,
             pp.period_end as periodEnd,
             pl.component_code_snapshot as componentCode,
             pl.component_name_snapshot as componentName,
             pl.direction_snapshot as direction,
             pl.quantity as quantity,
             pl.unit_rate as unitRate,
             pl.multiplier as multiplier,
             pl.amount as amount,
             pl.explanation as explanation
      from payroll_details pd
      join payroll_batches pb on pb.batch_id = pd.batch_id
      join payroll_periods pp on pp.period_id = pb.period_id
      join payroll_lines pl on pl.payroll_detail_id = pd.payroll_detail_id
      where pd.employee_id = :employeeId
        and pb.status = 'DA_CHOT'
        and pb.locked_by is not null
        and pb.locked_at is not null
        and pb.published_by is not null
        and pb.published_at is not null
        and pb.published_at >= pb.locked_at
      order by pp.period_end desc,
               pb.version_no desc,
               pd.payroll_detail_id,
               pl.line_no
      """, nativeQuery = true)
  List<EmployeePayrollLineView> findPublishedSalaryLines(
      @Param("employeeId") Long employeeId);

  /**
   * Chức năng: Truy vấn danh sách phiếu lương ({@code payslips}) đã phát hành và công bố chính thức cho một nhân viên.
   * Đầu vào: {@code @Param("employeeId")} là ID nhân viên; dùng {@code @Query(nativeQuery = true)}.
   * Xử lý & Kết quả: JOIN từ {@code payslips} sang {@code payroll_details}, {@code payroll_batches}, {@code payroll_periods} với điều kiện đã chốt và công bố hợp lệ, sắp xếp mới nhất trước, trả về {@code List<EmployeePayslipView>}.
   */
  // Lay danh sach phieu luong da duoc cong bo
  @Query(value = """
      select ps.payslip_id as payslipId,
             ps.payroll_detail_id as payrollDetailId,
             ps.payslip_number as payslipNumber,
             ps.issued_at as issuedAt,
             ps.file_reference as fileReference,
             pp.period_code as periodCode,
             pp.period_start as periodStart,
             pp.period_end as periodEnd
      from payslips ps
      join payroll_details pd on pd.payroll_detail_id = ps.payroll_detail_id
      join payroll_batches pb on pb.batch_id = pd.batch_id
      join payroll_periods pp on pp.period_id = pb.period_id
      where pd.employee_id = :employeeId
        and pb.status = 'DA_CHOT'
        and pb.locked_by is not null
        and pb.locked_at is not null
        and pb.published_by is not null
        and pb.published_at is not null
        and pb.published_at >= pb.locked_at
      order by pp.period_end desc,
               pb.version_no desc,
               ps.payslip_id desc
      """, nativeQuery = true)
  List<EmployeePayslipView> findPublishedPayslips(
      @Param("employeeId") Long employeeId);
}
