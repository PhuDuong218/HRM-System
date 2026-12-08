package com.hrm.service;

import java.util.*;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Service thực thi các đơn xin nghỉ việc đã được duyệt khi đến ngày nghỉ chính thức (chạy thủ công hoặc qua lịch @Scheduled).
 * Đánh dấu @Service để Spring quản lý và kích hoạt tác vụ chạy nền theo cấu hình.
 */
@Service
public class ResignationExecutionService {
    private static final Logger LOG=LoggerFactory.getLogger(ResignationExecutionService.class);
    private final EmployeeRequestService service;
    private final boolean enabled;
    /**
     * Chức năng: Khởi tạo ResignationExecutionService với EmployeeRequestService và cờ bật/tắt scheduler.
     * Đầu vào / Annotation: @Value đọc cấu hình personnel.resignations.scheduler-enabled (mặc định false).
     * Xử lý & Kết quả: Lưu service xử lý đơn và trạng thái bật tác vụ định kỳ.
     */
    public ResignationExecutionService(EmployeeRequestService service,@Value("${personnel.resignations.scheduler-enabled:${g2.resignations.scheduler-enabled:false}}") boolean enabled){this.service=service;this.enabled=enabled;}
    /**
     * Chức năng: Duyệt theo phân trang cursor tất cả đơn nghỉ việc đến hạn và thực thi chuyển trạng thái nghỉ việc từng đơn.
     * Đầu vào: actor - ID tài khoản kích hoạt thủ công (hoặc null nếu hệ thống tự chạy).
     * Xử lý & Kết quả: Gọi EmployeeRequestService.due(cursor) và execute(id, actor) độc lập từng đơn; trả về kết quả APPLIED/BLOCKED.
     */
    /** Each request commits separately. A blocked request cannot roll back other employees. */
    public List<Map<String,Object>> run(Long actor) {
        var result=new ArrayList<Map<String,Object>>();
        long cursor=0;
        while(true) {
            var page=service.due(cursor);
            if(page.isEmpty()) break;
            // Xử lý từng đơn độc lập để một đơn bị chặn không làm rollback các nhân viên khác
            for(Long id:page) {
                try { service.execute(id,actor);result.add(Map.of("requestId",id,"result","APPLIED")); }
                catch(ResponseStatusException ex){result.add(Map.of("requestId",id,"result","BLOCKED","reason",Objects.toString(ex.getReason(),"Conflict")));}
                cursor=id;
            }
            if(page.size()<100) break;
        }
        return result;
    }
    /**
     * Chức năng: Tác vụ chạy định kỳ tự động thực thi các đơn nghỉ việc đến hạn.
     * Đầu vào / Annotation: @Scheduled cấu hình chu kỳ (fixedDelayString) và độ trễ khởi động (initialDelayString), mặc định 60000ms.
     * Xử lý & Kết quả: Kiểm tra cờ enabled rồi gọi run(null), ghi log cảnh báo nếu có đơn bị BLOCKED hoặc log lỗi nếu gặp sự cố.
     */
    @Scheduled(fixedDelayString="${personnel.resignations.interval-ms:${g2.resignations.interval-ms:60000}}",initialDelayString="${personnel.resignations.initial-delay-ms:${g2.resignations.initial-delay-ms:60000}}")
    public void scheduled() {
        // Bỏ qua nếu cờ scheduler trong cấu hình đang tắt
        if(!enabled) return;
        try {for(var row:run(null)) if("BLOCKED".equals(row.get("result"))) LOG.warn("Resignation {} blocked: {}",row.get("requestId"),row.get("reason"));}
        catch(RuntimeException ex){LOG.error("Resignation runner failed; no successful execution is assumed",ex);}
    }
}
