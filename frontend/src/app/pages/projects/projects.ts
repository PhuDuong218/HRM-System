import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, HostListener, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Subscription } from 'rxjs';
import {
  PROJECT_EXPENSE_STATUS_META,
  PROJECT_ISSUE_SEVERITY_META,
  PROJECT_ISSUE_STATUS_META,
  PROJECT_ISSUE_TYPE_LABELS,
  PROJECT_PRIORITY_META,
  PROJECT_ROLE_LABELS,
  PROJECT_STATUS_META,
  PROJECT_TASK_STATUS_META,
  ProjectExpenseRequest,
  ProjectExpenseResponse,
  ProjectExpenseStatus,
  ProjectExpenseSummaryResponse,
  ProjectIssueRequest,
  ProjectIssueResponse,
  ProjectIssueSeverity,
  ProjectIssueStatus,
  ProjectIssueType,
  ProjectMemberRequest,
  ProjectMemberResponse,
  ProjectMemberRole,
  ProjectPriority,
  ProjectProgressReportRequest,
  ProjectProgressReportResponse,
  ProjectRequest,
  ProjectResponse,
  ProjectStatus,
  ProjectTaskRequest,
  ProjectTaskResponse,
  ProjectTaskStatus,
} from '../../models/project.model';
import { Employee, EmployeeService, errorMessage } from '../../services/employee.service';
import { ProjectService } from '../../services/project.service';
import { employmentApiError } from '../../shared/employment-api-error';
import { PageHeader } from '../../shared/page-header';
import { Pagination } from '../../shared/pagination';
import { RecordWorkspace } from '../../shared/record-workspace';
import { RowViewDirective } from '../../shared/row-view.directive';
import { searchKey } from '../../shared/search-assist.directive';
import { SelectedRowScrollDirective } from '../../shared/selected-row-scroll.directive';
import { TranslatePipe } from '../../shared/translate.pipe';
import { HrmNotice } from '../../shared/ui/notice';

export type ProjectDetailTab = 'members' | 'tasks' | 'reports_issues' | 'expenses';

@Component({
  selector: 'app-projects',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    PageHeader,
    Pagination,
    RecordWorkspace,
    RowViewDirective,
    SelectedRowScrollDirective,
    TranslatePipe,
    HrmNotice,
  ],
  templateUrl: './projects.html',
  styleUrls: ['../work-module.css', '../module-list.css', './projects.css'],
})
export class ProjectsComponent implements OnInit {
  private projectService = inject(ProjectService);
  private employeeService = inject(EmployeeService);
  private destroyRef = inject(DestroyRef);

  readonly statusMeta = PROJECT_STATUS_META;
  readonly statusOptions: ProjectStatus[] = ['DANG_THUC_HIEN', 'CHUAN_BI', 'HOAN_THANH'];
  readonly roleLabels = PROJECT_ROLE_LABELS;
  readonly roleOptions: ProjectMemberRole[] = ['TRUONG_DU_AN', 'THANH_VIEN'];
  readonly priorityMeta = PROJECT_PRIORITY_META;
  readonly priorityOptions: ProjectPriority[] = ['THAP', 'TRUNG_BINH', 'CAO', 'KHAN_CAP'];
  readonly taskStatusMeta = PROJECT_TASK_STATUS_META;
  readonly taskStatusOptions: ProjectTaskStatus[] = ['CAN_LAM', 'DANG_LAM', 'CHO_DUYET', 'HOAN_THANH'];
  readonly issueTypeLabels = PROJECT_ISSUE_TYPE_LABELS;
  readonly issueTypeOptions: ProjectIssueType[] = ['PHAT_SINH', 'RUI_RO'];
  readonly issueSeverityMeta = PROJECT_ISSUE_SEVERITY_META;
  readonly issueSeverityOptions: ProjectIssueSeverity[] = ['NGHIEM_TRONG', 'CAO', 'TRUNG_BINH', 'THAP'];
  readonly issueStatusMeta = PROJECT_ISSUE_STATUS_META;
  readonly issueStatusOptions: ProjectIssueStatus[] = ['MO', 'DANG_XU_LY', 'DA_GIAI_QUYET'];
  readonly expenseStatusMeta = PROJECT_EXPENSE_STATUS_META;
  readonly expenseStatusOptions: ProjectExpenseStatus[] = ['CHO_DUYET', 'DA_DUYET', 'TU_CHOI'];

  // ===== Hướng dẫn quy trình =====
  showWorkflowGuide = true;

  // ===== Danh sách dự án & Bộ lọc =====
  projects: ProjectResponse[] = [];
  loading = false;
  error = '';
  message = '';

  filterKeyword = '';
  filterStatus: ProjectStatus | '' = '';
  page = 0;
  readonly pageSize = 15;

  // ===== Modal Tạo / Cập nhật dự án =====
  showProjectModal = false;
  editingProject: ProjectResponse | null = null;
  savingProject = false;
  projectFormError = '';
  projectForm: ProjectRequest = this.emptyProjectForm();

  // ===== Subform Chi tiết dự án (Đa Tab) =====
  selectedProject: ProjectResponse | null = null;
  activeTab: ProjectDetailTab = 'members';

  // --- Tab 1: Nhân sự & Phụ cấp ---
  members: ProjectMemberResponse[] = [];
  membersLoading = false;
  membersError = '';
  memberFilterTab: 'active' | 'all' = 'active';
  private membersRequest?: Subscription;

  employees: Employee[] = [];
  employeesLoading = false;
  employeesError = '';
  employeeSearch = '';

  showAddMemberForm = false;
  savingMember = false;
  memberFormError = '';
  memberForm: ProjectMemberRequest = this.emptyMemberForm();

  leavingMember: ProjectMemberResponse | null = null;
  leaveDate = '';
  leaveNote = '';
  leavingSaving = false;
  leaveError = '';

