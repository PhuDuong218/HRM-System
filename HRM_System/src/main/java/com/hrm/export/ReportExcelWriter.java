package com.hrm.export;

import com.hrm.dto.ContractStatisticsResponse;
import com.hrm.dto.EmployeeStatisticsResponse;
import com.hrm.dto.PayrollStatisticsResponse;
import com.hrm.dto.PayrollStatisticsResponse.Amounts;
import com.hrm.dto.WorkStatisticsResponse;
import com.hrm.repository.projection.EmployeeStatisticsRow;
import com.hrm.service.ReportDepartmentService.Movement;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** Writes only the fields already exposed by an authorized report response. */
/**
 * Thành phần tạo tệp Excel (.xlsx) cho các báo cáo thống kê HRM: nhân sự, hợp đồng, công/nghỉ/tăng ca và quỹ lương.
 * Chỉ xuất đúng các trường dữ liệu đã được kiểm soát phân quyền từ DTO phản hồi báo cáo.
 * Annotation @Component đăng ký Spring Bean để các Controller/Service báo cáo tiêm vào sử dụng.
 */
@Component
public class ReportExcelWriter {

    /**
     * Chức năng: Xuất báo cáo thống kê nhân sự ra tệp Excel với phạm vi mặc định toàn trung tâm.
     * Đầu vào: report là DTO thống kê nhân sự đã tổng hợp.
     * Xử lý & Kết quả: Ủy quyền sang hàm overload với hrScope = false và trả về mảng byte Excel.
     */
    public byte[] employees(EmployeeStatisticsResponse report) {
        return employees(report, false);
    }

    /**
     * Chức năng: Xuất báo cáo thống kê nhân sự ra tệp Excel theo cờ phạm vi quyền của HR.
     * Đầu vào: report (dữ liệu thống kê nhân sự), hrScope (true nếu chỉ thuộc các phòng ban HR phụ trách).
     * Xử lý & Kết quả: Ủy quyền sang hàm overload với departmentId = null.
     */
    public byte[] employees(EmployeeStatisticsResponse report, boolean hrScope) {
        return employees(report, hrScope, null);
    }

    /**
     * Chức năng: Xuất báo cáo thống kê nhân sự theo phòng ban cụ thể, không kèm bảng biến động theo tháng.
     * Đầu vào: report (số liệu thống kê), hrScope (cờ phạm vi HR), departmentId (ID phòng ban lọc nếu có).
     * Xử lý & Kết quả: Ủy quyền sang hàm đầy đủ với các tham số biến động đặt bằng null.
     */
    public byte[] employees(EmployeeStatisticsResponse report, boolean hrScope, Long departmentId) {
        return employees(report,hrScope,departmentId,null,null,null);
    }

    /**
     * Chức năng: Tạo tệp Excel thống kê nhân sự hoàn chỉnh gồm sheet bộ lọc, các sheet phân nhóm và sheet biến động (nếu có).
     * Đầu vào: report (thống kê nhân sự), hrScope (phạm vi HR), departmentId (lọc phòng ban), fromDate/toDate và movements (biến động vào/nghỉ).
     * Xử lý & Kết quả: Dùng helper write(...) để dựng workbook nhiều sheet bằng Apache POI và trả về mảng byte .xlsx.
     */
    public byte[] employees(EmployeeStatisticsResponse report, boolean hrScope, Long departmentId,
            java.time.LocalDate fromDate, java.time.LocalDate toDate, List<Movement> movements) {
        return write(book -> {
            book.filters("Thống kê nhân viên", List.of(
                    row("Phạm vi bộ lọc", departmentId != null ? "Phòng ban ID " + departmentId : hrScope ? "Các phòng ban được giao cho HR." : "Toàn trung tâm."),
                    row("Phân công hiện tại", "effective_from <= ngày chạy báo cáo < effective_to; effective_to có thể để trống."),
                    row("Chưa có phân công", "Nhân viên chưa có phân công hiệu lực được xếp nhóm CHUA_PHAN_CONG."),
                    row("Phân nhóm", "Phòng ban, chức vụ, trạng thái, trình độ")));
            book.employeeGroups("Theo phong ban", report.byDepartment());
            book.employeeGroups("Theo chuc vu", report.byPosition());
            book.employeeGroups("Theo trang thai", report.byStatus());
            book.employeeGroups("Theo trinh do", report.byQualification());
            // Chỉ tạo thêm sheet kỳ biến động và bảng số liệu vào làm/nghỉ việc khi có dữ liệu biến động
            if (movements != null) {
                book.table("Ky bien dong",new String[]{"Bộ lọc / quy tắc","Giá trị áp dụng"},List.of(row("Từ ngày",fromDate.toString()),row("Đến ngày",toDate.toString()),
                    row("Nguồn dữ liệu","Ngày vào làm và ngày nghỉ hiện lưu trên hồ sơ; không tách các lần tái tuyển dụng.")));
                List<Object[]> rows=new ArrayList<>();
                for(var movement:movements)rows.add(row(movement.month(),movement.hired(),movement.terminated()));
                book.table("Bien dong",new String[]{"Tháng","Vào làm","Nghỉ việc"},rows);
            }
        });
    }

