import {
  ContractReport,
  EmployeeMovement,
  EmployeeReport,
  GroupRow,
  PayrollReport,
  ReportDepartment,
  ReportFilters,
  ReportType,
  WorkReport
} from '../../services/report.service';
import { formatMoney } from '../../services/report-format';

export interface ExcelPreviewCell {
  value: string;
  align?: 'left' | 'right';
}

export interface ExcelPreviewSheet {
  name: string;
  label: string;
  columns: string[];
  rows: ExcelPreviewCell[][];
}

export interface ExcelPreviewData {
  type: ReportType;
  fileName: string;
  reportTitle: string;
  filterSummary: string;
  sheets: ExcelPreviewSheet[];
}

export interface ExcelPreviewInput {
  type: ReportType;
  filters: ReportFilters;
  departments: ReportDepartment[];
  employeeReport: EmployeeReport | null;
  movements: EmployeeMovement[];
  contractReport: ContractReport | null;
  workReport: WorkReport | null;
  payrollReport: PayrollReport | null;
}

const FORMAT_NOTE_ROWS: [string, string][] = [
  ['Định dạng', 'Ngày theo ISO yyyy-MM-dd. ID kỳ/batch và số vượt độ chính xác Excel được lưu dạng chữ.'],
  ['Độ chính xác', 'Tiền và giờ hiển thị 4 chữ số thập phân; ô dạng chữ giữ nguyên giá trị thập phân.']
];

function cell(value: string | number | null | undefined, align: 'left' | 'right' = 'left'): ExcelPreviewCell {
  return { value: value === null || value === undefined ? '' : String(value), align };
}

function numCell(value: number | null | undefined): ExcelPreviewCell {
  return { value: value === null || value === undefined ? '' : String(value), align: 'right' };
}

function moneyCell(value: string | null | undefined): ExcelPreviewCell {
  if (value === null || value === undefined || value === '') return cell('0', 'right');
  return { value: formatMoney(String(value)), align: 'right' };
}

function makeFilterSheet(reportName: string, rows: [string, string | number][]): ExcelPreviewSheet {
  const allRows = [
    ['Báo cáo', reportName],
    ...rows,
    ...FORMAT_NOTE_ROWS
  ];
  return {
    name: 'Bo loc',
    label: 'Bộ lọc & Quy tắc',
    columns: ['Bộ lọc / quy tắc', 'Giá trị áp dụng'],
    rows: allRows.map(([k, v]) => [cell(k), cell(v)])
  };
}

function sortEmployeeGroups(rows: GroupRow[]): GroupRow[] {
  return [...rows].sort((a, b) => {
    if (a.groupId === null && b.groupId === null) return 0;
    if (a.groupId === null) return 1;
    if (b.groupId === null) return -1;
    return a.groupId - b.groupId;
  });
}

function makeEmployeeGroupSheet(name: string, label: string, rows: GroupRow[]): ExcelPreviewSheet {
  return {
    name,
    label,
    columns: ['ID nhóm', 'Mã nhóm', 'Tên nhóm', 'Số nhân viên'],
    rows: sortEmployeeGroups(rows).map(row => [
      numCell(row.groupId),
      cell(row.groupCode),
      cell(row.groupName),
      numCell(row.employeeCount)
    ])
  };
}

function departmentLabel(filters: ReportFilters, departments: ReportDepartment[]): string {
  if (!filters.departmentId) return 'Toàn trung tâm';
  const found = departments.find(d => String(d.id) === String(filters.departmentId));
  return found ? `${found.name} (ID ${found.id})` : `Phòng ban ID ${filters.departmentId}`;
}

export function excelColumnLetter(index: number): string {
  let n = index;
  let label = '';
  while (n >= 0) {
    label = String.fromCharCode(65 + (n % 26)) + label;
    n = Math.floor(n / 26) - 1;
  }
  return label;
}