  // --- Tab 2: Công việc & Bàn giao (Tasks) ---
  tasks: ProjectTaskResponse[] = [];
  tasksLoading = false;
  tasksError = '';
  taskFilterStatus: ProjectTaskStatus | '' = '';
  showTaskForm = false;
  editingTask: ProjectTaskResponse | null = null;
  savingTask = false;
  taskFormError = '';
  taskForm: ProjectTaskRequest = this.emptyTaskForm();
  updatingTaskId: number | null = null;
  private tasksRequest?: Subscription;

  // --- Tab 3A: Báo cáo tiến độ (Reports) ---
  reports: ProjectProgressReportResponse[] = [];
  reportsLoading = false;
  reportsError = '';
  showReportForm = false;
  savingReport = false;
  reportFormError = '';
  reportForm: ProjectProgressReportRequest = this.emptyReportForm();
  private reportsRequest?: Subscription;

  // --- Tab 3B: Rủi ro & Vấn đề phát sinh (Issues) ---
  issues: ProjectIssueResponse[] = [];
  issuesLoading = false;
  issuesError = '';
  issueFilterSeverity: ProjectIssueSeverity | '' = '';
  issueFilterStatus: ProjectIssueStatus | '' = '';
  showIssueForm = false;
  savingIssue = false;
  issueFormError = '';
  issueForm: ProjectIssueRequest = this.emptyIssueForm();
  resolvingIssue: ProjectIssueResponse | null = null;
  resolveStatus: ProjectIssueStatus = 'DANG_XU_LY';
  resolveAssigneeId: number | null = null;
  resolveNote = '';
  resolvingSaving = false;
  resolveError = '';
  private issuesRequest?: Subscription;

  // --- Tab 4: Ngân sách & Chi phí (Expenses) ---
  expenseSummary: ProjectExpenseSummaryResponse | null = null;
  expensesLoading = false;
  expensesError = '';
  expenseFilterStatus: ProjectExpenseStatus | '' = '';
  showExpenseForm = false;
  savingExpense = false;
  expenseFormError = '';
  expenseForm: ProjectExpenseRequest = this.emptyExpenseForm();
  rejectingExpense: ProjectExpenseResponse | null = null;
  rejectReason = '';
  expenseActionSavingId: number | null = null;
  rejectError = '';
  private expensesRequest?: Subscription;

  ngOnInit(): void {
    this.loadProjects();
    this.loadEmployees();
  }

  @HostListener('document:keydown.escape')
  onEscapeKey(): void {
    if (this.showProjectModal && !this.savingProject) {
      this.closeProjectModal();
    }
  }

  get isWorkspaceBusy(): boolean {
    return (
      this.savingMember ||
      this.leavingSaving ||
      this.savingTask ||
      this.savingReport ||
      this.savingIssue ||
      this.resolvingSaving ||
      this.savingExpense ||
      this.expenseActionSavingId !== null
    );
  }

