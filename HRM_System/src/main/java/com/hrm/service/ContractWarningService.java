package com.hrm.service;

import java.time.Clock;
import java.time.LocalDate;
import com.hrm.dto.*;
import com.hrm.exception.BusinessException;
import com.hrm.repository.ContractWarningRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service cung cấp các cảnh báo nghiệp vụ về hợp đồng lao động (sắp hết hạn và nhân viên chưa có hợp đồng hiệu lực).
 * {@code @Service} đánh dấu tầng dịch vụ; {@code @Transactional(readOnly = true)} dùng giao dịch chỉ đọc;
 * {@code @PreAuthorize} giới hạn chỉ người dùng có vai trò ADMIN hoặc HR mới được phép truy xuất.
 */
@Service
@Transactional(readOnly = true)
@PreAuthorize("hasAnyRole('ADMIN','HR')")
public class ContractWarningService {
    private final ContractWarningRepository repository;
    private final Clock clock;

    /**
     * Khởi tạo service cảnh báo hợp đồng với repository truy vấn và đồng hồ hệ thống.
     *
     * @param repository kho truy vấn dữ liệu cảnh báo hợp đồng
     * @param clock đồng hồ lấy ngày hiện tại chuẩn xác
     */
    public ContractWarningService(ContractWarningRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Chức năng: Lấy danh sách phân trang các hợp đồng sắp hết hạn trong số ngày tới.
     * Đầu vào: {@code days} số ngày cảnh báo (1-365), {@code page} số trang (>= 0), {@code size} kích thước trang (1-100).
     * Xử lý & Kết quả: Kiểm tra tham số, truy vấn đếm và lấy dữ liệu qua {@code ContractWarningRepository}, trả về {@code PageResponse}.
     *
     * @param days khoảng thời gian cảnh báo tính bằng ngày
     * @param page chỉ số trang cần lấy
     * @param size số bản ghi trên mỗi trang
     * @return trang kết quả chứa danh sách hợp đồng sắp hết hạn
     */
    public PageResponse<ExpiringContractResponse> expiring(int days, int page, int size) {
        validatePage(page, size);
        // Kiểm tra số ngày cảnh báo phải nằm trong giới hạn 1 đến 365 ngày
        if (days < 1 || days > 365) throw bad("days phải từ 1 đến 365");
        LocalDate today = LocalDate.now(clock), until = today.plusDays(days);
        long total = repository.countExpiring(today, until);
        return new PageResponse<>(repository.findExpiring(today, until, (long) page * size, size),
                page, size, total, pages(total, size));
    }

    /**
     * Chức năng: Lấy danh sách phân trang các nhân viên đang làm việc nhưng chưa có hợp đồng hiệu lực tại ngày hiện tại.
     * Đầu vào: {@code page} chỉ số trang, {@code size} kích thước trang.
     * Xử lý & Kết quả: Kiểm tra phân trang, truy vấn {@code ContractWarningRepository} theo ngày hiện tại và trả về {@code PageResponse}.
     *
     * @param page chỉ số trang cần lấy
     * @param size số bản ghi trên mỗi trang
     * @return trang kết quả chứa danh sách nhân viên thiếu hợp đồng hiệu lực
     */
    public PageResponse<EmployeeWithoutActiveContractResponse> withoutActive(int page, int size) {
        validatePage(page, size);
        LocalDate today = LocalDate.now(clock);
        long total = repository.countWithoutActive(today);
        return new PageResponse<>(repository.findWithoutActive(today, (long) page * size, size),
                page, size, total, pages(total, size));
    }

    /**
     * Chức năng: Kiểm tra tính hợp lệ của tham số phân trang ({@code page >= 0} và {@code size} từ 1 đến 100).
     *
     * @param page chỉ số trang
     * @param size số lượng bản ghi mỗi trang
     */
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw bad("page >= 0; size từ 1 đến 100");
    }

    /**
     * Chức năng: Tính tổng số trang dựa trên tổng số bản ghi và kích thước mỗi trang.
     *
     * @param total tổng số bản ghi
     * @param size kích thước trang
     * @return tổng số trang làm tròn lên
     */
    private int pages(long total, int size) {
        return (int) Math.ceil((double) total / size);
    }

    /**
     * Chức năng: Tạo ngoại lệ nghiệp vụ với mã trạng thái {@code 400 Bad Request}.
     *
     * @param message thông báo lỗi chi tiết
     * @return đối tượng {@code BusinessException}
     */
    private BusinessException bad(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, message);
    }
}
