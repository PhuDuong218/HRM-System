package com.hrm.service;

import com.hrm.model.Employee;
import java.util.HexFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Check the client's snapshot under the employee lock; existing Hibernate @Version guards the SQL update too. */
/**
 * Lớp tiện ích chứa các quy tắc kiểm tra dữ liệu ghi hồ sơ nhân viên và chống ghi đè đồng thời (optimistic locking).
 * Cung cấp các hàm static dùng chung cho các luồng tạo/sửa thông tin nhân sự.
 */
public final class EmployeeWriteRules {
    /**
     * Chức năng: Ngăn khởi tạo thể hiện của lớp tiện ích chỉ chứa hàm static.
     * Đầu vào / Xử lý & Kết quả: Constructor rỗng ở phạm vi private.
     */
    private EmployeeWriteRules() {}
    /**
     * Chức năng: Chuyển đổi {@code rowVersion} nhị phân của nhân viên thành chuỗi hex 16 ký tự để trả về cho client.
     * Đầu vào: {@code employee} là entity nhân viên cần lấy phiên bản.
     * Xử lý & Kết quả: Dùng {@code HexFormat} định dạng mảng byte {@code getRowVersion()}, trả về {@code null} nếu chưa có.
     */
    public static String version(Employee employee) {
        return employee.getRowVersion()==null?null:HexFormat.of().formatHex(employee.getRowVersion());
    }
    /**
     * Chức năng: Kiểm tra phiên bản hồ sơ client gửi lên có khớp với bản ghi hiện tại trong DB dưới khóa ghi hay không.
     * Đầu vào: {@code employee} là entity đã khóa và {@code expected} là chuỗi hex phiên bản client đang giữ.
     * Xử lý & Kết quả: Báo lỗi 400 nếu sai định dạng hex 16 ký tự; ném 409 CONFLICT nếu hồ sơ đã bị người khác cập nhật trước đó.
     */
    public static void requireVersion(Employee employee,String expected) {
        // Bắt buộc client gửi đúng token phiên bản dạng hex 16 ký tự (8 byte SQL rowversion).
        if(expected==null||!expected.matches("[0-9a-fA-F]{16}"))throw bad("Phải gửi phiên bản hồ sơ đã đọc hợp lệ");
        // Chặn xung đột ghi đè khi dữ liệu trong DB đã thay đổi so với lúc người dùng mở form.
        if(!expected.equalsIgnoreCase(version(employee)))throw new ResponseStatusException(HttpStatus.CONFLICT,
            "Hồ sơ đã được người khác thay đổi. Hãy tải lại để xem bản mới nhất.");
    }
    /**
     * Chức năng: Kiểm tra và chuẩn hóa lý do thay đổi hồ sơ nhân sự.
     * Đầu vào: {@code value} là chuỗi lý do người thao tác nhập.
     * Xử lý & Kết quả: Ném 400 BAD_REQUEST nếu rỗng hoặc vượt quá 1000 ký tự; ngược lại trả về chuỗi đã cắt khoảng trắng đầu/cuối.
     */
    public static String reason(String value) {
        if(value==null||value.isBlank()||value.trim().length()>1000)throw bad("Lý do thay đổi là bắt buộc, tối đa 1000 ký tự");
        return value.trim();
    }
    /**
     * Chức năng: Bảo đảm trường văn bản nếu được truyền lên thì không được chỉ chứa khoảng trắng.
     * Đầu vào: {@code value} là giá trị trường và {@code label} là tên trường hiển thị trong thông báo lỗi.
     * Xử lý & Kết quả: Nếu {@code value != null} mà rỗng/blank thì ném lỗi 400 BAD_REQUEST.
     */
    public static void suppliedRequired(String value,String label) {
        if(value!=null&&value.isBlank())throw bad(label+" không được để trống");
    }
    /**
     * Chức năng: Bắt buộc trường phải có giá trị hợp lệ khi cờ đánh dấu cho biết client có gửi trường đó trong request.
     * Đầu vào: {@code supplied} (client có gửi field), {@code value} (giá trị) và {@code label} (tên hiển thị).
     * Xử lý & Kết quả: Ném 400 BAD_REQUEST nếu {@code supplied} là {@code true} nhưng {@code value} null hoặc blank.
     */
    public static void requiredIfPresent(boolean supplied,String value,String label) {
        if(supplied&&(value==null||value.isBlank()))throw bad(label+" không được để trống");
    }
    /**
     * Chức năng: Kiểm tra định dạng số CCCD/CMND hợp lệ.
     * Đầu vào: {@code value} là chuỗi số giấy tờ tùy thân (có thể null nếu không cập nhật).
     * Xử lý & Kết quả: Nếu khác null, bắt buộc khớp đúng 9 hoặc 12 chữ số; nếu sai ném 400 BAD_REQUEST.
     */
    public static void identity(String value) {
        if(value!=null&&!value.trim().matches("[0-9]{9}|[0-9]{12}"))throw bad("CCCD/CMND phải gồm 9 hoặc 12 chữ số");
    }
    /**
     * Chức năng: Tạo ngoại lệ HTTP 400 BAD_REQUEST dùng chung cho các hàm validate.
     * Đầu vào: {@code message} là thông báo lỗi tiếng Việt.
     * Xử lý & Kết quả: Trả về đối tượng {@code ResponseStatusException} với mã {@code HttpStatus.BAD_REQUEST}.
     */
    private static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
