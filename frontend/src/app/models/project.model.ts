export type ProjectStatus = 'CHUAN_BI' | 'DANG_THUC_HIEN' | 'HOAN_THANH';

export type ProjectMemberRole = 'TRUONG_DU_AN' | 'THANH_VIEN';

export type ProjectPriority = 'THAP' | 'TRUNG_BINH' | 'CAO' | 'KHAN_CAP';

export type ProjectTaskStatus = 'CAN_LAM' | 'DANG_LAM' | 'CHO_DUYET' | 'HOAN_THANH';

export type ProjectIssueType = 'RUI_RO' | 'PHAT_SINH';

export type ProjectIssueSeverity = 'THAP' | 'TRUNG_BINH' | 'CAO' | 'NGHIEM_TRONG';

export type ProjectIssueStatus = 'MO' | 'DANG_XU_LY' | 'DA_GIAI_QUYET';

export type ProjectExpenseStatus = 'CHO_DUYET' | 'DA_DUYET' | 'TU_CHOI';

export interface ProjectResponse {
  projectId: number;
  projectCode: string;
  projectName: string;
  description: string | null;
  startDate: string;
  endDate: string | null;
  status: ProjectStatus;
  budgetAmount?: number;
  progressPercent?: number;
  priority?: ProjectPriority;
  activeMemberCount?: number;
  totalMonthlyAllowance?: number;
  totalTaskCount?: number;
  completedTaskCount?: number;
  openIssueCount?: number;
  approvedExpenseTotal?: number;
  createdAt?: string | null;
  updatedAt?: string | null;
}

export interface ProjectRequest {
  projectCode: string;
  projectName: string;
  description: string | null;
  startDate: string;
  endDate: string | null;
  status: ProjectStatus;
  budgetAmount?: number | null;
  progressPercent?: number | null;
  priority?: ProjectPriority;
}

export interface ProjectMemberResponse {
  projectMemberId: number;
  projectId: number;
  employeeId: number;
  employeeCode: string;
  fullName: string;
  departmentName?: string | null;
  positionName?: string | null;
  projectRole: ProjectMemberRole;
  monthlyAllowance: number;
  joinedDate: string;
  leftDate: string | null;
  note?: string | null;
}

export interface ProjectMemberRequest {
  employeeId: number;
  projectRole: ProjectMemberRole;
  monthlyAllowance: number;
  joinedDate: string;
  note?: string | null;
}

export interface ProjectMemberEndRequest {
  leftDate: string;
  note?: string | null;
}

export interface ProjectFilterParams {
  keyword?: string;
  status?: ProjectStatus | '';
}

// ===== TASKS =====

export interface ProjectTaskResponse {
  taskId: number;
  projectId: number;
  assigneeId: number | null;
  assigneeCode: string | null;
  assigneeName: string | null;
  title: string;
  description: string | null;
  priority: ProjectPriority;
  status: ProjectTaskStatus;
  dueDate: string | null;
  completedAt: string | null;
  deliverableUrl: string | null;
  createdBy: number | null;
  createdAt: string;
  projectProgressPercent: number;
}

export interface ProjectTaskRequest {
  assigneeId: number | null;
  title: string;
  description: string | null;
  priority: ProjectPriority;
  status: ProjectTaskStatus;
  dueDate: string | null;
  deliverableUrl: string | null;
}

export interface ProjectTaskStatusUpdateRequest {
  status: ProjectTaskStatus;
  deliverableUrl?: string | null;
}

// ===== PROGRESS REPORTS =====

export interface ProjectProgressReportResponse {
  reportId: number;
  projectId: number;
  reporterId: number;
  reporterCode: string;
  reporterName: string;
  reportDate: string;
  progressPercent: number;
  workDone: string;
  nextPlan: string | null;
  blockers: string | null;
  createdAt: string;
}

export interface ProjectProgressReportRequest {
  reporterId?: number | null;
  reportDate: string;
  progressPercent: number;
  workDone: string;
  nextPlan?: string | null;
  blockers?: string | null;
}

// ===== ISSUES =====

export interface ProjectIssueResponse {
  issueId: number;
  projectId: number;
  reportedById: number;
  reportedByCode: string;
  reportedByName: string;
  assigneeId: number | null;
  assigneeCode: string | null;
  assigneeName: string | null;
  title: string;
  description: string | null;
  issueType: ProjectIssueType;
  severity: ProjectIssueSeverity;
  status: ProjectIssueStatus;
  resolutionNote: string | null;
  createdAt: string;
  resolvedAt: string | null;
}

export interface ProjectIssueRequest {
  reportedById?: number | null;
  assigneeId?: number | null;
  title: string;
  description?: string | null;
  issueType: ProjectIssueType;
  severity: ProjectIssueSeverity;
  status?: ProjectIssueStatus;
  resolutionNote?: string | null;
}