export function buildExcelPreview(input: ExcelPreviewInput): ExcelPreviewData | null {
  const { type, filters, departments } = input;
  const deptText = departmentLabel(filters, departments);

  if (type === 'employees' && input.employeeReport) {
    const r = input.employeeReport;
    const sheets: ExcelPreviewSheet[] = [
      makeFilterSheet('Thống kê nhân viên', [
        ['Phạm vi bộ lọc', filters.departmentId ? `Phòng ban ID ${filters.departmentId}` : 'Toàn trung tâm.'],
        ['Phân công hiện tại', 'effective_from <= ngày chạy báo cáo < effective_to; effective_to có thể để trống.'],
        ['Chưa có phân công', 'Nhân viên chưa có phân công hiệu lực được xếp nhóm CHUA_PHAN_CONG.'],
        ['Phân nhóm', 'Phòng ban, chức vụ, trạng thái, trình độ']
      ]),
      makeEmployeeGroupSheet('Theo phong ban', 'Theo phòng ban', r.byDepartment),
      makeEmployeeGroupSheet('Theo chuc vu', 'Theo chức vụ', r.byPosition),
      makeEmployeeGroupSheet('Theo trang thai', 'Theo trạng thái', r.byStatus),
      makeEmployeeGroupSheet('Theo trinh do', 'Theo trình độ', r.byQualification)
    ];
    if (input.movements) {
      sheets.push({
        name: 'Ky bien dong',
        label: 'Kỳ biến động',
        columns: ['Bộ lọc / quy tắc', 'Giá trị áp dụng'],
        rows: [
          [cell('Từ ngày'), cell(filters.fromDate)],
          [cell('Đến ngày'), cell(filters.toDate)],
          [cell('Nguồn dữ liệu'), cell('Ngày vào làm và ngày nghỉ hiện lưu trên hồ sơ; không tách các lần tái tuyển dụng.')]
        ]
      });
      sheets.push({
        name: 'Bien dong',
        label: 'Biến động nhân sự',
        columns: ['Tháng', 'Vào làm', 'Nghỉ việc'],
        rows: input.movements.map(m => [cell(m.month), numCell(m.hired), numCell(m.terminated)])
      });
    }
    return {
      type,
      fileName: 'employees-report.xlsx',
      reportTitle: 'Báo cáo Nhân sự',
      filterSummary: `${deptText} · Kỳ biến động: ${filters.fromDate} → ${filters.toDate}`,
      sheets
    };
  }

  if (type === 'contracts' && input.contractReport) {
    const r = input.contractReport;
    const sheets: ExcelPreviewSheet[] = [
      makeFilterSheet('Thống kê hợp đồng', [
        ['Từ ngày (fromDate)', r.fromDate],
        ['Đến ngày (toDate)', r.toDate],
        ['Ngày báo cáo (reportDate)', r.reportDate],
        ['Phòng ban (departmentId)', r.departmentId === null ? 'Tất cả phòng ban' : String(r.departmentId)],
        ['Phân công dùng lọc phòng ban', 'Có phần thời gian chung giữa phân công, kỳ lọc và hợp đồng; mỗi hợp đồng chỉ đếm một lần.'],
        ['Số ngày sắp hết hạn (expiringWithinDays)', r.expiringWithinDays]
      ]),
      {
        name: 'Chi tieu',
        label: 'Chỉ tiêu hợp đồng',
        columns: ['Chỉ tiêu', 'Số hợp đồng'],
        rows: [
          [cell('Tổng hợp đồng'), numCell(r.contractCount)],
          [cell('Hợp đồng hiệu lực'), numCell(r.effectiveCount)],
          [cell('Hợp đồng sắp hết hạn'), numCell(r.expiringCount)]
        ]
      }
    ];
    return {
      type,
      fileName: 'contracts-report.xlsx',
      reportTitle: 'Báo cáo Hợp đồng',
      filterSummary: `${deptText} · ${r.fromDate} → ${r.toDate} · Ngày đánh giá: ${r.reportDate}`,
      sheets
    };
  }

  if (type === 'work' && input.workReport) {
    const r = input.workReport;
    const sheets: ExcelPreviewSheet[] = [
      makeFilterSheet('Thống kê công/nghỉ/tăng ca', [
        ['Từ ngày (fromDate)', r.fromDate],
        ['Đến ngày (toDate, bao gồm)', r.toDate],
        ['Phạm vi', filters.departmentId ? `Phòng ban ID ${filters.departmentId} theo ngày phát sinh.` : 'Toàn trung tâm.'],
        ['Công/vắng', 'Đếm bản ghi đã xác nhận; một nhân viên có thể có nhiều bản ghi trong ngày.'],
        ['Giờ nghỉ phép', 'Thời lượng trong đơn đã duyệt giao với kỳ; chưa quy đổi theo lịch làm việc.'],
        ['Giờ tăng ca', 'Thời gian thực tế đã duyệt và xác nhận giao với kỳ; phân bổ phút nghỉ theo tỷ lệ thời lượng.']
      ]),
      {
        name: 'Chi tieu',
        label: 'Chỉ tiêu công & thời gian',
        columns: ['Chỉ tiêu', 'Giá trị', 'Đơn vị'],
        rows: [
          [cell('Bản ghi đi làm đã xác nhận'), numCell(r.confirmedWorkDays), cell('Bản ghi')],
          [cell('Bản ghi vắng đã xác nhận'), numCell(r.confirmedAbsentDays), cell('Bản ghi')],
          [cell('Đơn nghỉ phép đã duyệt'), numCell(r.approvedLeaveRequests), cell('Đơn')],
          [cell('Thời lượng nghỉ phép đã duyệt'), numCell(r.approvedLeaveHours), cell('Giờ')],
          [cell('Đơn tăng ca đã duyệt và xác nhận'), numCell(r.approvedOvertimeRequests), cell('Đơn')],
          [cell('Giờ tăng ca sau phân bổ phút nghỉ'), numCell(r.approvedOvertimeHours), cell('Giờ')]
        ]
      }
    ];
    return {
      type,
      fileName: 'work-report.xlsx',
      reportTitle: 'Báo cáo Công & Thời gian',
      filterSummary: `${deptText} · ${r.fromDate} → ${r.toDate}`,
      sheets
    };
  }

  if (type === 'payroll' && input.payrollReport) {
    const r = input.payrollReport;
    const totals = r.totals;
    const sheets: ExcelPreviewSheet[] = [
      makeFilterSheet('Báo cáo quỹ lương', [
        ['Từ ngày (fromDate)', r.fromDate],
        ['Đến ngày (toDate, bao gồm)', r.toDate],
        ['Chọn kỳ', 'Chỉ lấy kỳ nằm trọn trong khoảng lọc.'],
        ['Trạng thái và phiên bản', 'Chỉ lấy batch DA_CHOT mới nhất của mỗi kỳ.'],
        ['Ngày cuối kỳ', 'Theo ngày kết thúc đã lưu của kỳ lương; bao gồm ngày cuối như luồng chốt lương.'],
        ['Phụ cấp và thưởng', 'Đã nằm trong quỹ lương trước khấu trừ; không cộng thêm lần nữa.'],
        ['Số bản ghi lương', 'Là tổng bản ghi qua các kỳ, không phải số nhân viên duy nhất.'],
        ['Phạm vi', filters.departmentId ? `Phòng ban ID ${filters.departmentId}; chỉ gồm nhân viên thuộc phòng trong toàn bộ kỳ lương.` : 'Toàn trung tâm.']
      ]),
      {
        name: 'Tong hop',
        label: 'Tổng hợp quỹ lương',
        columns: ['Chỉ tiêu', 'Giá trị'],
        rows: [
          [cell('Số batch đã chốt'), numCell(r.batchCount)],
          [cell('Số bản ghi lương'), numCell(r.payrollRecordCount)],
          [cell('Quỹ lương trước khấu trừ'), moneyCell(totals.grossPayroll)],
          [cell('Phụ cấp (đã gồm trong quỹ lương)'), moneyCell(totals.allowances)],
          [cell('Thưởng (đã gồm trong quỹ lương)'), moneyCell(totals.bonuses)],
          [cell('Khấu trừ'), moneyCell(totals.deductions)],
          [cell('Thực nhận'), moneyCell(totals.netPayroll)]
        ]
      },
      {
        name: 'Theo batch',
        label: 'Chi tiết theo batch',
        columns: [
          'ID kỳ',
          'Mã kỳ',
          'Ngày bắt đầu kỳ',
          'Ngày kết thúc kỳ',
          'ID batch',
          'Phiên bản',
          'Số bản ghi lương',
          'Quỹ lương trước khấu trừ',
          'Phụ cấp (đã gồm)',
          'Thưởng (đã gồm)',
          'Khấu trừ',
          'Thực nhận'
        ],
        rows: r.batches.map(batch => [
          cell(batch.periodId),
          cell(batch.periodCode),
          cell(batch.periodStart),
          cell(batch.periodEnd),
          cell(batch.batchId),
          numCell(batch.versionNo),
          numCell(batch.employeeCount),
          moneyCell(batch.totals.grossPayroll),
          moneyCell(batch.totals.allowances),
          moneyCell(batch.totals.bonuses),
          moneyCell(batch.totals.deductions),
          moneyCell(batch.totals.netPayroll)
        ])
      }
    ];
    return {
      type,
      fileName: 'payroll-report.xlsx',
      reportTitle: 'Báo cáo Quỹ lương',
      filterSummary: `${deptText} · ${r.fromDate} → ${r.toDate} · ${r.batchCount} batch`,
      sheets
    };
  }

  return null;
}
