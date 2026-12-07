package com.hrm.service;

import java.util.*;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Service áp dụng chính sách phạm vi đọc nhật ký kiểm toán (audit logs) đồng bộ với API nhân sự,
 * ngăn việc lợi dụng API nhật ký để xem dữ liệu ngoài phạm vi quản lý.
 */
/** Apply the same object scope as personnel APIs; audit is not a bypass. */
@Service
public class AuditReadPolicy {
    private final PersonnelScopeService scope;
    private final JsonMapper json = JsonMapper.builder().build();
    private static final Set<String> EMPLOYEE_TABLES = Set.of(
            "employee_qualifications", "leave_entitlements", "employee_requests");

    /**
     * Khởi tạo policy với dịch vụ xác định phạm vi phòng ban/nhân viên.
     * Đầu vào: PersonnelScopeService cung cấp danh sách ID được phép truy cập.
     */
    public AuditReadPolicy(PersonnelScopeService scope) { this.scope = scope; }

    /**
     * Chức năng: Tạo mệnh đề điều kiện SQL (predicate) lọc nhật ký thuộc phạm vi HR quản lý.
     * Xử lý & Kết quả: Dựa trên danh sách phòng ban từ server-side scope và thời điểm xảy ra sự kiện
     * để đối chiếu nhân viên, điều chuyển phòng ban, phòng ban và các bảng nghiệp vụ liên quan; trả về chuỗi SQL.
     */
    /** Predicate for audit_logs alias a. IDs come only from the server-side scope. */
    public String hrFeedPredicate() {
        String departments = ids(scope.departments());
        String key = "TRY_CONVERT(bigint,a.target_record_key)";
        // Quy đổi thời điểm UTC sang múi giờ Việt Nam để đối chiếu ngày hiệu lực phân công
        String eventDate = "CONVERT(date, a.occurred_at AT TIME ZONE 'UTC' AT TIME ZONE 'SE Asia Standard Time')";
        String assignment = " FROM dbo.employee_assignments h WHERE h.department_id IN ("+departments
            +") AND h.effective_from<="+eventDate+" AND (h.effective_to IS NULL OR h.effective_to>"+eventDate+")";
        var conditions = new ArrayList<String>();
        conditions.add("(a.target_table='employees' AND EXISTS (SELECT 1"+assignment+" AND h.employee_id="+key+"))");
        conditions.add("(a.target_table='employees' AND a.action='EMPLOYEE_TRANSFER' AND ("
            + auditDepartment("before", departments)+" OR "+auditDepartment("after", departments)+"))");
        conditions.add("(a.target_table='departments' AND "+key+" IN ("+departments+"))");
        // Ánh xạ các bảng nghiệp vụ gắn với nhân viên sang cột khóa chính tương ứng để kiểm tra phạm vi
        Map<String,String> ownerTables = Map.of(
            "employee_qualifications","employee_qualification_id",
            "leave_entitlements","entitlement_id",
            "employee_requests","request_id",
            "contracts","contract_id",
            "employee_decisions","decision_id",
            "work_schedules","schedule_id",
            "overtime_requests","overtime_id");
        ownerTables.forEach((table,id) -> conditions.add("(a.target_table='"+table+"' AND EXISTS (SELECT 1 FROM dbo."
            +table+" t WHERE t."+id+"="+key+" AND EXISTS (SELECT 1"+assignment+" AND h.employee_id=t.employee_id)))"));
        return "("+String.join(" OR ",conditions)+")";
    }

    /**
     * Chức năng: Tạo điều kiện SQL trích xuất departmentId từ chuỗi JSON snapshot trước/sau khi điều chuyển.
     * Đầu vào: tên snapshot ("before" hoặc "after") và chuỗi danh sách ID phòng ban.
     * Kết quả: Biểu thức SQL kiểm tra departmentId có nằm trong danh sách được phép hay không.
     */
    private static String auditDepartment(String snapshot, String departments) {
        String column = "a."+snapshot+"_data_json";
        return "TRY_CONVERT(bigint,JSON_VALUE(CASE WHEN ISJSON("+column+")=1 THEN "+column
            +" ELSE '{}' END,'$.departmentId')) IN ("+departments+")";
    }

    /**
     * Chức năng: Nối danh sách ID thành chuỗi phân cách bởi dấu phẩy để dùng trong mệnh đề SQL IN (...).
     * Xử lý & Kết quả: Trả về "-1" nếu danh sách rỗng nhằm tránh lỗi cú pháp SQL.
     */
    private static String ids(List<Long> values) {
        return values.isEmpty()?"-1":String.join(",",values.stream().map(String::valueOf).toList());
    }