export interface ProjectIssueResolveRequest {
  status: ProjectIssueStatus;
  assigneeId?: number | null;
  resolutionNote?: string | null;
}

// ===== EXPENSES & BUDGET SUMMARY =====

export interface ProjectExpenseResponse {
  expenseId: number;
  projectId: number;
  title: string;
  category: string | null;
  amount: number;
  expenseDate: string;
  status: ProjectExpenseStatus;
  note: string | null;
  createdBy: number | null;
  approvedBy: number | null;
  createdAt: string;
}

export interface ProjectExpenseRequest {
  title: string;
  category?: string | null;
  amount: number;
  expenseDate: string;
  note?: string | null;
}

export interface ProjectExpenseDecisionRequest {
  note?: string | null;
}

export interface ProjectExpenseSummaryResponse {
  projectId: number;
  budgetAmount: number;
  totalMonthlyAllowance: number;
  approvedExpenseTotal: number;
  pendingExpenseTotal: number;
  totalCommittedCost: number;
  remainingBudget: number;
  overBudget: boolean;
  expenses: ProjectExpenseResponse[];
}

// ===== METADATA HIỂN THỊ =====

export const PROJECT_STATUS_META: Record<
  ProjectStatus,
  { label: string; badgeClass: string; dotColor: string }
> = {
  DANG_THUC_HIEN: {
    label: 'Đang thực hiện',
    badgeClass: 'project-badge-active',
    dotColor: '#07558e',
  },
  CHUAN_BI: {
    label: 'Chuẩn bị',
    badgeClass: 'project-badge-preparing',
    dotColor: '#d97706',
  },
  HOAN_THANH: {
    label: 'Hoàn thành',
    badgeClass: 'project-badge-completed',
    dotColor: '#15803d',
  },
};

export const PROJECT_ROLE_LABELS: Record<ProjectMemberRole, string> = {
  TRUONG_DU_AN: 'Trưởng dự án',
  THANH_VIEN: 'Thành viên',
};

export const PROJECT_PRIORITY_META: Record<
  ProjectPriority,
  { label: string; badgeClass: string }
> = {
  THAP: { label: 'Thấp', badgeClass: 'priority-badge-low' },
  TRUNG_BINH: { label: 'Trung bình', badgeClass: 'priority-badge-medium' },
  CAO: { label: 'Cao', badgeClass: 'priority-badge-high' },
  KHAN_CAP: { label: 'Khẩn cấp', badgeClass: 'priority-badge-urgent' },
};

export const PROJECT_TASK_STATUS_META: Record<
  ProjectTaskStatus,
  { label: string; badgeClass: string }
> = {
  CAN_LAM: { label: 'Cần làm', badgeClass: 'task-badge-todo' },
  DANG_LAM: { label: 'Đang làm', badgeClass: 'task-badge-doing' },
  CHO_DUYET: { label: 'Chờ duyệt', badgeClass: 'task-badge-review' },
  HOAN_THANH: { label: 'Hoàn thành', badgeClass: 'task-badge-done' },
};

export const PROJECT_ISSUE_TYPE_LABELS: Record<ProjectIssueType, string> = {
  RUI_RO: 'Rủi ro',
  PHAT_SINH: 'Vấn đề phát sinh',
};

export const PROJECT_ISSUE_SEVERITY_META: Record<
  ProjectIssueSeverity,
  { label: string; badgeClass: string }
> = {
  THAP: { label: 'Thấp', badgeClass: 'severity-badge-low' },
  TRUNG_BINH: { label: 'Trung bình', badgeClass: 'severity-badge-medium' },
  CAO: { label: 'Cao', badgeClass: 'severity-badge-high' },
  NGHIEM_TRONG: { label: 'Nghiêm trọng', badgeClass: 'severity-badge-critical' },
};

export const PROJECT_ISSUE_STATUS_META: Record<
  ProjectIssueStatus,
  { label: string; badgeClass: string }
> = {
  MO: { label: 'Đang mở', badgeClass: 'issue-status-open' },
  DANG_XU_LY: { label: 'Đang xử lý', badgeClass: 'issue-status-progress' },
  DA_GIAI_QUYET: { label: 'Đã giải quyết', badgeClass: 'issue-status-resolved' },
};

export const PROJECT_EXPENSE_STATUS_META: Record<
  ProjectExpenseStatus,
  { label: string; badgeClass: string }
> = {
  CHO_DUYET: { label: 'Chờ duyệt', badgeClass: 'expense-status-pending' },
  DA_DUYET: { label: 'Đã duyệt', badgeClass: 'expense-status-approved' },
  TU_CHOI: { label: 'Từ chối', badgeClass: 'expense-status-rejected' },
};
