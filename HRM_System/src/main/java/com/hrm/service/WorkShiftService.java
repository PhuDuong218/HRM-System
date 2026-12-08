package com.hrm.service;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.hrm.security.AuthenticatedAccount;
import static com.hrm.dto.WorkTimeDTOs.*;

/**
 * Service quản lý danh mục ca làm việc mẫu (tra cứu, tạo, cập nhật và ngừng hoạt động ca).
 * Sử dụng JdbcTemplate thao tác bảng dbo.work_shifts kết hợp kiểm tra quyền qua WorkShiftPermissionService.
 * Annotation @Service đánh dấu bean xử lý nghiệp vụ trong Spring Container.
 */
@Service
public class WorkShiftService {
  private final JdbcTemplate db;
  private final WorkShiftPermissionService permissions;

  /**
   * Khởi tạo WorkShiftService với JdbcTemplate và dịch vụ kiểm tra quyền quản lý ca.
   */
  public WorkShiftService(JdbcTemplate db, WorkShiftPermissionService permissions) {
    this.db = db;
    this.permissions = permissions;
  }

  // Ánh xạ dữ liệu từng dòng bảng dbo.work_shifts sang DTO ShiftView
  private static final RowMapper<ShiftView> MAPPER = (r, n) -> new ShiftView(
      r.getLong("shift_id"), r.getString("shift_code"), r.getString("shift_name"),
      r.getTime("start_time").toLocalTime(), r.getTime("end_time").toLocalTime(),
      r.getInt("end_day_offset"), r.getInt("break_minutes"), r.getBoolean("is_active"));

  /**
   * Chức năng: Lấy toàn bộ danh sách ca làm việc mẫu trong hệ thống.
   * Đầu vào: Không có.
   * Xử lý & Kết quả: Truy vấn dbo.work_shifts sắp xếp theo shift_id tăng dần qua JdbcTemplate và trả về List<ShiftView>.
   */
  public List<ShiftView> list() {
    return db.query("SELECT * FROM dbo.work_shifts ORDER BY shift_id", MAPPER);
  }

  /**
   * Chức năng: Lấy thông tin chi tiết một ca làm việc mẫu theo ID.
   * Đầu vào: id (mã ca làm việc).
   * Xử lý & Kết quả: Truy vấn dbo.work_shifts qua JdbcTemplate; trả về ShiftView hoặc ném 404 NOT_FOUND nếu không tồn tại.
   */
  public ShiftView get(long id) {
    return db.query("SELECT * FROM dbo.work_shifts WHERE shift_id=?", MAPPER, id).stream()
        .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ca"));
  }

  /**
   * Chức năng: Kiểm tra tính hợp lệ dữ liệu đầu vào của mẫu ca làm việc.
   * Đầu vào: ShiftInput v chứa mã ca, tên ca, giờ bắt đầu/kết thúc, độ lệch ngày kết thúc và phút nghỉ.
   * Xử lý & Kết quả: Ném IllegalArgumentException nếu thiếu trường bắt buộc, ca qua đêm quá 1 ngày, tổng thời lượng ngoài (0..1440] phút hoặc phút nghỉ không hợp lệ.
   */
  private void validate(ShiftInput v) {
    // Kiểm tra các trường thông tin cơ bản của ca không được null hoặc trống
    if (v == null || v.startTime() == null || v.endTime() == null || v.shiftCode() == null || v.shiftCode().isBlank()
        || v.shiftName() == null || v.shiftName().isBlank())
      throw new IllegalArgumentException("Thiếu mã, tên hoặc thời gian ca");
    // Tính tổng thời lượng ca theo phút (cộng 1440 phút nếu endDayOffset = 1 cho ca qua đêm)
    long mins = Duration.between(v.startTime(), v.endTime()).toMinutes() + 1440L * v.endDayOffset();
    // Giới hạn ca tối đa 24 giờ, chỉ cho phép qua tối đa 1 ngày và phút nghỉ không vượt quá thời lượng ca
    if (v.endDayOffset() < 0 || v.endDayOffset() > 1 || mins <= 0 || mins > 1440 || v.breakMinutes() < 0
        || v.breakMinutes() > mins)
      throw new IllegalArgumentException("Thời lượng ca hoặc phút nghỉ không hợp lệ");
  }

  /**
   * Lock the parent shift row before checking references or updating its state.
   * Chức năng: Khóa độc quyền bản ghi ca làm việc trong SQL Server trước khi kiểm tra tham chiếu hoặc cập nhật trạng thái.
   * Đầu vào: id (mã ca làm việc).
   * Xử lý & Kết quả: Truy vấn với WITH (UPDLOCK, HOLDLOCK); trả về ShiftView hoặc ném 404 NOT_FOUND nếu không thấy.
   */
  private ShiftView lockShift(long id) {
    return db.query("SELECT * FROM dbo.work_shifts WITH (UPDLOCK, HOLDLOCK) WHERE shift_id=?", MAPPER, id)
        .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ca"));
  }

