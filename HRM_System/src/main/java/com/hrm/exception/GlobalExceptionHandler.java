
package com.hrm.exception;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Bộ xử lý ngoại lệ tập trung cho toàn bộ REST API của hệ thống HRM.
 * Chuyển các lỗi kỹ thuật, lỗi validation và lỗi nghiệp vụ thành phản hồi JSON thống nhất.
 * Annotation @RestControllerAdvice cho phép lắng nghe và bắt ngoại lệ từ tất cả các @RestController.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

        // Logger ghi nhận các lỗi SQL hoặc lỗi hệ thống chưa được phân loại cụ thể
        private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

        /**
         * Chức năng: Điểm gọi tương thích ngược cho luồng xử lý tham số không hợp lệ cũ.
         * Đầu vào: Ngoại lệ IllegalArgumentException phát sinh khi tham số sai quy tắc.
         * Xử lý & Kết quả: Ủy quyền trực tiếp sang handleIllegalArgumentException để trả về HTTP 400.
         */
        // Compatibility entry point; only handleIllegalArgumentException
        // is registered as a handler.
        public ResponseEntity<Object> invalidArgument(
                        IllegalArgumentException ex) {

                return handleIllegalArgumentException(ex);
        }

        // 1. Xu ly loi dong thoi
        /**
         * Chức năng: Xử lý lỗi tranh chấp đồng thời khi nhiều người cùng cập nhật một bản ghi (ví dụ: duyệt đơn, chốt công/lương).
         * Đầu vào / Annotation: @ExceptionHandler(ConcurrencyFailureException.class) bắt lỗi khóa lạc quan hoặc xung đột giao dịch.
         * Xử lý & Kết quả: Trả về HTTP 409 Conflict kèm thông báo hướng dẫn người dùng tải lại dữ liệu.
         */
        @ExceptionHandler(ConcurrencyFailureException.class)
        public ResponseEntity<Object> handleConcurrentChange(
                        ConcurrencyFailureException ex) {

                return buildErrorResponse(
                                HttpStatus.CONFLICT,
                                "Dữ liệu vừa thay đổi hoặc đang được xử lý; hãy tải lại và thử lại");
        }

        // 2. Xu ly rang buoc SQL nghiep vu
        /**
         * Chức năng: Xử lý lỗi ràng buộc nghiệp vụ do trigger hoặc stored procedure dưới SQL Server ném ra.
         * Đầu vào / Annotation: @ExceptionHandler(UncategorizedSQLException.class) bắt ngoại lệ SQL tùy chỉnh từ database.
         * Xử lý & Kết quả: Phân loại mã lỗi nghiệp vụ (51000-51399) để trả về HTTP 409; các mã khác ghi log và trả về HTTP 500.
         */
        @ExceptionHandler(UncategorizedSQLException.class)
        public ResponseEntity<Object> handleAssignmentConstraint(
                        UncategorizedSQLException ex) {

                int code = ex.getSQLException().getErrorCode();

                // Thong bao rieng cho loi phan cong va truong phong
                if (code >= 51100 && code <= 51199) {
                        return buildErrorResponse(
                                        HttpStatus.CONFLICT,
                                        "Phân công/trưởng phòng không hợp lệ hoặc chồng hiệu lực; hãy kiểm tra dữ liệu và thử lại");
                }

                // Cac loi rang buoc nghiep vu khac tu main
                if (code >= 51000 && code <= 51399) {
                        return buildErrorResponse(
                                        HttpStatus.CONFLICT,
                                        "Dữ liệu nghiệp vụ không hợp lệ, chồng hiệu lực hoặc lịch sử đang được bảo vệ");
                }

                // Các lỗi SQL ngoài dải mã nghiệp vụ được ghi log phục vụ kiểm tra kỹ thuật
                log.error("Loi SQL chua duoc xu ly", ex);

                return buildErrorResponse(
                                HttpStatus.INTERNAL_SERVER_ERROR,
                                "Máy chủ không xử lý được yêu cầu");
        }

        // 3. Sai phuong thuc HTTP
        /**
         * Chức năng: Xử lý lỗi khi client gọi sai phương thức HTTP cho một endpoint (ví dụ: dùng POST thay cho PUT).
         * Đầu vào / Annotation: @ExceptionHandler(HttpRequestMethodNotSupportedException.class).
         * Xử lý & Kết quả: Trả về HTTP 405 Method Not Allowed kèm thông báo hướng dẫn kiểm tra phương thức.
         */
        @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
        public ResponseEntity<Object> handleMethodNotSupported(
                        HttpRequestMethodNotSupportedException ex) {

                return buildErrorResponse(
                                HttpStatus.METHOD_NOT_ALLOWED,
                                "Lỗi thao tác: Bạn đang dùng sai phương thức "
                                                + "(Ví dụ: Cần PUT nhưng lại dùng POST).");
        }

        // 4. Loi validation DTO
        /**
         * Chức năng: Xử lý lỗi kiểm tra tính hợp lệ của dữ liệu DTO đầu vào (@Valid / @Validated).
         * Đầu vào / Annotation: @ExceptionHandler(MethodArgumentNotValidException.class) chứa danh sách lỗi ràng buộc trường.
         * Xử lý & Kết quả: Lấy thông báo lỗi đầu tiên trong BindingResult và trả về HTTP 400 Bad Request.
         */
        @ExceptionHandler(MethodArgumentNotValidException.class)
        public ResponseEntity<Object> handleValidationExceptions(
                        MethodArgumentNotValidException ex) {

                String message = ex.getBindingResult()
                                .getAllErrors()
                                .stream()
                                .findFirst()
                                .map(error -> error.getDefaultMessage())
                                .orElse("Dữ liệu không hợp lệ");

                return buildErrorResponse(
                                HttpStatus.BAD_REQUEST,
                                message);
        }

        // 5. Khong tim thay du lieu
        /**
         * Chức năng: Xử lý lỗi không tìm thấy bản ghi nghiệp vụ (nhân viên, hợp đồng, phòng ban, đơn từ...).
         * Đầu vào / Annotation: @ExceptionHandler(ResourceNotFoundException.class).
         * Xử lý & Kết quả: Trả về HTTP 404 Not Found với thông điệp chi tiết từ ngoại lệ.
         */
        @ExceptionHandler(ResourceNotFoundException.class)
        public ResponseEntity<Object> handleResourceNotFound(
                        ResourceNotFoundException ex) {

                return buildErrorResponse(
                                HttpStatus.NOT_FOUND,
                                ex.getMessage());
        }

        // 6. Loi nghiep vu
        /**
         * Chức năng: Xử lý các ngoại lệ vi phạm quy tắc nghiệp vụ HRM do tầng Service chủ động ném ra.
         * Đầu vào / Annotation: @ExceptionHandler(BusinessException.class).
         * Xử lý & Kết quả: Trả về đúng mã HTTP status và thông điệp lỗi được gắn trong BusinessException.
         */
        @ExceptionHandler(BusinessException.class)
        public ResponseEntity<Object> handleBusinessException(
                        BusinessException ex) {

                return buildErrorResponse(
                                ex.getStatus(),
                                ex.getMessage());
        }

        // 7. Loi xac thuc
        /**
         * Chức năng: Xử lý lỗi xác thực khi người dùng đăng nhập sai thông tin hoặc chưa xác thực hợp lệ.
         * Đầu vào / Annotation: @ExceptionHandler(AuthenticationException.class) từ Spring Security.
         * Xử lý & Kết quả: Trả về HTTP 401 Unauthorized với thông báo chung để tránh lộ thông tin tài khoản.
         */
        @ExceptionHandler(AuthenticationException.class)
        public ResponseEntity<Object> handleAuthenticationException(
                        AuthenticationException ex) {

                return buildErrorResponse(
                                HttpStatus.UNAUTHORIZED,
                                "Tên đăng nhập hoặc mật khẩu không đúng.");
        }

        // 8. Khong co quyen truy cap
        /**
         * Chức năng: Xử lý lỗi phân quyền khi người dùng không đủ vai trò/quyền hạn gọi API (@PreAuthorize).
         * Đầu vào / Annotation: @ExceptionHandler(AccessDeniedException.class) từ Spring Security.
         * Xử lý & Kết quả: Trả về HTTP 403 Forbidden.
         */
        @ExceptionHandler(AccessDeniedException.class)
        public ResponseEntity<Object> handleAccessDeniedException(
                        AccessDeniedException ex) {

                return buildErrorResponse(
                                HttpStatus.FORBIDDEN,
                                "Bạn không có quyền thực hiện thao tác này.");
        }

        // 9. Tham so nghiep vu khong hop le
        /**
         * Chức năng: Xử lý lỗi truyền tham số nghiệp vụ không hợp lệ (ví dụ: ngày bắt đầu lớn hơn ngày kết thúc).
         * Đầu vào / Annotation: @ExceptionHandler(IllegalArgumentException.class).
         * Xử lý & Kết quả: Trả về HTTP 400 Bad Request với thông báo từ ngoại lệ.
         */
        @ExceptionHandler(IllegalArgumentException.class)
        public ResponseEntity<Object> handleIllegalArgumentException(
                        IllegalArgumentException ex) {

                return buildErrorResponse(
                                HttpStatus.BAD_REQUEST,
                                ex.getMessage());
        }

        // 10. Giu nguyen HTTP status tu Service
        /**
         * Chức năng: Xử lý ngoại lệ mang sẵn mã HTTP status được ném ra từ Controller hoặc Service.
         * Đầu vào / Annotation: @ExceptionHandler(ResponseStatusException.class).
         * Xử lý & Kết quả: Giữ nguyên mã trạng thái và lý do (reason) để tạo phản hồi lỗi thống nhất.
         */
        @ExceptionHandler(ResponseStatusException.class)
        public ResponseEntity<Object> handleResponseStatusException(
                        ResponseStatusException ex) {

                return buildErrorResponse(
                                ex.getStatusCode(),
                                ex.getReason() != null
                                                ? ex.getReason()
                                                : "Yêu cầu không thể thực hiện");
        }

        // 11. JSON sai dinh dang
        /**
         * Chức năng: Xử lý lỗi không đọc được payload JSON từ request body (sai cú pháp hoặc sai kiểu trường dữ liệu).
         * Đầu vào / Annotation: @ExceptionHandler(HttpMessageNotReadableException.class).
         * Xử lý & Kết quả: Trả về HTTP 400 Bad Request kèm thông báo lỗi cú pháp JSON.
         */
        @ExceptionHandler(HttpMessageNotReadableException.class)
        public ResponseEntity<Object> handleJsonParseException(
                        HttpMessageNotReadableException ex) {

                return buildErrorResponse(
                                HttpStatus.BAD_REQUEST,
                                "Lỗi cú pháp: Dữ liệu JSON gửi lên không đúng định dạng "
                                                + "(có thể dư dấu phẩy hoặc sai ngoặc).");
        }

        // 12. Content-Type khong duoc ho tro
        /**
         * Chức năng: Xử lý lỗi request gửi lên với header Content-Type không được endpoint hỗ trợ.
         * Đầu vào / Annotation: @ExceptionHandler(HttpMediaTypeNotSupportedException.class).
         * Xử lý & Kết quả: Trả về HTTP 415 Unsupported Media Type và nhắc dùng application/json.
         */
        @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
        public ResponseEntity<Object> handleUnsupportedMediaType(
                        HttpMediaTypeNotSupportedException ex) {

                return buildErrorResponse(
                                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                                "Content-Type không được hỗ trợ. Hãy sử dụng application/json");
        }

        // 13. Vi pham rang buoc du lieu
        /**
         * Chức năng: Xử lý lỗi vi phạm ràng buộc toàn vẹn dữ liệu ở cơ sở dữ liệu (trùng khóa unique, ràng buộc khóa ngoại).
         * Đầu vào / Annotation: @ExceptionHandler(DataIntegrityViolationException.class) từ tầng Persistence/JDBC.
         * Xử lý & Kết quả: Trả về HTTP 409 Conflict báo xung đột hoặc trùng mã dữ liệu.
         */
        @ExceptionHandler(DataIntegrityViolationException.class)
        public ResponseEntity<Object> handleDataIntegrityViolation(
                        DataIntegrityViolationException ex) {

                return buildErrorResponse(
                                HttpStatus.CONFLICT,
                                "Lỗi xung đột dữ liệu: Mã bạn nhập đã tồn tại "
                                                + "trong hệ thống hoặc vi phạm ràng buộc.");
        }

        // 14. Duong dan API khong ton tai
        /**
         * Chức năng: Xử lý lỗi khi client gọi tới một URL không khớp với bất kỳ endpoint hoặc tài nguyên nào.
         * Đầu vào / Annotation: @ExceptionHandler(NoResourceFoundException.class).
         * Xử lý & Kết quả: Trả về HTTP 404 Not Found.
         */
        @ExceptionHandler(NoResourceFoundException.class)
        public ResponseEntity<Object> handleNotFoundException(
                        NoResourceFoundException ex) {

                return buildErrorResponse(
                                HttpStatus.NOT_FOUND,
                                "Lỗi 404: Đường dẫn API không tồn tại, "
                                                + "vui lòng kiểm tra lại URL.");
        }

        /**
         * Chức năng: Xử lý lỗi thiếu tham số query bắt buộc (@RequestParam) trong yêu cầu API.
         * Đầu vào / Annotation: @ExceptionHandler(MissingServletRequestParameterException.class).
         * Xử lý & Kết quả: Trả về HTTP 400 Bad Request nêu rõ tên tham số bị thiếu.
         */
        @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
        public ResponseEntity<Object> handleMissingParameter(
                        org.springframework.web.bind.MissingServletRequestParameterException ex) {
                return buildErrorResponse(HttpStatus.BAD_REQUEST,
                                "Thiếu tham số bắt buộc: " + ex.getParameterName());
        }

        // 15. Tham so sai kieu du lieu
        /**
         * Chức năng: Xử lý lỗi tham số URL/path không chuyển đổi được sang kiểu dữ liệu mong muốn (ví dụ: truyền chữ vào ID kiểu số).
         * Đầu vào / Annotation: @ExceptionHandler(MethodArgumentTypeMismatchException.class).
         * Xử lý & Kết quả: Trả về HTTP 400 Bad Request nêu tên tham số sai định dạng.
         */
        @ExceptionHandler(MethodArgumentTypeMismatchException.class)
        public ResponseEntity<Object> handleTypeMismatch(
                        MethodArgumentTypeMismatchException ex) {

                return buildErrorResponse(
                                HttpStatus.BAD_REQUEST,
                                "Tham số " + ex.getName() + " không đúng định dạng");
        }

        // 16. Loi validation tren tham so phuong thuc
        /**
         * Chức năng: Xử lý lỗi kiểm tra hợp lệ trực tiếp trên tham số phương thức Controller (@RequestParam, @PathVariable).
         * Đầu vào / Annotation: @ExceptionHandler(HandlerMethodValidationException.class).
         * Xử lý & Kết quả: Trả về mã HTTP từ ngoại lệ kèm thông báo tham số yêu cầu không hợp lệ.
         */
        @ExceptionHandler(HandlerMethodValidationException.class)
        public ResponseEntity<Object> handleMethodValidation(
                        HandlerMethodValidationException ex) {

                return buildErrorResponse(
                                ex.getStatusCode(),
                                "Tham số yêu cầu không hợp lệ");
        }

        // 17. Loi RuntimeException / Exception chua duoc xu ly
        /**
         * Chức năng: Lưới an toàn cuối cùng bắt mọi ngoại lệ không lường trước chưa có handler riêng xử lý.
         * Đầu vào / Annotation: @ExceptionHandler(Exception.class).
         * Xử lý & Kết quả: Ghi log đầy đủ stack trace ở server và trả về HTTP 500 chung để đảm bảo bảo mật.
         */
        @ExceptionHandler(Exception.class)
        public ResponseEntity<Object> handleUnhandledException(
                        Exception ex) {

                log.error("Loi Backend chua duoc xu ly", ex);

                return buildErrorResponse(
                                HttpStatus.INTERNAL_SERVER_ERROR,
                                "Máy chủ không xử lý được yêu cầu");
        }

        // 18. Dinh dang JSON loi thong nhat
        /**
         * Chức năng: Hàm hỗ trợ nội bộ đóng gói phản hồi lỗi theo cấu trúc JSON chuẩn của toàn hệ thống HRM.
         * Đầu vào: status (mã trạng thái HTTP) và message (nội dung thông báo lỗi tiếng Việt).
         * Xử lý & Kết quả: Trả về ResponseEntity chứa thoi_gian, trang_thai và loi_chi_tiet.
         */
        private ResponseEntity<Object> buildErrorResponse(
                        HttpStatusCode status,
                        String message) {

                Map<String, Object> error = new HashMap<>();

                error.put("thoi_gian", LocalDateTime.now());
                error.put("trang_thai", status.value());
                error.put("loi_chi_tiet", message);

                return new ResponseEntity<>(error, status);
        }
}