  // ================= DỰ ÁN: TẢI & LỌC =================
  loadProjects(useServerFilters = false): void {
    this.loading = true;
    this.error = '';
    const params = useServerFilters
      ? { keyword: this.filterKeyword, status: this.filterStatus }
      : undefined;

    this.projectService
      .list(params)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => {
          this.projects = rows || [];
          this.loading = false;
          this.page = 0;
          if (this.selectedProject) {
            const refreshed = this.projects.find(
              (p) => p.projectId === this.selectedProject!.projectId
            );
            if (refreshed) {
              this.selectedProject = refreshed;
            }
          }
        },
        error: (err: HttpErrorResponse) => {
          this.loading = false;
          this.error = this.formatError(err, 'Không tải được danh sách dự án.');
        },
      });
  }

  loadEmployees(): void {
    if (this.employeesLoading) return;
    this.employeesLoading = true;
    this.employeesError = '';
    this.employeeService
      .list(false, 0, '', '', '')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => {
          this.employees = Array.isArray(result) ? result : result.content;
          this.employeesLoading = false;
        },
        error: (err) => {
          this.employeesError = errorMessage(err);
          this.employeesLoading = false;
        },
      });
  }

  setStatusFilter(status: ProjectStatus | ''): void {
    this.filterStatus = status;
    this.page = 0;
  }

  applyFilters(): void {
    this.page = 0;
  }

  resetFilters(): void {
    this.filterKeyword = '';
    this.filterStatus = '';
    this.page = 0;
  }

  get filteredProjects(): ProjectResponse[] {
    const kw = searchKey(this.filterKeyword);
    return this.projects.filter((p) => {
      const matchStatus = !this.filterStatus || p.status === this.filterStatus;
      const matchKeyword =
        !kw ||
        searchKey(`${p.projectCode} ${p.projectName} ${p.description ?? ''}`).includes(kw);
      return matchStatus && matchKeyword;
    });
  }

  get totalPages(): number {
    return Math.max(1, Math.ceil(this.filteredProjects.length / this.pageSize));
  }

  get pagedProjects(): ProjectResponse[] {
    const start = this.page * this.pageSize;
    return this.filteredProjects.slice(start, start + this.pageSize);
  }

  countByStatus(status: ProjectStatus): number {
    return this.projects.filter((p) => p.status === status).length;
  }

  // ================= MODAL TẠO / CẬP NHẬT DỰ ÁN =================
  private emptyProjectForm(): ProjectRequest {
    return {
      projectCode: '',
      projectName: '',
      description: '',
      startDate: this.localToday(),
      endDate: null,
      status: 'CHUAN_BI',
      budgetAmount: 0,
      priority: 'TRUNG_BINH',
    };
  }

  openCreateModal(): void {
    if (this.savingProject) return;
    this.editingProject = null;
    this.projectForm = this.emptyProjectForm();
    this.projectFormError = '';
    this.error = '';
    this.message = '';
    this.showProjectModal = true;
  }

  openEditModal(project: ProjectResponse, event?: Event): void {
    event?.stopPropagation();
    if (this.savingProject) return;
    this.editingProject = project;
    this.projectForm = {
      projectCode: project.projectCode,
      projectName: project.projectName,
      description: project.description ?? '',
      startDate: project.startDate,
      endDate: project.endDate ?? null,
      status: project.status,
      budgetAmount: Number(project.budgetAmount ?? 0),
      priority: project.priority ?? 'TRUNG_BINH',
    };
    this.projectFormError = '';
    this.error = '';
    this.message = '';
    this.showProjectModal = true;
  }

  closeProjectModal(): void {
    if (this.savingProject) return;
    this.showProjectModal = false;
    this.editingProject = null;
    this.projectFormError = '';
  }

  saveProject(): void {
    if (this.savingProject) return;
    this.projectFormError = '';

    const budget = Number(this.projectForm.budgetAmount ?? 0);
    const payload: ProjectRequest = {
      projectCode: this.projectForm.projectCode.trim().toUpperCase(),
      projectName: this.projectForm.projectName.trim(),
      description: (this.projectForm.description ?? '').trim() || null,
      startDate: this.projectForm.startDate,
      endDate: this.projectForm.endDate || null,
      status: this.projectForm.status,
      budgetAmount: budget,
      priority: this.projectForm.priority ?? 'TRUNG_BINH',
    };

    if (!payload.projectCode) {
      this.projectFormError = 'Vui lòng nhập mã dự án.';
      return;
    }
    if (!/^[A-Za-z0-9_-]+$/.test(payload.projectCode)) {
      this.projectFormError = 'Mã dự án chỉ gồm chữ không dấu, số, dấu _ hoặc dấu -.';
      return;
    }
    if (!payload.projectName) {
      this.projectFormError = 'Vui lòng nhập tên dự án.';
      return;
    }
    if (!payload.startDate) {
      this.projectFormError = 'Vui lòng chọn ngày bắt đầu dự án.';
      return;
    }
    if (payload.endDate && payload.endDate < payload.startDate) {
      this.projectFormError = 'Ngày kết thúc phải lớn hơn hoặc bằng ngày bắt đầu.';
      return;
    }
    if (!Number.isFinite(budget) || budget < 0) {
      this.projectFormError = 'Ngân sách dự kiến phải lớn hơn hoặc bằng 0.';
      return;
    }

    const editing = this.editingProject;
    this.savingProject = true;
    const call$ = editing
      ? this.projectService.update(editing.projectId, payload)
      : this.projectService.create(payload);

    call$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (saved) => {
        this.savingProject = false;
        this.showProjectModal = false;
        this.editingProject = null;
        this.message = editing
          ? `Đã cập nhật dự án "${saved.projectName}".`
          : `Đã tạo mới dự án "${saved.projectName}".`;
        this.loadProjects();
        if (this.selectedProject && saved.projectId === this.selectedProject.projectId) {
          this.selectedProject = saved;
          if (this.activeTab === 'expenses') {
            this.loadExpenses(saved.projectId);
          }
        }
      },
      error: (err: HttpErrorResponse) => {
        this.savingProject = false;
        this.projectFormError = this.formatError(
          err,
          editing ? 'Không cập nhật được thông tin dự án.' : 'Không tạo được dự án mới.'
        );
      },
    });
  }

  // ================= SUBFORM ĐA TAB CHI TIẾT DỰ ÁN =================
  selectProject(project: ProjectResponse): void {
    if (this.isWorkspaceBusy) return;
    const isSame = this.selectedProject?.projectId === project.projectId;
    this.selectedProject = project;
    if (!isSame) {
      this.activeTab = 'members';
    }
    this.resetDetailForms();
    this.loadMembers(project.projectId);
    if (this.activeTab === 'tasks') this.loadTasks(project.projectId);
    if (this.activeTab === 'reports_issues') {
      this.loadReports(project.projectId);
      this.loadIssues(project.projectId);
    }
    if (this.activeTab === 'expenses') this.loadExpenses(project.projectId);
  }

  switchTab(tab: ProjectDetailTab): void {
    if (!this.selectedProject || this.activeTab === tab) return;
    this.activeTab = tab;
    const pid = this.selectedProject.projectId;
    if (tab === 'members') {
      this.loadMembers(pid);
    } else if (tab === 'tasks') {
      this.loadTasks(pid);
    } else if (tab === 'reports_issues') {
      this.loadReports(pid);
      this.loadIssues(pid);
    } else if (tab === 'expenses') {
      this.loadExpenses(pid);
    }
  }

  closeDetail(): void {
    if (this.isWorkspaceBusy) return;
    this.membersRequest?.unsubscribe();
    this.tasksRequest?.unsubscribe();
    this.reportsRequest?.unsubscribe();
    this.issuesRequest?.unsubscribe();
    this.expensesRequest?.unsubscribe();
    this.selectedProject = null;
    this.members = [];
    this.tasks = [];
    this.reports = [];
    this.issues = [];
    this.expenseSummary = null;
    this.resetDetailForms();
  }

  private resetDetailForms(): void {
    this.showAddMemberForm = false;
    this.leavingMember = null;
    this.memberFormError = '';
    this.leaveError = '';
    this.memberFilterTab = 'active';
    this.showTaskForm = false;
    this.editingTask = null;
    this.taskFormError = '';
    this.showReportForm = false;
    this.reportFormError = '';
    this.showIssueForm = false;
    this.issueFormError = '';
    this.resolvingIssue = null;
    this.resolveError = '';
    this.showExpenseForm = false;
    this.expenseFormError = '';
    this.rejectingExpense = null;
    this.rejectError = '';
  }

  // ================= TAB 1: NHÂN SỰ & PHỤ CẤP =================
  loadMembers(projectId: number): void {
    this.membersRequest?.unsubscribe();
    this.membersLoading = true;
    this.membersError = '';
    this.members = [];

    this.membersRequest = this.projectService
      .listMembers(projectId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => {
          if (this.selectedProject?.projectId !== projectId) return;
          this.members = rows || [];
          this.membersLoading = false;
          this.syncSelectedProjectCounts();
        },
        error: (err: HttpErrorResponse) => {
          if (this.selectedProject?.projectId !== projectId) return;
          this.membersLoading = false;
          this.membersError = this.formatError(
            err,
            'Không tải được danh sách nhân sự tham gia dự án.'
          );
        },
      });
  }

  private syncSelectedProjectCounts(): void {
    if (!this.selectedProject) return;
    const active = this.activeMembers;
    const activeCount = active.length;
    const totalAllowance = active.reduce((sum, m) => sum + Number(m.monthlyAllowance || 0), 0);
    this.patchProjectLocally(this.selectedProject.projectId, {
      activeMemberCount: activeCount,
      totalMonthlyAllowance: totalAllowance,
    });
  }

  private patchProjectLocally(projectId: number, patch: Partial<ProjectResponse>): void {
    if (this.selectedProject?.projectId === projectId) {
      this.selectedProject = { ...this.selectedProject, ...patch };
    }
    const idx = this.projects.findIndex((p) => p.projectId === projectId);
    if (idx >= 0) {
      this.projects[idx] = { ...this.projects[idx], ...patch };
    }
  }

  get activeMembers(): ProjectMemberResponse[] {
    return this.members.filter((m) => !m.leftDate);
  }

  get displayedMembers(): ProjectMemberResponse[] {
    const list = this.memberFilterTab === 'active' ? this.activeMembers : this.members;
    return [...list].sort((a, b) => {
      const activeDiff = Number(!!a.leftDate) - Number(!!b.leftDate);
      if (activeDiff !== 0) return activeDiff;
      const roleDiff =
        (a.projectRole === 'TRUONG_DU_AN' ? 0 : 1) - (b.projectRole === 'TRUONG_DU_AN' ? 0 : 1);
      if (roleDiff !== 0) return roleDiff;
      return (a.employeeCode || '').localeCompare(b.employeeCode || '');
    });
  }

  get activeProjectLead(): ProjectMemberResponse | null {
    return this.activeMembers.find((m) => m.projectRole === 'TRUONG_DU_AN') ?? null;
  }

  get totalActiveMonthlyAllowance(): number {
    return this.activeMembers.reduce((sum, m) => sum + Number(m.monthlyAllowance || 0), 0);
  }

  private emptyMemberForm(): ProjectMemberRequest {
    return {
      employeeId: 0,
      projectRole: 'THANH_VIEN',
      monthlyAllowance: 0,
      joinedDate: this.localToday(),
      note: '',
    };
  }

  toggleAddMemberForm(): void {
    if (this.savingMember || !this.selectedProject) return;
    this.leavingMember = null;
    this.leaveError = '';
    this.showAddMemberForm = !this.showAddMemberForm;
    if (this.showAddMemberForm) {
      this.memberForm = this.emptyMemberForm();
      this.memberFormError = '';
      this.employeeSearch = '';
      if (this.employees.length === 0 && !this.employeesLoading) {
        this.loadEmployees();
      }
    }
  }

  get availableEmployees(): Employee[] {
    const activeIds = new Set(this.activeMembers.map((m) => m.employeeId));
    const kw = searchKey(this.employeeSearch);
    return this.employees.filter((e) => {
      if (e.employmentStatus !== 'DANG_LAM') return false;
      if (activeIds.has(e.employeeId)) return false;
      if (!kw) return true;
      return searchKey(
        `${e.employeeCode} ${e.fullName} ${e.currentDepartmentName ?? ''}`
      ).includes(kw);
    });
  }

  saveNewMember(): void {
    if (this.savingMember || !this.selectedProject) return;
    this.memberFormError = '';

    const employeeId = Number(this.memberForm.employeeId);
    const monthlyAllowance = Number(this.memberForm.monthlyAllowance ?? 0);

    if (!employeeId || employeeId <= 0) {
      this.memberFormError = 'Vui lòng chọn nhân viên cần thêm vào dự án.';
      return;
    }
    if (!Number.isFinite(monthlyAllowance) || monthlyAllowance < 0) {
      this.memberFormError = 'Mức phụ cấp dự án hàng tháng phải lớn hơn hoặc bằng 0.';
      return;
    }
    if (!this.memberForm.joinedDate) {
      this.memberFormError = 'Vui lòng chọn ngày bắt đầu tham gia.';
      return;
    }

    const body: ProjectMemberRequest = {
      employeeId,
      projectRole: this.memberForm.projectRole,
      monthlyAllowance,
      joinedDate: this.memberForm.joinedDate,
      note: (this.memberForm.note ?? '').trim() || null,
    };

    const projectId = this.selectedProject.projectId;
    this.savingMember = true;

    this.projectService
      .addMember(projectId, body)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.savingMember = false;
          this.showAddMemberForm = false;
          this.message = 'Đã thêm nhân viên vào dự án thành công.';
          this.loadMembers(projectId);
        },
        error: (err: HttpErrorResponse) => {
          this.savingMember = false;
          this.memberFormError = this.formatError(err, 'Không thêm được nhân viên vào dự án.');
        },
      });
  }

  openLeaveMember(member: ProjectMemberResponse): void {
    if (this.leavingSaving || member.leftDate) return;
    this.showAddMemberForm = false;
    this.leavingMember = member;
    this.leaveDate = this.localToday() >= member.joinedDate ? this.localToday() : member.joinedDate;
    this.leaveNote = '';
    this.leaveError = '';
  }

  cancelLeaveMember(): void {
    if (this.leavingSaving) return;
    this.leavingMember = null;
    this.leaveError = '';
  }

  confirmLeaveMember(): void {
    if (this.leavingSaving || !this.selectedProject || !this.leavingMember) return;
    this.leaveError = '';

    if (!this.leaveDate) {
      this.leaveError = 'Vui lòng chọn ngày rời dự án.';
      return;
    }
    if (this.leavingMember.joinedDate && this.leaveDate < this.leavingMember.joinedDate) {
      this.leaveError = `Ngày rời dự án không được nhỏ hơn ngày tham gia (${this.leavingMember.joinedDate}).`;
      return;
    }

    const projectId = this.selectedProject.projectId;
    const memberId = this.leavingMember.projectMemberId;
    const memberName = this.leavingMember.fullName;

    this.leavingSaving = true;
    this.projectService
      .endMemberParticipation(projectId, memberId, {
        leftDate: this.leaveDate,
        note: this.leaveNote.trim() || null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.leavingSaving = false;
          this.leavingMember = null;
          this.message = `Đã ghi nhận kết thúc tham gia dự án cho ${memberName} từ ngày ${this.formatDate(this.leaveDate)}.`;
          this.loadMembers(projectId);
        },
        error: (err: HttpErrorResponse) => {
          this.leavingSaving = false;
          this.leaveError = this.formatError(err, 'Không lưu được ngày rời dự án.');
        },
      });
  }

  // ================= TAB 2: CÔNG VIỆC & BÀN GIAO (TASKS) =================
  private emptyTaskForm(): ProjectTaskRequest {
    return {
      assigneeId: null,
      title: '',
      description: '',
      priority: 'TRUNG_BINH',
      status: 'CAN_LAM',
      dueDate: null,
      deliverableUrl: '',
    };
  }

  loadTasks(projectId: number): void {
    this.tasksRequest?.unsubscribe();
    this.tasksLoading = true;
    this.tasksError = '';

    this.tasksRequest = this.projectService
      .listTasks(projectId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => {
          if (this.selectedProject?.projectId !== projectId) return;
          this.tasks = rows || [];
          this.tasksLoading = false;
          const total = this.tasks.length;
          const done = this.tasks.filter((t) => t.status === 'HOAN_THANH').length;
          const progress = total > 0 ? Math.round((done * 100) / total) : (this.selectedProject.progressPercent ?? 0);
          this.patchProjectLocally(projectId, {
            totalTaskCount: total,
            completedTaskCount: done,
            progressPercent: progress,
          });
        },
        error: (err: HttpErrorResponse) => {
          if (this.selectedProject?.projectId !== projectId) return;
          this.tasksLoading = false;
          this.tasksError = this.formatError(err, 'Không tải được danh sách đầu việc của dự án.');
        },
      });
  }

  get filteredTasks(): ProjectTaskResponse[] {
    if (!this.taskFilterStatus) return this.tasks;
    return this.tasks.filter((t) => t.status === this.taskFilterStatus);
  }

  get completedTasksCount(): number {
    return this.tasks.filter((t) => t.status === 'HOAN_THANH').length;
  }

  openCreateTaskForm(): void {
    if (this.savingTask) return;
    this.editingTask = null;
    this.taskForm = this.emptyTaskForm();
    this.taskFormError = '';
    this.showTaskForm = true;
  }

  openEditTaskForm(task: ProjectTaskResponse): void {
    if (this.savingTask) return;
    this.editingTask = task;
    this.taskForm = {
      assigneeId: task.assigneeId ?? null,
      title: task.title,
      description: task.description ?? '',
      priority: task.priority,
      status: task.status,
      dueDate: task.dueDate ?? null,
      deliverableUrl: task.deliverableUrl ?? '',
    };
    this.taskFormError = '';
    this.showTaskForm = true;
  }

  closeTaskForm(): void {
    if (this.savingTask) return;
    this.showTaskForm = false;
    this.editingTask = null;
    this.taskFormError = '';
  }

  saveTask(): void {
    if (this.savingTask || !this.selectedProject) return;
    this.taskFormError = '';

    const title = this.taskForm.title.trim();
    if (!title) {
      this.taskFormError = 'Vui lòng nhập tiêu đề đầu việc.';
      return;
    }

    const body: ProjectTaskRequest = {
      assigneeId: this.taskForm.assigneeId ? Number(this.taskForm.assigneeId) : null,
      title,
      description: (this.taskForm.description ?? '').trim() || null,
      priority: this.taskForm.priority,
      status: this.taskForm.status,
      dueDate: this.taskForm.dueDate || null,
      deliverableUrl: (this.taskForm.deliverableUrl ?? '').trim() || null,
    };

    const pid = this.selectedProject.projectId;
    const editing = this.editingTask;
    this.savingTask = true;

    const call$ = editing
      ? this.projectService.updateTask(pid, editing.taskId, body)
      : this.projectService.createTask(pid, body);

    call$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (saved) => {
        this.savingTask = false;
        this.showTaskForm = false;
        this.editingTask = null;
        this.message = editing
          ? `Đã cập nhật đầu việc "${saved.title}".`
          : `Đã tạo mới đầu việc "${saved.title}".`;
        this.patchProjectLocally(pid, { progressPercent: saved.projectProgressPercent });
        this.loadTasks(pid);
      },
      error: (err: HttpErrorResponse) => {
        this.savingTask = false;
        this.taskFormError = this.formatError(
          err,
          editing ? 'Không cập nhật được đầu việc.' : 'Không tạo được đầu việc mới.'
        );
      },
    });
  }

  quickChangeTaskStatus(task: ProjectTaskResponse, newStatus: ProjectTaskStatus): void {
    if (!this.selectedProject || this.updatingTaskId === task.taskId) return;
    const pid = this.selectedProject.projectId;
    this.updatingTaskId = task.taskId;
    this.tasksError = '';

    this.projectService
      .updateTaskStatus(pid, task.taskId, {
        status: newStatus,
        deliverableUrl: task.deliverableUrl,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (updated) => {
          this.updatingTaskId = null;
          this.message = `Đã chuyển đầu việc "${updated.title}" sang trạng thái "${this.getTaskStatusMeta(updated.status).label}". Tiến độ dự án: ${updated.projectProgressPercent}%.`;
          this.patchProjectLocally(pid, { progressPercent: updated.projectProgressPercent });
          this.loadTasks(pid);
        },
        error: (err: HttpErrorResponse) => {
          this.updatingTaskId = null;
          this.tasksError = this.formatError(err, 'Không đổi được trạng thái đầu việc.');
          this.loadTasks(pid);
        },
      });
  }

  deleteTask(task: ProjectTaskResponse): void {
    if (!this.selectedProject || this.savingTask) return;
    if (!confirm(`Xóa đầu việc "${task.title}" khỏi dự án?`)) return;
    const pid = this.selectedProject.projectId;
    this.tasksError = '';

    this.projectService
      .deleteTask(pid, task.taskId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.message = `Đã xóa đầu việc "${task.title}".`;
          this.loadTasks(pid);
        },
        error: (err: HttpErrorResponse) => {
          this.tasksError = this.formatError(err, 'Không xóa được đầu việc.');
        },
      });
  }

  isTaskOverdue(task: ProjectTaskResponse): boolean {
    return !!task.dueDate && task.status !== 'HOAN_THANH' && task.dueDate < this.localToday();
  }

  // ================= TAB 3A: BÁO CÁO TIẾN ĐỘ (REPORTS) =================
  private emptyReportForm(): ProjectProgressReportRequest {
    return {
      reporterId: null,
      reportDate: this.localToday(),
      progressPercent: this.selectedProject?.progressPercent ?? 0,
      workDone: '',
      nextPlan: '',
      blockers: '',
    };
  }

  loadReports(projectId: number): void {
    this.reportsRequest?.unsubscribe();
    this.reportsLoading = true;
    this.reportsError = '';

    this.reportsRequest = this.projectService
      .listReports(projectId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => {
          if (this.selectedProject?.projectId !== projectId) return;
          this.reports = rows || [];
          this.reportsLoading = false;
        },
        error: (err: HttpErrorResponse) => {
          if (this.selectedProject?.projectId !== projectId) return;
          this.reportsLoading = false;
          this.reportsError = this.formatError(err, 'Không tải được dòng thời gian báo cáo tiến độ.');
        },
      });
  }

  toggleReportForm(): void {
    if (this.savingReport) return;
    this.showReportForm = !this.showReportForm;
    if (this.showReportForm) {
      this.reportForm = this.emptyReportForm();
      this.reportFormError = '';
    }
  }

  saveReport(): void {
    if (this.savingReport || !this.selectedProject) return;
    this.reportFormError = '';

    const progress = Number(this.reportForm.progressPercent);
    const workDone = this.reportForm.workDone.trim();
    if (!Number.isFinite(progress) || progress < 0 || progress > 100) {
      this.reportFormError = 'Tiến độ báo cáo phải nằm trong khoảng 0 đến 100%.';
      return;
    }
    if (!workDone) {
      this.reportFormError = 'Vui lòng nhập nội dung công việc đã thực hiện.';
      return;
    }

    const pid = this.selectedProject.projectId;
    this.savingReport = true;
    this.projectService
      .createReport(pid, {
        reporterId: this.reportForm.reporterId ? Number(this.reportForm.reporterId) : null,
        reportDate: this.reportForm.reportDate || this.localToday(),
        progressPercent: Math.round(progress),
        workDone,
        nextPlan: (this.reportForm.nextPlan ?? '').trim() || null,
        blockers: (this.reportForm.blockers ?? '').trim() || null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.savingReport = false;
          this.showReportForm = false;
          this.message = 'Đã ghi nhận báo cáo tiến độ dự án.';
          this.loadReports(pid);
          this.loadProjects();
        },
        error: (err: HttpErrorResponse) => {
          this.savingReport = false;
          this.reportFormError = this.formatError(err, 'Không lưu được báo cáo tiến độ.');
        },
      });
  }

  // ================= TAB 3B: RỦI RO & PHÁT SINH (ISSUES) =================
  private emptyIssueForm(): ProjectIssueRequest {
    return {
      reportedById: null,
      assigneeId: null,
      title: '',
      description: '',
      issueType: 'PHAT_SINH',
      severity: 'TRUNG_BINH',
      status: 'MO',
      resolutionNote: '',
    };
  }

  loadIssues(projectId: number): void {
    this.issuesRequest?.unsubscribe();
    this.issuesLoading = true;
    this.issuesError = '';

    this.issuesRequest = this.projectService
      .listIssues(projectId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => {
          if (this.selectedProject?.projectId !== projectId) return;
          this.issues = rows || [];
          this.issuesLoading = false;
          const openCount = this.issues.filter((i) => i.status !== 'DA_GIAI_QUYET').length;
          this.patchProjectLocally(projectId, { openIssueCount: openCount });
        },
        error: (err: HttpErrorResponse) => {
          if (this.selectedProject?.projectId !== projectId) return;
          this.issuesLoading = false;
          this.issuesError = this.formatError(err, 'Không tải được danh sách rủi ro và vấn đề phát sinh.');
        },
      });
  }

  get filteredIssues(): ProjectIssueResponse[] {
    return this.issues.filter((i) => {
      const matchSev = !this.issueFilterSeverity || i.severity === this.issueFilterSeverity;
      const matchSt = !this.issueFilterStatus || i.status === this.issueFilterStatus;
      return matchSev && matchSt;
    });
  }

  toggleIssueForm(): void {
    if (this.savingIssue) return;
    this.resolvingIssue = null;
    this.showIssueForm = !this.showIssueForm;
    if (this.showIssueForm) {
      this.issueForm = this.emptyIssueForm();
      this.issueFormError = '';
    }
  }

  saveIssue(): void {
    if (this.savingIssue || !this.selectedProject) return;
    this.issueFormError = '';

    const title = this.issueForm.title.trim();
    if (!title) {
      this.issueFormError = 'Vui lòng nhập tiêu đề rủi ro / vấn đề phát sinh.';
      return;
    }

    const pid = this.selectedProject.projectId;
    this.savingIssue = true;
    this.projectService
      .createIssue(pid, {
        reportedById: this.issueForm.reportedById ? Number(this.issueForm.reportedById) : null,
        assigneeId: this.issueForm.assigneeId ? Number(this.issueForm.assigneeId) : null,
        title,
        description: (this.issueForm.description ?? '').trim() || null,
        issueType: this.issueForm.issueType,
        severity: this.issueForm.severity,
        status: 'MO',
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (saved) => {
          this.savingIssue = false;
          this.showIssueForm = false;
          this.message = `Đã ghi nhận ${this.issueTypeLabels[saved.issueType].toLowerCase()}: "${saved.title}".`;
          this.loadIssues(pid);
        },
        error: (err: HttpErrorResponse) => {
          this.savingIssue = false;
          this.issueFormError = this.formatError(err, 'Không lưu được rủi ro / vấn đề phát sinh.');
        },
      });
  }

  openResolveIssue(issue: ProjectIssueResponse): void {
    if (this.resolvingSaving) return;
    this.showIssueForm = false;
    this.resolvingIssue = issue;
    this.resolveStatus = issue.status === 'MO' ? 'DANG_XU_LY' : issue.status;
    this.resolveAssigneeId = issue.assigneeId ?? null;
    this.resolveNote = issue.resolutionNote ?? '';
    this.resolveError = '';
  }

  cancelResolveIssue(): void {
    if (this.resolvingSaving) return;
    this.resolvingIssue = null;
    this.resolveError = '';
  }

  confirmResolveIssue(): void {
    if (this.resolvingSaving || !this.selectedProject || !this.resolvingIssue) return;
    this.resolveError = '';

    if (this.resolveStatus === 'DA_GIAI_QUYET' && !this.resolveNote.trim()) {
      this.resolveError = 'Vui lòng nhập hướng xử lý / kết quả khắc phục trước khi đánh dấu Đã giải quyết.';
      return;
    }

    const pid = this.selectedProject.projectId;
    const issueId = this.resolvingIssue.issueId;
    const issueTitle = this.resolvingIssue.title;
    this.resolvingSaving = true;

    this.projectService
      .resolveIssue(pid, issueId, {
        status: this.resolveStatus,
        assigneeId: this.resolveAssigneeId ? Number(this.resolveAssigneeId) : null,
        resolutionNote: this.resolveNote.trim() || null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (updated) => {
          this.resolvingSaving = false;
          this.resolvingIssue = null;
          this.message = `Đã cập nhật hướng xử lý cho "${issueTitle}" (${this.getIssueStatusMeta(updated.status).label}).`;
          this.loadIssues(pid);
        },
        error: (err: HttpErrorResponse) => {
          this.resolvingSaving = false;
          this.resolveError = this.formatError(err, 'Không cập nhật được trạng thái xử lý vấn đề.');
        },
      });
  }

  deleteIssue(issue: ProjectIssueResponse): void {
    if (!this.selectedProject || this.resolvingSaving) return;
    if (!confirm(`Xóa bản ghi "${issue.title}"?`)) return;
    const pid = this.selectedProject.projectId;
    this.issuesError = '';

    this.projectService
      .deleteIssue(pid, issue.issueId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.message = `Đã xóa vấn đề "${issue.title}".`;
          this.loadIssues(pid);
        },
        error: (err: HttpErrorResponse) => {
          this.issuesError = this.formatError(err, 'Không xóa được vấn đề.');
        },
      });
  }

  // ================= TAB 4: NGÂN SÁCH & CHI PHÍ (EXPENSES) =================
  private emptyExpenseForm(): ProjectExpenseRequest {
    return {
      title: '',
      category: '',
      amount: 0,
      expenseDate: this.localToday(),
      note: '',
    };
  }

  loadExpenses(projectId: number): void {
    this.expensesRequest?.unsubscribe();
    this.expensesLoading = true;
    this.expensesError = '';

    this.expensesRequest = this.projectService
      .getExpenseSummary(projectId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (summary) => {
          if (this.selectedProject?.projectId !== projectId) return;
          this.expenseSummary = summary;
          this.expensesLoading = false;
          this.patchProjectLocally(projectId, {
            budgetAmount: summary.budgetAmount,
            totalMonthlyAllowance: summary.totalMonthlyAllowance,
            approvedExpenseTotal: summary.approvedExpenseTotal,
          });
        },
        error: (err: HttpErrorResponse) => {
          if (this.selectedProject?.projectId !== projectId) return;
          this.expensesLoading = false;
          this.expensesError = this.formatError(err, 'Không tải được tổng hợp ngân sách & chi phí dự án.');
        },
      });
  }

  get filteredExpenses(): ProjectExpenseResponse[] {
    const list = this.expenseSummary?.expenses ?? [];
    if (!this.expenseFilterStatus) return list;
    return list.filter((e) => e.status === this.expenseFilterStatus);
  }

  toggleExpenseForm(): void {
    if (this.savingExpense) return;
    this.rejectingExpense = null;
    this.showExpenseForm = !this.showExpenseForm;
    if (this.showExpenseForm) {
      this.expenseForm = this.emptyExpenseForm();
      this.expenseFormError = '';
    }
  }

  saveExpense(): void {
    if (this.savingExpense || !this.selectedProject) return;
    this.expenseFormError = '';

    const title = this.expenseForm.title.trim();
    const amount = Number(this.expenseForm.amount);
    if (!title) {
      this.expenseFormError = 'Vui lòng nhập tên khoản chi.';
      return;
    }
    if (!Number.isFinite(amount) || amount <= 0) {
      this.expenseFormError = 'Số tiền chi phí phải lớn hơn 0.';
      return;
    }
    if (!this.expenseForm.expenseDate) {
      this.expenseFormError = 'Vui lòng chọn ngày phát sinh chi phí.';
      return;
    }

    const pid = this.selectedProject.projectId;
    this.savingExpense = true;
    this.projectService
      .createExpense(pid, {
        title,
        category: (this.expenseForm.category ?? '').trim() || null,
        amount,
        expenseDate: this.expenseForm.expenseDate,
        note: (this.expenseForm.note ?? '').trim() || null,
      })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (saved) => {
          this.savingExpense = false;
          this.showExpenseForm = false;
          this.message = `Đã tạo đề xuất chi phí "${saved.title}" (${this.formatMoney(saved.amount)}).`;
          this.loadExpenses(pid);
        },
        error: (err: HttpErrorResponse) => {
          this.savingExpense = false;
          this.expenseFormError = this.formatError(err, 'Không lưu được khoản chi phát sinh.');
        },
      });
  }

  approveExpense(expense: ProjectExpenseResponse): void {
    if (!this.selectedProject || this.expenseActionSavingId !== null) return;
    const pid = this.selectedProject.projectId;
    this.expenseActionSavingId = expense.expenseId;
    this.expensesError = '';

    this.projectService
      .approveExpense(pid, expense.expenseId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.expenseActionSavingId = null;
          this.message = `Đã phê duyệt khoản chi "${expense.title}" (${this.formatMoney(expense.amount)}).`;
          this.loadExpenses(pid);
        },
        error: (err: HttpErrorResponse) => {
          this.expenseActionSavingId = null;
          this.expensesError = this.formatError(err, 'Không duyệt được khoản chi.');
        },
      });
  }

  openRejectExpense(expense: ProjectExpenseResponse): void {
    if (this.expenseActionSavingId !== null) return;
    this.showExpenseForm = false;
    this.rejectingExpense = expense;
    this.rejectReason = '';
    this.rejectError = '';
  }

  cancelRejectExpense(): void {
    if (this.expenseActionSavingId !== null) return;
    this.rejectingExpense = null;
    this.rejectError = '';
  }

  confirmRejectExpense(): void {
    if (!this.selectedProject || !this.rejectingExpense || this.expenseActionSavingId !== null) return;
    this.rejectError = '';
    if (!this.rejectReason.trim()) {
      this.rejectError = 'Vui lòng nhập lý do từ chối khoản chi.';
      return;
    }

    const pid = this.selectedProject.projectId;
    const expense = this.rejectingExpense;
    this.expenseActionSavingId = expense.expenseId;

    this.projectService
      .rejectExpense(pid, expense.expenseId, { note: this.rejectReason.trim() })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.expenseActionSavingId = null;
          this.rejectingExpense = null;
          this.message = `Đã từ chối khoản chi "${expense.title}".`;
          this.loadExpenses(pid);
        },
        error: (err: HttpErrorResponse) => {
          this.expenseActionSavingId = null;
          this.rejectError = this.formatError(err, 'Không từ chối được khoản chi.');
        },
      });
  }

  deleteExpense(expense: ProjectExpenseResponse): void {
    if (!this.selectedProject || this.expenseActionSavingId !== null) return;
    if (!confirm(`Xóa khoản chi "${expense.title}"?`)) return;
    const pid = this.selectedProject.projectId;
    this.expensesError = '';

    this.projectService
      .deleteExpense(pid, expense.expenseId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          this.message = `Đã xóa khoản chi "${expense.title}".`;
          this.loadExpenses(pid);
        },
        error: (err: HttpErrorResponse) => {
          this.expensesError = this.formatError(err, 'Không xóa được khoản chi.');
        },
      });
  }

  // ================= TIỆN ÍCH HIỂN THỊ =================
  getStatusMeta(status: ProjectStatus | string) {
    return (
      this.statusMeta[status as ProjectStatus] ?? {
        label: status,
        badgeClass: 'project-badge-preparing',
        dotColor: '#64748b',
      }
    );
  }

  getPriorityMeta(priority: ProjectPriority | string | undefined) {
    return (
      this.priorityMeta[(priority ?? 'TRUNG_BINH') as ProjectPriority] ?? {
        label: 'Trung bình',
        badgeClass: 'priority-badge-medium',
      }
    );
  }

  getTaskStatusMeta(status: ProjectTaskStatus | string) {
    return (
      this.taskStatusMeta[status as ProjectTaskStatus] ?? {
        label: status,
        badgeClass: 'task-badge-todo',
      }
    );
  }

  getIssueSeverityMeta(sev: ProjectIssueSeverity | string) {
    return (
      this.issueSeverityMeta[sev as ProjectIssueSeverity] ?? {
        label: sev,
        badgeClass: 'severity-badge-medium',
      }
    );
  }

  getIssueStatusMeta(st: ProjectIssueStatus | string) {
    return (
      this.issueStatusMeta[st as ProjectIssueStatus] ?? {
        label: st,
        badgeClass: 'issue-status-open',
      }
    );
  }

  getExpenseStatusMeta(st: ProjectExpenseStatus | string) {
    return (
      this.expenseStatusMeta[st as ProjectExpenseStatus] ?? {
        label: st,
        badgeClass: 'expense-status-pending',
      }
    );
  }

  roleLabel(role: ProjectMemberRole | string): string {
    return this.roleLabels[role as ProjectMemberRole] ?? role;
  }

  formatMoney(amount: number | null | undefined): string {
    if (amount === null || amount === undefined || !Number.isFinite(Number(amount))) return '0 đ';
    return `${new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 }).format(Number(amount))} đ`;
  }

  formatDate(value: string | null | undefined): string {
    if (!value) return 'Chưa xác định';
    const parts = value.slice(0, 10).split('-');
    return parts.length === 3 ? `${parts[2]}/${parts[1]}/${parts[0]}` : value;
  }

  employeeOptionLabel(e: Employee): string {
    const dept = e.currentDepartmentName ? ` — ${e.currentDepartmentName}` : '';
    return `${e.employeeCode} · ${e.fullName}${dept}`;
  }

  private localToday(): string {
    const now = new Date();
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(
      now.getDate()
    ).padStart(2, '0')}`;
  }

  private formatError(err: HttpErrorResponse, fallback: string): string {
    if (err.status === 404 && !err.error?.loi_chi_tiet && !err.error?.message) {
      return 'Không tìm thấy API /api/projects trên máy chủ. Hãy kiểm tra Backend đã khởi động với phiên bản mới nhất chưa.';
    }
    return employmentApiError(err, fallback);
  }
}
