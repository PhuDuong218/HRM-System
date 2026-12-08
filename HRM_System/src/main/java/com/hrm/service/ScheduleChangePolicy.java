package com.hrm.service;

import com.hrm.dto.ScheduleChangeDTOs.BreakWindow;
import com.hrm.dto.ScheduleChangeDTOs.Proposal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Pure input/time validation. Authorization, persistence, overlap checks and
 * audit remain server-side responsibilities.
 */
/**
 * Bộ quy tắc kiểm tra tính hợp lệ thuần túy về dữ liệu đầu vào và mốc thời gian cho đề xuất đổi lịch.
 * @Component đăng ký thành Spring bean hỗ trợ tầng service (không xử lý phân quyền hay truy vấn DB).
 */
@Component
public class ScheduleChangePolicy {
    private static final int MAX_REASON_LENGTH = 1000;

    /**
     * Chức năng: Kiểm tra toàn diện đề xuất đổi lịch gồm mốc thời gian ca gốc/ca mới, lý do và các khoảng nghỉ giữa ca.
     * Đầu vào / Annotation: proposal (dữ liệu ca đề xuất), originalStart (giờ bắt đầu ca gốc), clock (nguồn thời gian chuẩn).
     * Xử lý & Kết quả: Ném ResponseStatusException (400 hoặc 409) nếu vi phạm điều kiện nghiệp vụ; kết thúc bình thường nếu hợp lệ.
     */
    public void validateProposal(Proposal proposal, LocalDateTime originalStart, Clock clock) {
        if (proposal == null || proposal.scheduleId() <= 0 || originalStart == null || clock == null)
            bad("Missing schedule change input");
        LocalDateTime now = LocalDateTime.now(clock);
        // Không cho phép gửi đổi lịch khi ca làm việc gốc đã bắt đầu
        if (!now.isBefore(originalStart))
            conflict("Original schedule has started; changes are not allowed");
        if (proposal.proposedStart() == null || proposal.proposedEnd() == null
                || !proposal.proposedStart().isBefore(proposal.proposedEnd()))
            bad("Invalid proposed time range");
        // Thời điểm bắt đầu ca đề xuất mới phải nằm ở tương lai
        if (!now.isBefore(proposal.proposedStart()))
            conflict("Proposed schedule has already started");
        if (proposal.proposedShiftId() != null && proposal.proposedShiftId() <= 0)
            bad("Invalid shift ID");
        // Bắt buộc có lý do đổi lịch và độ dài không vượt quá 1000 ký tự
        if (proposal.reason() == null || proposal.reason().isBlank()
                || proposal.reason().length() > MAX_REASON_LENGTH)
            bad("A reason of up to 1000 characters is required");
        List<BreakWindow> breaks = proposal.proposedBreaks();
        if (breaks == null)
            bad("Break details are required, even when empty");
        if (breaks.stream().anyMatch(Objects::isNull))
            bad("Null break window");
        // Sắp xếp các khoảng nghỉ theo giờ bắt đầu để kiểm tra nằm gọn trong ca và không chồng lấn
        List<BreakWindow> sorted = breaks.stream().sorted(Comparator.comparing(BreakWindow::start,
                Comparator.nullsFirst(Comparator.naturalOrder()))).toList();
        LocalDateTime last = null;
        for (BreakWindow item : sorted) {
            if (item.start() == null || item.end() == null || !item.start().isBefore(item.end())
                    || item.start().isBefore(proposal.proposedStart())
                    || item.end().isAfter(proposal.proposedEnd()))
                bad("Break must be within proposed schedule");
            // Chặn các khoảng nghỉ giữa ca bị giao nhau về thời gian
            if (last != null && item.start().isBefore(last))
                bad("Overlapping breaks");
            if (Duration.between(item.start(), item.end()).toMinutes() <= 0)
                bad("Break must last at least one minute");
            last = item.end();
        }
    }

    /**
     * Chức năng: Hàm hỗ trợ ném lỗi HTTP 400 Bad Request khi dữ liệu đề xuất không hợp lệ.
     * Đầu vào & Kết quả: Nhận chuỗi lý do và ném ResponseStatusException.
     */
    private static void bad(String reason) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
    }

    /**
     * Chức năng: Hàm hỗ trợ ném lỗi HTTP 409 Conflict khi vi phạm điều kiện thời gian nghiệp vụ.
     * Đầu vào & Kết quả: Nhận chuỗi lý do và ném ResponseStatusException.
     */
    private static void conflict(String reason) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, reason);
    }
}