    /**
     * Chức năng: Xuất báo cáo thống kê hợp đồng lao động ra Excel với phạm vi mặc định toàn trung tâm.
     * Đầu vào: report là DTO thống kê hợp đồng.
     * Xử lý & Kết quả: Ủy quyền sang hàm overload với hrScope = false.
     */
    public byte[] contracts(ContractStatisticsResponse report) {
        return contracts(report, false);
    }

    /**
     * Chức năng: Tạo tệp Excel thống kê hợp đồng gồm sheet bộ lọc/quy tắc đếm và sheet chỉ tiêu (tổng, hiệu lực, sắp hết hạn).
     * Đầu vào: report (số liệu thống kê hợp đồng) và hrScope (cờ phạm vi phòng ban được giao cho HR).
     * Xử lý & Kết quả: Dựng workbook qua write(...) và trả về mảng byte Excel.
     */
    public byte[] contracts(ContractStatisticsResponse report, boolean hrScope) {
        return write(book -> {
            book.filters("Thống kê hợp đồng", List.of(
                    row("Từ ngày (fromDate)", report.fromDate().toString()),
                    row("Đến ngày (toDate)", report.toDate().toString()),
                    row("Ngày báo cáo (reportDate)", report.reportDate().toString()),
                    row("Phòng ban (departmentId)", report.departmentId() == null
                            ? (hrScope ? "Tất cả phòng ban được giao cho HR" : "Tất cả phòng ban") : report.departmentId().toString()),
                    row("Phân công dùng lọc phòng ban", "Có phần thời gian chung giữa phân công, kỳ lọc và hợp đồng; mỗi hợp đồng chỉ đếm một lần."),
                    row("Số ngày sắp hết hạn (expiringWithinDays)", report.expiringWithinDays())));
            book.table("Chi tieu", new String[]{"Chỉ tiêu", "Số hợp đồng"}, List.of(
                    row("Tổng hợp đồng", report.contractCount()),
                    row("Hợp đồng hiệu lực", report.effectiveCount()),
                    row("Hợp đồng sắp hết hạn", report.expiringCount())));
        });
    }

    /**
     * Chức năng: Xuất báo cáo thống kê công, nghỉ phép và tăng ca ra Excel theo phạm vi mặc định toàn trung tâm.
     * Đầu vào: report là DTO thống kê công/nghỉ/tăng ca.
     * Xử lý & Kết quả: Ủy quyền sang hàm overload với hrScope = false.
     */
    public byte[] work(WorkStatisticsResponse report) {
        return work(report, false);
    }

    /**
     * Chức năng: Xuất báo cáo thống kê công, nghỉ phép và tăng ca theo phạm vi quyền của người dùng.
     * Đầu vào: report (dữ liệu thống kê) và hrScope (cờ phạm vi HR).
     * Xử lý & Kết quả: Ủy quyền sang hàm overload với departmentId = null.
     */
    public byte[] work(WorkStatisticsResponse report, boolean hrScope) {
        return work(report, hrScope, null);
    }

