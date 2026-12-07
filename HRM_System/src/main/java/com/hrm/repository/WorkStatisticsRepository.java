
package com.hrm.repository;

import com.hrm.model.AttendanceRecord;
import com.hrm.repository.projection.OvertimeIntervalRow;
import com.hrm.repository.projection.WorkIntervalRow;
import com.hrm.repository.projection.WorkStatisticsRow;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repository thống kê chấm công, nghỉ phép và tăng ca (OT) phục vụ báo cáo tổng hợp và dashboard HRM.
 * Thực thi các câu lệnh SQL thuần (Native Query) trên bảng {@code attendance_records}, {@code employee_requests} và {@code overtime_requests}.
 */
public interface WorkStatisticsRepository
    extends JpaRepository<AttendanceRecord, Long> {

  /**
   * Chức năng: Thống kê tổng hợp chấm công (ngày đi làm/vắng hợp lệ), đơn nghỉ phép đã duyệt (không bị rút) và tăng ca đã xác nhận trong khoảng thời gian.
   * Đầu vào / Annotation: {@code @Query(nativeQuery = true)} sử dụng các subquery tính toán ngày công, giờ nghỉ phép cắt theo biên ngày và số giờ OT thực tế từ {@code @Param("fromDate")} đến {@code @Param("toDate")}.
   * Kết quả: {@link Optional} chứa {@link WorkStatisticsRow} với đầy đủ các chỉ số công, phép và OT.
   */
  // Query tong hop hien co cua nhanh Nhi
  @Query(value = """
      select
        (select count(ar.attendance_id)
           from attendance_records ar
          where ar.work_date between :fromDate and :toDate
            and ar.invalidated_at IS NULL
            and ar.verification_status = 'DA_XAC_NHAN'
            and ar.attendance_result = 'DI_LAM') as confirmedWorkDays,
        (select count(ar.attendance_id)
           from attendance_records ar
          where ar.work_date between :fromDate and :toDate
            and ar.invalidated_at IS NULL
            and ar.verification_status = 'DA_XAC_NHAN'
            and ar.attendance_result = 'VANG') as confirmedAbsentDays,
        (select count(distinct er.request_id)
           from employee_requests er
           join leave_request_details ld on ld.request_id = er.request_id
          where er.request_type = 'NGHI_PHEP'
            and er.status = 'DA_DUYET' and not exists(select 1 from employee_request_withdrawals w where w.request_id=er.request_id)
            and ld.leave_start < dateadd(day, 1, :toDate)
            and ld.leave_end >= :fromDate) as approvedLeaveRequests,
        (select coalesce(sum(cast(datediff(minute,
                          case when ld.leave_start < :fromDate
                               then cast(:fromDate as datetime2) else ld.leave_start end,
                          case when ld.leave_end >= dateadd(day, 1, :toDate)
                               then dateadd(day, 1, cast(:toDate as datetime2)) else ld.leave_end end) as decimal(19,4))) / 60, 0)
           from employee_requests er
           join leave_request_details ld on ld.request_id = er.request_id
          where er.request_type = 'NGHI_PHEP'
            and er.status = 'DA_DUYET' and not exists(select 1 from employee_request_withdrawals w where w.request_id=er.request_id)
            and ld.leave_start < dateadd(day, 1, :toDate)
            and ld.leave_end >= :fromDate) as approvedLeaveHours,
        (select count(orq.overtime_id)
           from overtime_requests orq
          where orq.status = 'DA_DUYET'
            and orq.confirmed_by is not null
            and orq.confirmed_at is not null
            and cast(orq.actual_start as date) <= :toDate
            and cast(orq.actual_end as date) >= :fromDate) as approvedOvertimeRequests,
        (select coalesce(sum(cast(datediff(minute, orq.actual_start, orq.actual_end)
                          - orq.actual_break_minutes as decimal(19,4))) / 60, 0)
           from overtime_requests orq
          where orq.status = 'DA_DUYET'
            and orq.confirmed_by is not null
            and orq.confirmed_at is not null
            and cast(orq.actual_start as date) >= :fromDate
            and cast(orq.actual_end as date) <= :toDate
            and cast(orq.actual_start as date) = cast(orq.actual_end as date)) as approvedOvertimeHours
      """, nativeQuery = true)
  Optional<WorkStatisticsRow> summarize(
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate);

  /**
   * Chức năng: Thống kê nhanh số ngày đi làm và số ngày vắng đã xác nhận trong khoảng thời gian (không lọc cột {@code invalidated_at}).
   * Đầu vào / Annotation: {@code @Query(nativeQuery = true)} nhận {@code @Param("fromDate")} và {@code @Param("toDate")}.
   * Kết quả: {@link Optional} chứa {@link WorkStatisticsRow} gồm {@code confirmedWorkDays} và {@code confirmedAbsentDays}.
   */
  // Query thong ke attendance cua nhanh main
  @Query(value = """
      select
        coalesce(sum(cast(case when ar.attendance_result = 'DI_LAM'
            then 1 else 0 end as bigint)), 0) as confirmedWorkDays,
        coalesce(sum(cast(case when ar.attendance_result = 'VANG'
            then 1 else 0 end as bigint)), 0) as confirmedAbsentDays
      from attendance_records ar
      where ar.work_date between :fromDate and :toDate
        and ar.verification_status = 'DA_XAC_NHAN'
        and ar.confirmed_by is not null
        and ar.confirmed_at is not null
      """, nativeQuery = true)
  Optional<WorkStatisticsRow> summarizeAttendance(
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate);

  /**
   * Chức năng: Kiểm tra cột {@code invalidated_at} có tồn tại trong bảng {@code dbo.attendance_records} hay không (tương thích schema DB).
   * Đầu vào / Annotation: {@code @Query(nativeQuery = true)} gọi hàm SQL Server {@code COL_LENGTH}.
   * Kết quả: Độ dài byte của cột nếu tồn tại, hoặc {@code null} nếu schema chưa có cột này.
   */
  @Query(value = "SELECT COL_LENGTH('dbo.attendance_records', 'invalidated_at')", nativeQuery = true)
  Integer attendanceInvalidationColumnLength();

  /**
   * Chức năng: Thống kê số ngày đi làm và số ngày vắng đã xác nhận và còn hiệu lực ({@code invalidated_at is null}).
   * Đầu vào / Annotation: {@code @Query(nativeQuery = true)} lọc các bản ghi chấm công hợp lệ từ {@code @Param("fromDate")} đến {@code @Param("toDate")}.
   * Kết quả: {@link Optional} chứa {@link WorkStatisticsRow} với số ngày công và ngày vắng chính xác.
   */
  @Query(value = """
      select
        coalesce(sum(cast(case when ar.attendance_result = 'DI_LAM' then 1 else 0 end as bigint)), 0) as confirmedWorkDays,
        coalesce(sum(cast(case when ar.attendance_result = 'VANG' then 1 else 0 end as bigint)), 0) as confirmedAbsentDays
      from attendance_records ar
      where ar.work_date between :fromDate and :toDate
        and ar.verification_status = 'DA_XAC_NHAN'
        and ar.confirmed_by is not null and ar.confirmed_at is not null
        and ar.invalidated_at is null
      """, nativeQuery = true)
  Optional<WorkStatisticsRow> summarizeValidAttendance(
      @Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate);

  /**
   * Chức năng: Lấy danh sách các khoảng thời gian nghỉ phép đã duyệt (chưa bị hủy/rút đơn) giao với khung thời gian thống kê.
   * Đầu vào / Annotation: {@code @Query(nativeQuery = true)} nhận biên {@code @Param("startInclusive")} (bao gồm) và {@code @Param("endExclusive")} (không bao gồm).
   * Kết quả: Danh sách {@link WorkIntervalRow} để tầng Service xử lý ghép khoảng trùng và tính tổng giờ nghỉ.
   */
  // Lay cac khoang nghi phep duoc duyet
  @Query(value = """
      select ld.leave_start as startsAt,
             ld.leave_end as endsAt
      from employee_requests er
      join leave_request_details ld
        on ld.request_id = er.request_id
      where er.request_type = 'NGHI_PHEP'
        and er.status = 'DA_DUYET' and not exists(select 1 from employee_request_withdrawals w where w.request_id=er.request_id)
        and ld.leave_end > ld.leave_start
        and ld.leave_start < :endExclusive
        and ld.leave_end > :startInclusive
      """, nativeQuery = true)
  List<WorkIntervalRow> findApprovedLeaveIntervals(
      @Param("startInclusive") LocalDateTime startInclusive,
      @Param("endExclusive") LocalDateTime endExclusive);

  /**
   * Chức năng: Lấy danh sách các khoảng thời gian tăng ca (OT) đã được duyệt và xác nhận thực tế giao với khung thời gian cần xét.
   * Đầu vào / Annotation: {@code @Query(nativeQuery = true)} nhận {@code @Param("startInclusive")} và {@code @Param("endExclusive")}.
   * Kết quả: Danh sách {@link OvertimeIntervalRow} gồm thời điểm bắt đầu, kết thúc và số phút nghỉ giữa ca OT.
   */
  // Lay cac khoang OT da xac nhan
  @Query(value = """
      select orq.actual_start as startsAt,
             orq.actual_end as endsAt,
             orq.actual_break_minutes as breakMinutes
      from overtime_requests orq
      where orq.status = 'DA_DUYET'
        and orq.confirmed_by is not null
        and orq.confirmed_at is not null
        and orq.actual_end > orq.actual_start
        and orq.actual_start < :endExclusive
        and orq.actual_end > :startInclusive
      """, nativeQuery = true)
  List<OvertimeIntervalRow> findConfirmedOvertimeIntervals(
      @Param("startInclusive") LocalDateTime startInclusive,
      @Param("endExclusive") LocalDateTime endExclusive);
}