  /**
   * Chức năng: Kiểm tra xem mẫu ca làm việc đã được tham chiếu trong bảng lịch làm việc hay chưa.
   * Đầu vào: id (mã ca làm việc).
   * Xử lý & Kết quả: Đếm số dòng trong dbo.work_schedules có shift_id tương ứng; trả về true nếu đã có lịch dùng ca này.
   */
  private boolean hasScheduleReference(long id) {
    Long count = db.queryForObject("SELECT COUNT_BIG(*) FROM dbo.work_schedules WHERE shift_id=?", Long.class, id);
    return count != null && count > 0;
  }

  /**
   * Chức năng: Ngăn gọi trực tiếp API tạo ca cũ không đi qua luồng xác thực khoảng nghỉ chi tiết.
   * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thao tác), v (dữ liệu ca).
   * Xử lý & Kết quả: Luôn ném 409 CONFLICT yêu cầu sử dụng API work-time chi tiết.
   */
  @Transactional("scheduleTransactionManager")
  public ShiftView create(AuthenticatedAccount actor, ShiftInput v) {
    throw new ResponseStatusException(HttpStatus.CONFLICT, "Use detailed break-aware work time API");
  }

  /**
   * Chức năng: Tạo mới bản ghi ca làm việc sau khi khoảng nghỉ đã được xác thực.
   * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thao tác), v (ShiftInput).
   * Xử lý & Kết quả: Validate dữ liệu, kiểm tra quyền qua WorkShiftPermissionService.requireManage(), INSERT vào dbo.work_shifts (OUTPUT INSERTED.shift_id) và trả về ShiftView vừa tạo.
   */
  @Transactional("scheduleTransactionManager")
  ShiftView createWithVerifiedBreaks(AuthenticatedAccount actor, ShiftInput v) {
    validate(v);
    permissions.requireManage(actor);
    Long id = db.queryForObject(
        "INSERT INTO dbo.work_shifts(shift_code,shift_name,start_time,end_time,end_day_offset,break_minutes,is_active) OUTPUT INSERTED.shift_id VALUES (?,?,?,?,?,?,?)",
        Long.class, v.shiftCode().trim(), v.shiftName().trim(), v.startTime(), v.endTime(), v.endDayOffset(),
        v.breakMinutes(), v.active());
    return get(id);
  }

  /**
   * Chức năng: Ngăn gọi trực tiếp API cập nhật ca cũ không kiểm tra khoảng nghỉ chi tiết.
   * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thao tác), id (mã ca), v (dữ liệu mới).
   * Xử lý & Kết quả: Luôn ném 409 CONFLICT yêu cầu sử dụng API work-time chi tiết.
   */
  @Transactional("scheduleTransactionManager")
  public ShiftView update(AuthenticatedAccount actor, long id, ShiftInput v) {
    throw new ResponseStatusException(HttpStatus.CONFLICT, "Use detailed break-aware work time API");
  }

  /**
   * Chức năng: Cập nhật thông tin ca làm việc sau khi khoảng nghỉ chi tiết đã được xác thực.
   * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thao tác), id (mã ca), v (ShiftInput).
   * Xử lý & Kết quả: Validate, kiểm tra quyền, khóa dòng ca, chặn đổi shiftCode, UPDATE bảng dbo.work_shifts (không làm thay đổi các lịch đã xếp) và trả về ShiftView mới.
   */
  @Transactional("scheduleTransactionManager")
  ShiftView updateWithVerifiedBreaks(AuthenticatedAccount actor, long id, ShiftInput v) {
    validate(v);
    permissions.requireManage(actor);
    ShiftView previous = lockShift(id);
    // Không cho phép đổi mã định danh ca (shiftCode) khi cập nhật mẫu ca
    if (!previous.shiftCode().equals(v.shiftCode()))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Không được thay đổi mã ca");
    // Existing work_schedules persist their own planned_start/planned_end and break
    // snapshots.
    // Updating the template must never rewrite already assigned schedules.
    int count = db.update(
        "UPDATE dbo.work_shifts SET shift_code=?,shift_name=?,start_time=?,end_time=?,end_day_offset=?,break_minutes=?,is_active=? WHERE shift_id=?",
        v.shiftCode().trim(), v.shiftName().trim(), v.startTime(), v.endTime(), v.endDayOffset(), v.breakMinutes(),
        v.active(), id);
    if (count == 0)
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ca");
    return get(id);
  }

  /**
   * Chức năng: Ngừng hoạt động (soft delete) một mẫu ca làm việc.
   * Đầu vào: @Transactional("scheduleTransactionManager"); actor (người thao tác), id (mã ca).
   * Xử lý & Kết quả: Kiểm tra quyền qua WorkShiftPermissionService, khóa dòng ca và cập nhật is_active=0 trong dbo.work_shifts để bảo toàn dữ liệu lịch sử.
   */
  @Transactional("scheduleTransactionManager")
  public void deleteOrDeactivate(AuthenticatedAccount actor, long id) {
    permissions.requireManage(actor);
    lockShift(id);
    db.update("UPDATE dbo.work_shifts SET is_active=0 WHERE shift_id=?", id);
  }
}