    /**
     * Chức năng: Tạo tệp Excel thống kê ngày công, ngày vắng, giờ nghỉ phép và giờ tăng ca đã duyệt/xác nhận.
     * Đầu vào: report (chỉ số thống kê), hrScope (cờ phạm vi HR), departmentId (ID phòng ban lọc nếu có).
     * Xử lý & Kết quả: Ghi sheet bộ lọc/quy tắc nghiệp vụ và sheet chỉ tiêu chi tiết, trả về mảng byte .xlsx.
     */
    public byte[] work(WorkStatisticsResponse report, boolean hrScope, Long departmentId) {
        return write(book -> {
            book.filters("Thống kê công/nghỉ/tăng ca", List.of(
                    row("Từ ngày (fromDate)", report.fromDate().toString()),
                    row("Đến ngày (toDate, bao gồm)", report.toDate().toString()),
                    row("Phạm vi", departmentId != null ? "Phòng ban ID " + departmentId + " theo ngày phát sinh." : hrScope ? "Các phòng ban được giao cho HR theo ngày phát sinh." : "Toàn trung tâm."),
                    row("Công/vắng", "Đếm bản ghi đã xác nhận; một nhân viên có thể có nhiều bản ghi trong ngày."),
                    row("Giờ nghỉ phép", "Thời lượng trong đơn đã duyệt giao với kỳ; chưa quy đổi theo lịch làm việc."),
                    row("Giờ tăng ca", "Thời gian thực tế đã duyệt và xác nhận giao với kỳ; phân bổ phút nghỉ theo tỷ lệ thời lượng.")));
            book.table("Chi tieu", new String[]{"Chỉ tiêu", "Giá trị", "Đơn vị"}, List.of(
                    row("Bản ghi đi làm đã xác nhận", report.confirmedWorkDays(), "Bản ghi"),
                    row("Bản ghi vắng đã xác nhận", report.confirmedAbsentDays(), "Bản ghi"),
                    row("Đơn nghỉ phép đã duyệt", report.approvedLeaveRequests(), "Đơn"),
                    row("Thời lượng nghỉ phép đã duyệt", report.approvedLeaveHours(), "Giờ"),
                    row("Đơn tăng ca đã duyệt và xác nhận", report.approvedOvertimeRequests(), "Đơn"),
                    row("Giờ tăng ca sau phân bổ phút nghỉ", report.approvedOvertimeHours(), "Giờ")));
        });
    }

    /**
     * Chức năng: Xuất báo cáo quỹ lương ra Excel với phạm vi mặc định toàn trung tâm.
     * Đầu vào: report là DTO thống kê quỹ lương và các batch lương đã chốt.
     * Xử lý & Kết quả: Ủy quyền sang hàm overload với hrScope = false.
     */
    public byte[] payroll(PayrollStatisticsResponse report) {
        return payroll(report, false);
    }

    /**
     * Chức năng: Xuất báo cáo quỹ lương ra Excel theo phạm vi quyền xem (HR hoặc toàn hệ thống).
     * Đầu vào: report (dữ liệu quỹ lương) và hrScope (cờ phạm vi phòng ban HR).
     * Xử lý & Kết quả: Ủy quyền sang hàm overload với departmentId = null.
     */
    public byte[] payroll(PayrollStatisticsResponse report, boolean hrScope) {
        return payroll(report, hrScope, null);
    }