    /**
     * Chức năng: Kiểm tra quyền được xem chi tiết nhật ký của một đối tượng cụ thể.
     * Đầu vào: tên bảng mục tiêu (table) và mã bản ghi (id).
     * Xử lý & Kết quả: HR chỉ được xem nhân viên/phòng ban mình quản lý và bị chặn nhật ký danh mục chung;
     * các vai trò khác được kiểm tra qua PersonnelScopeService.
     */
    public void require(String table, long id) {
        if (PersonnelScopeService.isHr()) {
            if ("employees".equals(table)) scope.managedEmployee(id);
            else if ("departments".equals(table)) scope.department(id);
            else if (EMPLOYEE_TABLES.contains(table)) scope.managedEmployee(employeeId(table,id));
            // Chặn HR truy cập nhật ký các bảng danh mục chung (chỉ dành cho ADMIN)
            else throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN,"Nhật ký danh mục chung chỉ dành cho ADMIN");
            return;
        }
        if ("employees".equals(table)) scope.employee(id, true);
        else if ("departments".equals(table)) scope.department(id);
        else if (EMPLOYEE_TABLES.contains(table)) scope.employee(employeeId(table, id), true);
    }

    /**
     * Chức năng: Tra cứu mã nhân viên (employeeId) sở hữu bản ghi ở các bảng nghiệp vụ con.
     * Đầu vào: tên bảng hợp lệ và ID bản ghi.
     * Xử lý & Kết quả: Ánh xạ sang cột khóa chính tương ứng và gọi scope.employeeOf để lấy employeeId.
     */
    private long employeeId(String table, long id) {
        String column = switch (table) {
            case "employee_qualifications" -> "employee_qualification_id";
            case "leave_entitlements" -> "entitlement_id";
            case "employee_requests" -> "request_id";
            default -> throw new IllegalArgumentException("Unsupported audit target");
        };
        return scope.employeeOf(table, column, id);
    }

    /**
     * Chức năng: Che giấu (redact) các trường nhạy cảm trong chuỗi JSON snapshot lịch sử trước khi trả về client.
     * Đầu vào: tên bảng (table), khóa bản ghi (key) và chuỗi JSON gốc (value).
     * Xử lý & Kết quả: Chỉ cho phép hiển thị thông tin cá nhân riêng tư nếu là chính chủ, ADMIN hoặc được cấp quyền;
     * nếu JSON hỏng thì trả về thông báo an toàn thay vì lộ dữ liệu thô.
     */
    public String snapshot(String table, String key, String value) {
        if (value == null || value.isBlank()) return value;
        boolean own = false;
        var actor = PersonnelScopeService.current();
        if (actor != null && "employees".equals(table)) {
            own = Objects.equals(String.valueOf(actor.employeeId()), key);
        }
        // Xác định quyền xem các trường riêng tư như CCCD, địa chỉ nhà
        boolean allowPrivate = own || (actor != null && "ADMIN".equals(actor.roleCode()))
            || ("employees".equals(table) && key != null && key.matches("[0-9]{1,18}")
                && scope.canReadPrivate(Long.parseLong(key)));
        try { return json.writeValueAsString(redact(json.readValue(value, Object.class), allowPrivate)); }
        catch (RuntimeException invalidSnapshot) {
            // A malformed historic snapshot must not disclose private text via fallback.
            return "{\"notice\":\"Không đọc được dữ liệu lịch sử\"}";
        }
    }

    /**
     * Chức năng: Duyệt đệ quy dữ liệu Map/List từ JSON để thay thế thông tin bí mật và riêng tư bằng "[REDACTED]".
     * Đầu vào: nút dữ liệu JSON và cờ allowPrivate cho biết có được giữ thông tin riêng tư hay không.
     * Kết quả: Cấu trúc dữ liệu đã được làm sạch các trường nhạy cảm.
     */
    private Object redact(Object value, boolean allowPrivate) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> clean = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                String name = String.valueOf(key);
                String normalized = name.replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
                // Luôn ẩn các trường xác thực/bí mật bất kể vai trò người đọc
                boolean secret = normalized.contains("password") || normalized.contains("secret")
                    || normalized.contains("token") || Set.of("authorization", "cookie").contains(normalized);
                // Các trường thông tin cá nhân chỉ ẩn khi người xem không đủ quyền
                boolean privateField = Set.of("identitynumber", "address", "homeaddress", "cccd").contains(normalized);
                clean.put(name, secret || (privateField && !allowPrivate) ? "[REDACTED]" : redact(item, allowPrivate));
            });
            return clean;
        }
        if (value instanceof List<?> list) return list.stream().map(item -> redact(item, allowPrivate)).toList();
        return value;
    }

    /**
     * Chức năng: Áp dụng bộ lọc bảo mật snapshot cho cả hai cột dữ liệu trước/sau của một dòng audit.
     * Đầu vào: tên bảng, khóa bản ghi và map dữ liệu dòng gốc.
     * Kết quả: Bản sao Map với beforeDataJson và afterDataJson đã được xử lý ẩn thông tin nhạy cảm.
     */
    public Map<String, Object> row(String table, String key, Map<String, Object> source) {
        var result = new LinkedHashMap<>(source);
        for (String field : List.of("beforeDataJson", "afterDataJson")) {
            Object value = result.get(field);
            if (value != null) result.put(field, snapshot(table, key, value.toString()));
        }
        return result;
    }
}
