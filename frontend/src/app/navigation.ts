// Menu giao diện; quyền truy cập vẫn được kiểm tra tại backend.
export interface NavigationLink {
  path: string;
  label: string;
  roles?: string[];
  permissions?: string[];
  badge?: number;
}

export interface NavigationItem {
  id: string;
  label: string;
  roles?: string[];
  path?: string;
  children?: NavigationLink[];
}

export const navigation: NavigationItem[] = [
  { id: 'overview', path: 'overview', label: 'Tổng quan' },
  {
    id: 'personnel', label: 'Nhân sự', children: [
      { path: 'employees', label: 'Nhân viên' },
      {path:'assignments',label:'Phân công / Điều chuyển'},
      {path:'certificates',label:'Bằng cấp / Chứng chỉ'},
      { path: 'contracts', label: 'Hợp đồng' },
      
      { path: 'decisions', label: 'Khen thưởng / Kỷ luật' }
    ]
  },
  {
    id: 'time', label: 'Thời gian & Nghỉ phép', children: [
      
      { path: 'schedules', label: 'Lịch làm việc' },
      { path: 'attendance', label: 'Chấm công' },
      { path: 'attendance/summary', label: 'Tổng hợp công theo kỳ' },
      { path: 'overtime', label: 'Tăng ca' },
      { path: 'requests', label: 'Quản lý đơn từ' },
      
      {path:'leave-entitlements',label:'Quỹ phép'}
    ]
  },
  {
    id: 'pay', label: 'Lương & Phúc lợi', children: [
      { path: 'payroll', label: 'Tiền lương' },
      { path: 'allowances', label: 'Phụ cấp' },
      { path: 'payslips', label: 'Phiếu lương' }
    ]
  },
  { id: 'projects', path: 'projects', label: 'Quản lý Dự án', roles: ['ADMIN', 'HR'] },
  {
    id: 'organization', label: 'Danh mục dùng chung', children: [
      { path: 'departments', label: 'Phòng ban' },
      { path: 'positions', label: 'Chức vụ' },
      { path: 'qualifications', label: 'Trình độ' },
      { path: 'department-catalog', label: 'Danh mục phòng ban' },
      { path: 'contract-types', label: 'Loại hợp đồng' },
      { path: 'leave-types', label: 'Loại nghỉ phép' },
      { path: 'work-shifts', label: 'Danh mục ca' }
    ]
  },
  { id: 'reports', path: 'reports', label: 'Báo cáo', roles: ['ADMIN'] },
  {
    id: 'system', label: 'Hệ thống', children: [
      { path: 'accounts', label: 'Tài khoản và phân quyền', roles:['ADMIN'] },
      { path: 'connection', label: 'Kiểm tra kết nối', roles:['ADMIN'] },
      {path:'audit',label:'Lịch sử thay đổi'}
    ]
  }
];