    /**
     * Chức năng: Tạo tệp Excel báo cáo quỹ lương gồm sheet quy tắc/bộ lọc, sheet tổng hợp quỹ lương và sheet chi tiết theo từng batch lương đã chốt (DA_CHOT).
     * Đầu vào: report (tổng hợp và danh sách batch lương), hrScope (phạm vi HR), departmentId (ID phòng ban lọc nếu có).
     * Xử lý & Kết quả: Dựng các bảng tổng hợp và chi tiết qua Book, trả về mảng byte tệp Excel.
     */
    public byte[] payroll(PayrollStatisticsResponse report, boolean hrScope, Long departmentId) {
        return write(book -> {
            book.filters("Báo cáo quỹ lương", List.of(
                    row("Từ ngày (fromDate)", report.fromDate().toString()),
                    row("Đến ngày (toDate, bao gồm)", report.toDate().toString()),
                    row("Chọn kỳ", "Chỉ lấy kỳ nằm trọn trong khoảng lọc."),
                    row("Trạng thái và phiên bản", "Chỉ lấy batch DA_CHOT mới nhất của mỗi kỳ."),
                    row("Ngày cuối kỳ", "Theo ngày kết thúc đã lưu của kỳ lương; bao gồm ngày cuối như luồng chốt lương."),
                    row("Phụ cấp và thưởng", "Đã nằm trong quỹ lương trước khấu trừ; không cộng thêm lần nữa."),
                    row("Số bản ghi lương", "Là tổng bản ghi qua các kỳ, không phải số nhân viên duy nhất."),
                    row("Phạm vi", departmentId != null ? "Phòng ban ID " + departmentId + "; chỉ gồm nhân viên thuộc phòng trong toàn bộ kỳ lương." : hrScope ? "Chỉ gồm nhân viên thuộc phòng được giao trong toàn bộ kỳ lương; kỳ chuyển phòng không được tính." : "Toàn trung tâm.")));
            Amounts totals = report.totals();
            book.table("Tong hop", new String[]{"Chỉ tiêu", "Giá trị"}, List.of(
                    row("Số batch đã chốt", report.batchCount()),
                    row("Số bản ghi lương", report.payrollRecordCount()),
                    row("Quỹ lương trước khấu trừ", totals.grossPayroll()),
                    row("Phụ cấp (đã gồm trong quỹ lương)", totals.allowances()),
                    row("Thưởng (đã gồm trong quỹ lương)", totals.bonuses()),
                    row("Khấu trừ", totals.deductions()),
                    row("Thực nhận", totals.netPayroll())));
            List<Object[]> batches = new ArrayList<>();
            for (PayrollStatisticsResponse.BatchSummary batch : report.batches()) {
                Amounts amounts = batch.totals();
                batches.add(row(textId(batch.periodId()), batch.periodCode(), batch.periodStart().toString(),
                        batch.periodEnd().toString(), textId(batch.batchId()), batch.versionNo(),
                        batch.employeeCount(), amounts.grossPayroll(), amounts.allowances(), amounts.bonuses(),
                        amounts.deductions(), amounts.netPayroll()));
            }
            book.table("Theo batch", new String[]{"ID kỳ", "Mã kỳ", "Ngày bắt đầu kỳ",
                    "Ngày kết thúc kỳ", "ID batch", "Phiên bản", "Số bản ghi lương",
                    "Quỹ lương trước khấu trừ", "Phụ cấp (đã gồm)", "Thưởng (đã gồm)", "Khấu trừ", "Thực nhận"}, batches);
        });
    }

