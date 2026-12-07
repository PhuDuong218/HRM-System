
package com.hrm.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lớp tiện ích chuẩn hóa và kiểm tra hợp lệ tham số phân trang trước khi truy vấn dữ liệu qua Spring Data JPA.
 */
public final class PagingUtils {

    /** Ngăn khởi tạo thể hiện bên ngoài vì đây là lớp tiện ích tĩnh. */
    private PagingUtils() {
    }

    /**
     * Chức năng: Khởi tạo đối tượng Pageable an toàn cho các API danh sách có phân trang và sắp xếp.
     * Đầu vào: page (chỉ số trang, tính từ 0), size (số bản ghi mỗi trang, hợp lệ từ 1 đến 100), sort (tiêu chí sắp xếp).
     * Xử lý & Kết quả: Kiểm tra giới hạn page và size, ném ResponseStatusException (HTTP 400) nếu sai; hợp lệ thì trả về PageRequest.
     */
    public static Pageable create(
            int page,
            int size,
            Sort sort) {

        // Chặn chỉ số trang âm để tránh lỗi truy vấn phân trang
        if (page < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "page phải lớn hơn hoặc bằng 0"
            );
        }

        // Giới hạn kích thước trang trong khoảng [1..100] để tránh quá tải bộ nhớ và CSDL
        if (size < 1 || size > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "size phải nằm trong khoảng 1 đến 100"
            );
        }

        return PageRequest.of(page, size, sort);
    }
}
