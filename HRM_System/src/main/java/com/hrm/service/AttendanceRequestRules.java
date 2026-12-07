package com.hrm.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Lớp quy tắc nghiệp vụ bất biến cho vòng đời yêu cầu điều chỉnh chấm công (thuần logic, không thao tác CSDL).
 * Định nghĩa các trạng thái, hành động chuyển trạng thái, hạn nộp/bổ sung và kiểm tra hợp lệ đề xuất giờ công.
 */
/**
 * Immutable business rules for correction request lifecycle (no database side
 * effects).
 */
public final class AttendanceRequestRules {
    /**
     * Chức năng: Ngăn khởi tạo instance từ bên ngoài vì lớp chỉ cung cấp hằng số và hàm tĩnh.
     * Đầu vào & Kết quả: Không nhận tham số và không trả về giá trị.
     */
    private AttendanceRequestRules() {
    }

    /**
     * Tập trạng thái vòng đời của một yêu cầu điều chỉnh chấm công.
     */
    public enum Status {
        // CHO_DUYET: Đang chờ người có thẩm quyền xem xét; CAN_BO_SUNG: Yêu cầu nhân viên bổ sung giải trình;
        // DA_DUYET: Đã chấp thuận điều chỉnh công; TU_CHOI: Bị từ chối hoặc quá hạn bổ sung.
        CHO_DUYET, CAN_BO_SUNG, DA_DUYET, TU_CHOI
    }

    /**
     * Các hành động nghiệp vụ làm thay đổi trạng thái yêu cầu điều chỉnh chấm công.
     */
    public enum Action {
        // YEU_CAU_BO_SUNG: Trả lại yêu cầu thêm thông tin; BO_SUNG: Nhân viên gửi bổ sung;
        // DUYET: Chấp thuận; TU_CHOI: Từ chối; QUA_HAN_BO_SUNG: Tự động đóng do quá hạn bổ sung.
        YEU_CAU_BO_SUNG, BO_SUNG, DUYET, TU_CHOI, QUA_HAN_BO_SUNG
    }

    /**
     * Chức năng: Tính hạn chót nhân viên được gửi yêu cầu điều chỉnh công cho một ca làm việc.
     * Đầu vào: shiftStartDate (ngày bắt đầu ca làm việc).
     * Xử lý & Kết quả: Không tính ngày bắt đầu ca, cộng thêm 3 ngày và trả về thời điểm cuối ngày (LocalTime.MAX).
     */
    /** The shift start date is excluded; deadline is day 3 at end of day. */
    public static LocalDateTime submissionDeadline(LocalDate shiftStartDate) {
        return Objects.requireNonNull(shiftStartDate).plusDays(3).atTime(LocalTime.MAX);
    }

    /**
     * Chức năng: Tính hạn chót nhân viên phải hoàn tất bổ sung thông tin khi bị yêu cầu làm rõ.
     * Đầu vào: requestedOn (ngày gửi yêu cầu bổ sung).
     * Xử lý & Kết quả: Cộng thêm 3 ngày kể từ ngày yêu cầu và trả về thời điểm cuối ngày (LocalTime.MAX).
     */
    public static LocalDateTime supplementDeadline(LocalDate requestedOn) {
        return Objects.requireNonNull(requestedOn).plusDays(3).atTime(LocalTime.MAX);
    }

    /**
     * Chức năng: Tính hạn tối đa xử lý ngoại lệ đối với yêu cầu điều chỉnh công đặc biệt.
     * Đầu vào: shiftStartDate (ngày bắt đầu ca làm việc).
     * Xử lý & Kết quả: Cộng thêm 30 ngày kể từ ngày bắt đầu ca và trả về thời điểm cuối ngày (LocalTime.MAX).
     */
    public static LocalDateTime exceptionDeadline(LocalDate shiftStartDate) {
        return Objects.requireNonNull(shiftStartDate).plusDays(30).atTime(LocalTime.MAX);
    }

    /**
     * Chức năng: Kiểm tra thời điểm hiện tại có nằm trong thời hạn cho phép hay không.
     * Đầu vào: now (thời điểm hiện tại), deadline (mốc hạn chót).
     * Xử lý & Kết quả: Trả về true nếu now không vượt quá deadline, ngược lại trả về false.
     */
    public static boolean within(LocalDateTime now, LocalDateTime deadline) {
        return !Objects.requireNonNull(now).isAfter(Objects.requireNonNull(deadline));
    }

    /**
     * Chức năng: Kiểm tra yêu cầu có đang ở trạng thái mở (chưa kết thúc) hay không.
     * Đầu vào: status (trạng thái hiện tại).
     * Xử lý & Kết quả: Trả về true nếu trạng thái là CHO_DUYET hoặc CAN_BO_SUNG.
     */
    public static boolean active(Status status) {
        return status == Status.CHO_DUYET || status == Status.CAN_BO_SUNG;
    }

    /**
     * Chức năng: Thực hiện chuyển đổi trạng thái hợp lệ theo máy trạng thái nghiệp vụ.
     * Đầu vào: current (trạng thái hiện tại), action (hành động thực hiện).
     * Xử lý & Kết quả: Trả về Status mới tương ứng; ném IllegalStateException nếu chuyển trạng thái không hợp lệ hoặc đã ở trạng thái kết thúc.
     */
    public static Status transition(Status current, Action action) {
        Objects.requireNonNull(current);
        Objects.requireNonNull(action);
        return switch (current) {
            case CHO_DUYET -> switch (action) {
                case YEU_CAU_BO_SUNG -> Status.CAN_BO_SUNG;
                case DUYET -> Status.DA_DUYET;
                case TU_CHOI -> Status.TU_CHOI;
                default -> throw new IllegalStateException("Invalid pending request transition");
            };
            case CAN_BO_SUNG -> switch (action) {
                case BO_SUNG -> Status.CHO_DUYET;
                case QUA_HAN_BO_SUNG -> Status.TU_CHOI;
                default -> throw new IllegalStateException("Invalid supplementation transition");
            };
            // Không cho phép chuyển tiếp từ các trạng thái kết thúc (DA_DUYET hoặc TU_CHOI)
            case DA_DUYET, TU_CHOI -> throw new IllegalStateException("Terminal request state");
        };
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của dữ liệu đề xuất giờ vào/ra và lý do giải trình.
     * Đầu vào: proposedIn/proposedOut (giờ đề xuất), proposeIn/proposeOut (cờ đề xuất), reason (lý do).
     * Xử lý & Kết quả: Bắt buộc có ít nhất 1 mốc giờ đề xuất, giờ ra sau giờ vào và lý do không trống; ném IllegalArgumentException nếu vi phạm.
     */
    public static void validateProposal(LocalDateTime proposedIn, LocalDateTime proposedOut,
            boolean proposeIn, boolean proposeOut, String reason) {
        // Phải đề xuất ít nhất giờ vào hoặc giờ ra, không cho phép gửi đề xuất rỗng
        if (!proposeIn && !proposeOut)
            throw new IllegalArgumentException("At least one time must be proposed");
        if (proposeIn && proposedIn == null)
            throw new IllegalArgumentException("Proposed check-in is missing");
        if (proposeOut && proposedOut == null)
            throw new IllegalArgumentException("Proposed check-out is missing");
        // Nếu đề xuất cả hai mốc thì giờ ra bắt buộc phải sau giờ vào
        if (proposeIn && proposeOut && !proposedOut.isAfter(proposedIn))
            throw new IllegalArgumentException("Proposed check-out must be after check-in");
        if (reason == null || reason.isBlank())
            throw new IllegalArgumentException("Reason is required");
    }
}