    /**
     * Chức năng: Hàm lõi mở workbook Excel (XSSFWorkbook), thực thi callback điền nội dung và xuất ra mảng byte.
     * Đầu vào: content là Consumer nhận đối tượng Book để tạo các sheet dữ liệu.
     * Xử lý & Kết quả: Tự động đóng tài nguyên qua try-with-resources; trả về byte[] hoặc ném IllegalStateException nếu gặp lỗi I/O.
     */
    private byte[] write(Consumer<Book> content) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            content.accept(new Book(workbook));
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Không thể tạo tệp Excel báo cáo", exception);
        }
    }

    /**
     * Chức năng: Hàm tiện ích gom các giá trị cột thành một mảng đại diện cho một dòng Excel.
     * Đầu vào: values là các giá trị ô trên cùng một hàng.
     * Xử lý & Kết quả: Trả về mảng Object[].
     */
    private static Object[] row(Object... values) {
        return values;
    }

    /**
     * Chức năng: Chuyển ID kiểu Long sang chuỗi text để tránh Excel làm tròn hoặc hiển thị dạng số mũ với ID lớn.
     * Đầu vào: id cần chuyển đổi (có thể null).
     * Xử lý & Kết quả: Trả về chuỗi rỗng nếu null, ngược lại trả về id.toString().
     */
    private static String textId(Long id) {
        return id == null ? "" : id.toString();
    }

    /**
     * Lớp nội bộ đóng gói XSSFWorkbook cùng các CellStyle chuẩn để tạo và định dạng các sheet báo cáo thống nhất.
     */
    private static final class Book {
        private final XSSFWorkbook workbook;
        private final CellStyle normal;
        private final CellStyle header;
        private final CellStyle decimal;
        private final CellStyle integer;

        /**
         * Chức năng: Khởi tạo các CellStyle dùng chung (chữ thường xuống dòng, tiêu đề nền xanh chữ trắng, số thập phân 4 chữ số, số nguyên).
         * Đầu vào: workbook Apache POI đang thao tác.
         * Xử lý & Kết quả: Thiết lập sẵn style normal, header, decimal và integer gắn với workbook.
         */
        private Book(XSSFWorkbook workbook) {
            this.workbook = workbook;
            normal = workbook.createCellStyle();
            normal.setWrapText(true);
            normal.setVerticalAlignment(VerticalAlignment.TOP);
            header = workbook.createCellStyle();
            header.cloneStyleFrom(normal);
            header.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Font font = workbook.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            header.setFont(font);
            decimal = workbook.createCellStyle();
            decimal.cloneStyleFrom(normal);
            decimal.setDataFormat(workbook.createDataFormat().getFormat("#,##0.0000"));
            integer = workbook.createCellStyle();
            integer.cloneStyleFrom(normal);
            integer.setDataFormat(workbook.createDataFormat().getFormat("0"));
        }

        /**
         * Chức năng: Tạo sheet "Bo loc" ghi lại tên báo cáo, bộ lọc áp dụng, quy tắc nghiệp vụ và lưu ý định dạng số/ngày.
         * Đầu vào: reportName (tên báo cáo) và filters (danh sách dòng thông tin bộ lọc).
         * Xử lý & Kết quả: Dựng bảng 2 cột và chỉnh độ rộng cột, chiều cao dòng phù hợp nội dung dài.
         */
        private void filters(String reportName, List<Object[]> filters) {
            List<Object[]> rows = new ArrayList<>();
            rows.add(row("Báo cáo", reportName));
            rows.addAll(filters);
            rows.add(row("Định dạng", "Ngày theo ISO yyyy-MM-dd. ID kỳ/batch và số vượt độ chính xác Excel được lưu dạng chữ."));
            rows.add(row("Độ chính xác", "Tiền và giờ hiển thị 4 chữ số thập phân; ô dạng chữ giữ nguyên giá trị thập phân."));
            Sheet sheet = table("Bo loc", new String[]{"Bộ lọc / quy tắc", "Giá trị áp dụng"}, rows);
            sheet.setColumnWidth(0, 48 * 256);
            sheet.setColumnWidth(1, 105 * 256);
            for (int index = 1; index <= rows.size(); index++) {
                sheet.getRow(index).setHeightInPoints(42);
            }
        }

        /**
         * Chức năng: Tạo một sheet thống kê nhân viên theo tiêu chí phân nhóm (phòng ban, chức vụ, trạng thái hoặc trình độ).
         * Đầu vào: name (tên sheet) và groups (danh sách bản ghi EmployeeStatisticsRow).
         * Xử lý & Kết quả: Sắp xếp ổn định theo groupId (nhóm null xếp cuối) rồi xuất thành bảng 4 cột.
         */
        private void employeeGroups(String name, List<EmployeeStatisticsRow> groups) {
            List<Object[]> rows = new ArrayList<>();
            List<EmployeeStatisticsRow> sortedGroups = groups.stream()
                    .sorted(Comparator.comparing(EmployeeStatisticsRow::getGroupId,
                            Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList();
            for (EmployeeStatisticsRow group : sortedGroups) {
                rows.add(row(group.getGroupId(), group.getGroupCode(), group.getGroupName(), group.getEmployeeCount()));
            }
            Sheet sheet = table(name, new String[]{"ID nhóm", "Mã nhóm", "Tên nhóm", "Số nhân viên"}, rows);
            sheet.setColumnWidth(0, 24 * 256);
            sheet.setColumnWidth(2, 48 * 256);
        }

        /**
         * Chức năng: Dựng một sheet dạng bảng chuẩn có dòng tiêu đề, các dòng dữ liệu, cố định hàng đầu và bật AutoFilter.
         * Đầu vào: name (tên sheet), headings (mảng tiêu đề cột), values (danh sách các hàng dữ liệu).
         * Xử lý & Kết quả: Trả về đối tượng Sheet đã hoàn thiện định dạng.
         */
        private Sheet table(String name, String[] headings, List<Object[]> values) {
            Sheet sheet = workbook.createSheet(name);
            Row first = sheet.createRow(0);
            first.setHeightInPoints(36);
            for (int column = 0; column < headings.length; column++) {
                Cell cell = first.createCell(column);
                cell.setCellStyle(header);
                cell.setCellValue(headings[column]);
                sheet.setColumnWidth(column, (column == 0 ? 44 : 28) * 256);
            }
            for (Object[] items : values) {
                Row target = sheet.createRow(sheet.getLastRowNum() + 1);
                target.setHeightInPoints(32);
                for (int column = 0; column < items.length; column++) {
                    setValue(target.createCell(column), items[column]);
                }
            }
            sheet.createFreezePane(0, 1);
            // Chỉ bật AutoFilter khi bảng có dữ liệu để tránh lỗi vùng lọc rỗng
            if (!values.isEmpty()) {
                sheet.setAutoFilter(new CellRangeAddress(0, sheet.getLastRowNum(), 0, headings.length - 1));
            }
            return sheet;
        }

        /**
         * Chức năng: Ghi giá trị vào ô Excel kèm định dạng phù hợp và chống mất độ chính xác hoặc lỗi công thức.
         * Đầu vào: cell (ô Excel đích) và value (giá trị dữ liệu).
         * Xử lý & Kết quả: Số vượt quá 15 chữ số có nghĩa của Excel được lưu dạng chuỗi nguyên bản; chuỗi ký tự luôn ghi ở chế độ text an toàn.
         */
        private void setValue(Cell cell, Object value) {
            cell.setCellStyle(normal);
            if (value == null) {
                return;
            }
            if (value instanceof BigDecimal amount) {
                // Excel numeric cells retain at most 15 significant decimal digits.
                // Chỉ ghi dạng số nếu số chữ số có nghĩa <= 15 để tránh Excel tự làm tròn sai lệch tiền/giờ
                if (amount.stripTrailingZeros().precision() <= 15 && Double.isFinite(amount.doubleValue())
                        && (amount.signum() == 0 || amount.doubleValue() != 0)) {
                    cell.setCellStyle(decimal);
                    cell.setCellValue(amount.doubleValue());
                } else {
                    cell.setCellValue(amount.toPlainString());
                }
            } else if (value instanceof Long || value instanceof Integer) {
                long count = ((Number) value).longValue();
                // Số nguyên vượt quá 15 chữ số được ghi dạng chuỗi để không mất chữ số cuối
                if (count >= -999_999_999_999_999L && count <= 999_999_999_999_999L) {
                    cell.setCellStyle(integer);
                    cell.setCellValue(count);
                } else {
                    cell.setCellValue(Long.toString(count));
                }
            } else {
                // Explicit string cells do not interpret leading =, +, -, or @ as formulas.
                cell.setCellValue(value.toString());
            }
        }
    }
}
