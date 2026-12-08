package com.hrm.service;

import com.hrm.enums.DecisionType;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** SQL Server sequences allocate distinct numbers across concurrent app instances.
 * Numbers are never reused, including after deletion or transaction rollback. */
/**
 * Service cấp phát số quyết định nhân sự duy nhất theo từng loại quyết định bằng Sequence của SQL Server.
 * {@code @Service} đánh dấu bean tầng nghiệp vụ đảm bảo không trùng số kể cả khi nhiều tiến trình chạy đồng thời.
 */
@Service
public class DecisionNumberService {
    private final JdbcTemplate jdbc;
    /**
     * Khởi tạo service cấp số quyết định với {@code JdbcTemplate}.
     *
     * @param jdbc đối tượng thực thi truy vấn Sequence trong SQL Server
     */
    public DecisionNumberService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    /**
     * Chức năng: Sinh mã số quyết định tiếp theo theo định dạng {@code TIỀN_TỐ-000001}.
     * Đầu vào: {@code type} loại quyết định ({@code KHEN_THUONG -> KT}, {@code KY_LUAT -> KL}, {@code BOI_THUONG -> BT}).
     * Xử lý & Kết quả: Gọi {@code NEXT VALUE FOR} trên Sequence tương ứng qua {@code JdbcTemplate} và định dạng chuỗi 6 chữ số.
     *
     * @param type loại quyết định nhân sự
     * @return mã số quyết định duy nhất vừa được cấp
     */
    public String next(DecisionType type) {
        String prefix=switch(type){case KHEN_THUONG->"KT";case KY_LUAT->"KL";case BOI_THUONG->"BT";};
        // Truy vấn giá trị kế tiếp từ SQL Server Sequence tương ứng với từng loại quyết định
        Long number=jdbc.queryForObject("SELECT NEXT VALUE FOR dbo.decision_number_"+prefix.toLowerCase(Locale.ROOT),Long.class);
        // Chặn trường hợp sequence không trả về số hợp lệ
        if(number==null||number<=0)throw new IllegalStateException("Không cấp được số quyết định");
        return prefix+"-"+String.format(Locale.ROOT,"%06d",number);
    }
}
