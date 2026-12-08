import { FormsModule } from '@angular/forms';
import { formatMoney, sumMoney } from '../../services/report-format';
import {HrmNotice} from '../../shared/ui/notice';
import {PageHeader} from '../../shared/page-header';
import {HrmButton} from '../../shared/ui/button';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { EMPTY, Subscription, catchError, debounceTime, filter, timer } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { LanguageService } from '../../services/language.service';
import { ViewCacheService } from '../../services/view-cache.service';
import { ContractReport, EmployeeReport, GroupRow, OverviewMonth, PayrollBatch, PayrollReport, PendingItem, PendingOverview, ReportFilters, ReportService, WorkReport } from '../../services/report.service';

type LoadState = 'loading' | 'ready' | 'error';
interface StatusItem { label: string; count: number; color: string; }
interface PayrollQuarterSummary {
  key: string;
  year: string;
  quarter: number;
  label: string;
  periodCodes: string[];
  periodStart: string;
  periodEnd: string;
  monthCount: number;
  employeeCount: number;
  totals: { grossPayroll: string; allowances: string; bonuses: string; deductions: string; netPayroll: string };
}
interface OverviewSnapshot {
  today: string;
  fromDate: string;
  filters: ReportFilters;
  isHr: boolean;
  isAdmin: boolean;
  attendanceStatus: { workDate: string; present: number; absent: number; leave: number; missing: number } | null;
  attendanceState: LoadState;
  months: OverviewMonth[];
  trendsState: LoadState;
  batches: PayrollBatch[];
  selectedPayrollId: string;
  payrollViewMode?: 'month' | 'quarter';
  selectedQuarterKey?: string;
  payroll: PayrollBatch | null;
  payrollState: LoadState | 'denied';
  pending: PendingOverview | null;
  pendingState: LoadState;
  pendingError: string;
  employeeReport: EmployeeReport | null;
  contracts: ContractReport | null;
  work: WorkReport | null;
  employeeState: LoadState;
  contractState: LoadState;
  workState: LoadState;
  employeeError: string;
  contractError: string;
  workError: string;
}

@Component({
  selector: 'app-overview', standalone: true, imports:[HrmNotice,PageHeader,HrmButton,RouterLink,FormsModule],
  templateUrl: './overview.html', styleUrl: './overview.scss'
})
export class OverviewPage implements OnInit {
  language = inject(LanguageService);
  private api = inject(ReportService);
  private router = inject(Router, { optional: true });
  private auth = inject(AuthService);
  private cache = inject(ViewCacheService, { optional: true });
  private destroyRef = inject(DestroyRef);
  private requests = new Subscription();
  private autoRefreshSub?: Subscription;
  private pendingRequest?: Subscription;
  private readonly cacheKey = 'overview:snapshot';
  private readonly autoRefreshMs = ViewCacheService.DEFAULT_TTL_MS;
  lastUpdatedAt: number | null = null;
  attendanceStatus: {workDate: string; present: number; absent: number; leave: number; missing: number} | null = null;
  attendanceState: LoadState = 'loading';
  months: OverviewMonth[] = [];
  trendsState: LoadState = 'loading';
  payroll: PayrollBatch | null = null;
  payrollState: LoadState | 'denied' = 'loading';
  readonly chartSeries = {
    work: [{ key: 'overtime', label: 'Đơn OT đã xác nhận', color: '#087c70' },
      { key: 'late', label: 'Lượt đi muộn', color: '#b05b04' }],
    movement: [{ key: 'hired', label: 'Tuyển dụng', color: '#165b9e' },
      { key: 'terminated', label: 'Nghỉ việc', color: '#a33d72' }]
  } as const;

  today = '';
  selectedPayrollId = 'latest';
  payrollViewMode: 'month' | 'quarter' = 'month';
  selectedQuarterKey = 'latest';
  batches: PayrollBatch[] = [];
  payrollQuarters: PayrollQuarterSummary[] = [];
  selectedQuarter: PayrollQuarterSummary | null = null;
  openReport(event: MouseEvent, tab: string, focus: string): void {
    if (!this.isAdmin || event.defaultPrevented || event.button !== 0 ||
        event.ctrlKey || event.metaKey || event.altKey || event.shiftKey ||
        (event.target instanceof Element && event.target.closest('a,button,input,select,label'))) return;
    void this.router?.navigate(['/reports'], { queryParams: this.reportLink(tab, focus) });
  }

  reportLink(tab: string, focus: string): Record<string, string> {
    const day = this.today;
    const from = focus === 'movement' || focus === 'trend' ? (this.months[0] ? this.months[0].month + '-01' : day) : day;
    if (tab === 'payroll' && (this.payroll || this.selectedQuarter)) {
      const year = this.payrollViewMode === 'quarter' && this.selectedQuarter
        ? this.selectedQuarter.year
        : (this.payroll?.periodStart.slice(0, 4) ?? day.slice(0, 4));
      return { tab, focus, from: `${year}-01-01`, to: `${year}-12-31`, grouping: this.payrollViewMode };
    }
    if (focus === 'movement' || focus === 'trend' || focus === 'daily') {
      return { tab, focus, from, to: day };
    }
    return { tab, focus };
  }

  setPayrollViewMode(mode: 'month' | 'quarter'): void {
    this.payrollViewMode = mode;
    if (mode === 'quarter' && !this.selectedQuarter && this.payrollQuarters.length) {
      this.selectPayrollQuarter();
    }
    this.saveSnapshot();
  }

  selectPayroll(id = this.selectedPayrollId): void {
    const selected = this.batches.find(batch => String(batch.batchId) === id);
    this.selectedPayrollId = selected ? id : 'latest';
    this.payroll = selected ?? this.batches[0] ?? null;
  }

  selectPayrollQuarter(key = this.selectedQuarterKey): void {
    const selected = this.payrollQuarters.find(q => q.key === key);
    this.selectedQuarterKey = selected ? key : 'latest';
    this.selectedQuarter = selected ?? this.payrollQuarters[0] ?? null;
  }

  private rebuildPayrollQuarters(): void {
    const grouped = new Map<string, PayrollBatch[]>();
    for (const b of this.batches) {
      const [year, monthStr] = b.periodStart.split('-');
      const quarter = Math.ceil(Number(monthStr || 1) / 3);
      const key = `${year}-Q${quarter}`;
      const list = grouped.get(key) ?? [];
      list.push(b);
      grouped.set(key, list);
    }
    this.payrollQuarters = [...grouped.entries()]
      .map(([key, list]) => {
        const sorted = [...list].sort((a, b) => a.periodStart.localeCompare(b.periodStart));
        const [year, qPart] = key.split('-Q');
        const quarter = Number(qPart);
        return {
          key,
          year,
          quarter,
          label: `Quý ${quarter}/${year}`,
          periodCodes: sorted.map(b => b.periodCode),
          periodStart: sorted[0].periodStart,
          periodEnd: sorted[sorted.length - 1].periodEnd,
          monthCount: sorted.length,
          employeeCount: sorted.reduce((sum, b) => sum + (b.employeeCount || 0), 0),
          totals: {
            grossPayroll: sumMoney(sorted.map(b => b.totals.grossPayroll)),
            allowances: sumMoney(sorted.map(b => b.totals.allowances)),
            bonuses: sumMoney(sorted.map(b => b.totals.bonuses)),
            deductions: sumMoney(sorted.map(b => b.totals.deductions)),
            netPayroll: sumMoney(sorted.map(b => b.totals.netPayroll))
          }
        };
      })
      .sort((a, b) => b.year.localeCompare(a.year) || b.quarter - a.quarter);
    this.selectPayrollQuarter();
  }

  get payrollQuarterBars(): Array<{
    key: string;
    label: string;
    monthCount: number;
    gross: string;
    net: string;
    grossHeight: number;
    netHeight: number;
    summary: PayrollQuarterSummary | null;
  }> {
    const activeYear = this.selectedQuarter?.year ?? this.payrollQuarters[0]?.year;
    if (!activeYear) return [];
    const byKey = new Map(this.payrollQuarters.map(q => [q.key, q]));
    const yearQuarters = [1, 2, 3, 4].map(q => {
      const key = `${activeYear}-Q${q}`;
      const existing = byKey.get(key) ?? null;
      return { key, label: `Quý ${q}/${activeYear}`, summary: existing };
    });
    const maxVal = Math.max(1, ...yearQuarters.map(it => Number(it.summary?.totals.grossPayroll || 0)));
    return yearQuarters.map(({ key, label, summary }) => {
      const grossNum = Number(summary?.totals.grossPayroll || 0);
      const netNum = Number(summary?.totals.netPayroll || 0);
      return {
        key,
        label,
        monthCount: summary?.monthCount ?? 0,
        gross: summary?.totals.grossPayroll ?? '0',
        net: summary?.totals.netPayroll ?? '0',
        grossHeight: grossNum > 0 ? Math.max(12, Math.round((grossNum / maxVal) * 100)) : 0,
        netHeight: netNum > 0 ? Math.max(10, Math.round((netNum / maxVal) * 100)) : 0,
        summary
      };
    });
  }
  fromDate = '';
  filters!: ReportFilters;
  employeeReport: EmployeeReport | null = null;
  contracts: ContractReport | null = null;
  work: WorkReport | null = null;
  employeeState: LoadState = 'loading';
  contractState: LoadState = 'loading';
  workState: LoadState = 'loading';
  employeeError = '';
  contractError = '';
  workError = '';
  isHr = false;
  isAdmin = false;
  pending: PendingOverview | null = null;
  pendingState: LoadState = 'loading';
  pendingError = '';
  readonly pendingCards = [
    { key: 'attendance', label: 'Công chưa xác nhận', description: 'Bản ghi công', route: '/attendance', query: { pending: 'unconfirmed' } },
    { key: 'leave', label: 'Nghỉ phép chờ duyệt', description: 'Đơn chờ duyệt theo quy trình', route: '/requests', query: { pending: 'leave' } },
    { key: 'overtimeApproval', label: 'OT chờ duyệt', description: 'Đơn đăng ký tăng ca', route: '/overtime', query: { pending: 'approval' } },
    { key: 'overtimeActual', label: 'OT chưa hoàn tất', description: 'Chờ ghi nhận / xác nhận thực tế', route: '/overtime', query: { pending: 'actual' } }
  ] as const;

  ngOnInit(): void {
    this.load(false);
    this.cache?.dataChanged$
      .pipe(debounceTime(80), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (!this.loading) this.load(true);
      });
  }

  get lastUpdatedTime(): string {
    if (!this.lastUpdatedAt) return '';
    return new Intl.DateTimeFormat('vi-VN', {
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
      hour12: false
    }).format(new Date(this.lastUpdatedAt));
  }

  private scheduleAutoRefresh(initialDelayMs: number): void {
    this.autoRefreshSub?.unsubscribe();
    this.autoRefreshSub = timer(initialDelayMs, this.autoRefreshMs)
      .pipe(
        filter(() => !document.hidden && !this.loading),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(() => this.load(true));
  }

  private saveSnapshot(): void {
    if (!this.cache || (!this.isAdmin && !this.isHr)) return;
    this.lastUpdatedAt = this.cache.set<OverviewSnapshot>(this.cacheKey, {
      today: this.today,
      fromDate: this.fromDate,
      filters: this.filters,
      isHr: this.isHr,
      isAdmin: this.isAdmin,
      attendanceStatus: this.attendanceStatus,
      attendanceState: this.attendanceState,
      months: this.months,
      trendsState: this.trendsState,
      batches: this.batches,
      selectedPayrollId: this.selectedPayrollId,
      payrollViewMode: this.payrollViewMode,
      selectedQuarterKey: this.selectedQuarterKey,
      payroll: this.payroll,
      payrollState: this.payrollState,
      pending: this.pending,
      pendingState: this.pendingState,
      pendingError: this.pendingError,
      employeeReport: this.employeeReport,
      contracts: this.contracts,
      work: this.work,
      employeeState: this.employeeState,
      contractState: this.contractState,
      workState: this.workState,
      employeeError: this.employeeError,
      contractError: this.contractError,
      workError: this.workError
    });
  }

  load(force = true): void {
    if (force) this.cache?.invalidate('http:GET:');
    if (!force && this.cache) {
      const cached = this.cache.get<OverviewSnapshot>(this.cacheKey, this.autoRefreshMs);
      if (cached) {
        const s = cached.data;
        this.today = s.today;
        this.fromDate = s.fromDate;
        this.filters = s.filters;
        this.isHr = s.isHr;
        this.isAdmin = s.isAdmin;
        this.attendanceStatus = s.attendanceStatus;
        this.attendanceState = s.attendanceState;
        this.months = s.months;
        this.trendsState = s.trendsState;
        this.batches = s.batches;
        this.selectedPayrollId = s.selectedPayrollId;
        this.payrollViewMode = s.payrollViewMode ?? 'month';
        this.selectedQuarterKey = s.selectedQuarterKey ?? 'latest';
        this.payroll = s.payroll;
        this.rebuildPayrollQuarters();
        this.payrollState = s.payrollState;
        this.pending = s.pending;
        this.pendingState = s.pendingState;
        this.pendingError = s.pendingError;
        this.employeeReport = s.employeeReport;
        this.contracts = s.contracts;
        this.work = s.work;
        this.employeeState = s.employeeState;
        this.contractState = s.contractState;
        this.workState = s.workState;
        this.employeeError = s.employeeError;
        this.contractError = s.contractError;
        this.workError = s.workError;
        this.lastUpdatedAt = cached.updatedAt;
        this.scheduleAutoRefresh(cached.remainingMs);
        return;
      }
    }

    this.requests.unsubscribe();
    this.requests = new Subscription();
    this.attendanceStatus = null; this.attendanceState = 'loading';
    this.months = []; this.trendsState = 'loading';
    this.batches = []; this.payroll = null; this.payrollQuarters = []; this.selectedQuarter = null; this.payrollState = 'loading';
    this.pending = null; this.pendingState = 'loading'; this.pendingError = '';
    this.isHr = this.isAdmin = false;
    this.today = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date());
    this.fromDate = `${this.today.slice(0, 8)}01`;
    this.filters = { fromDate: this.fromDate, toDate: this.today, reportDate: this.today, expiringWithinDays: 30, departmentId: '' };
    this.employeeReport = null; this.contracts = null; this.work = null;
    this.employeeState = this.contractState = this.workState = 'loading';
    this.employeeError = this.contractError = this.workError = '';
    this.requests.add(this.auth.loadCurrentUser().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: profile => {
        this.isHr = profile.role === 'HR';
        this.isAdmin = profile.role === 'ADMIN';
        if (profile.role !== 'ADMIN' && profile.role !== 'HR') { this.failAll('Bạn chưa có quyền xem số liệu tổng quan.'); return; }
        this.loadPending();
        this.pollAttendanceStatus();
        this.loadTrends();
        this.loadDashboardCharts();
        if (this.isHr) this.loadHrOverview();
        else this.loadReports();
        this.scheduleAutoRefresh(this.autoRefreshMs);
      },
      error: error => this.failAll(this.errorMessage(error))
    }));
  }

  loadPending(): void {
    if (!this.isHr && !this.isAdmin) return;
    this.pendingRequest?.unsubscribe();
    this.pending = null; this.pendingState = 'loading'; this.pendingError = '';
    this.pendingRequest = this.api.getPendingOverview().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => {
        const data = { ...result };
        for (const card of this.pendingCards) {
          const item = result?.[card.key];
          const valid = item && (item.state === 'READY'
            ? Number.isSafeInteger(item.count) && item.count! >= 0
            : ['DENIED', 'ERROR'].includes(item.state) && item.count === null);
          data[card.key] = valid ? item : { count: null, state: 'ERROR' };
        }
        this.pending = data; this.pendingState = 'ready';
        this.saveSnapshot();
      },
      error: error => { this.pendingError = this.errorMessage(error); this.pendingState = 'error'; }
    });
    this.requests.add(this.pendingRequest);
  }

  pendingItem(key: 'attendance' | 'leave' | 'overtimeApproval' | 'overtimeActual'): PendingItem | null {
    return this.pending?.[key] ?? null;
  }

  private loadHrOverview(): void {
    this.requests.add(this.api.getHrOverview().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: data => {
        const employees = data?.employees;
        const contracts = data?.contracts;
        const work = data?.work;
        if (Array.isArray(employees?.byDepartment) && Array.isArray(employees?.byStatus) &&
            [...employees.byDepartment, ...employees.byStatus].every(row => Number.isSafeInteger(row?.employeeCount) && row.employeeCount >= 0)) {
          this.employeeReport = employees; this.employeeState = 'ready';
        } else { this.employeeError = 'Dữ liệu tổng quan chưa hợp lệ.'; this.employeeState = 'error'; }
        if (Number.isSafeInteger(contracts?.effectiveCount) && contracts.effectiveCount >= 0 &&
            Number.isSafeInteger(contracts?.expiringCount) && contracts.expiringCount >= 0) {
          this.contracts = contracts; this.contractState = 'ready';
        } else { this.contractError = 'Dữ liệu tổng quan chưa hợp lệ.'; this.contractState = 'error'; }
        if (Number.isSafeInteger(work?.confirmedWorkDays) && work.confirmedWorkDays >= 0 &&
            Number.isSafeInteger(work?.confirmedAbsentDays) && work.confirmedAbsentDays >= 0) {
          this.work = work; this.workState = 'ready';
        } else { this.workError = 'Dữ liệu tổng quan chưa hợp lệ.'; this.workState = 'error'; }
        this.saveSnapshot();
      },
      error: error => this.failAll(this.errorMessage(error))
    }));
  }

  private loadReports(): void {
    this.requests.add(this.api.get('employees', this.filters).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: report => {
        const data = report as EmployeeReport;
        if (!Array.isArray(data?.byDepartment) || !Array.isArray(data?.byStatus) ||
            ![...data.byDepartment, ...data.byStatus].every(row => Number.isSafeInteger(row?.employeeCount) && row.employeeCount >= 0)) {
          this.employeeError = 'Dữ liệu báo cáo chưa hợp lệ.'; this.employeeState = 'error'; return;
        }
        this.employeeReport = data; this.employeeState = 'ready';
        this.saveSnapshot();
      },
      error: error => { this.employeeError = this.errorMessage(error); this.employeeState = 'error'; }
    }));
    this.requests.add(this.api.get('contracts', this.filters).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: report => {
        const data = report as ContractReport;
        if (!Number.isSafeInteger(data?.effectiveCount) || data.effectiveCount < 0 || !Number.isSafeInteger(data?.expiringCount) || data.expiringCount < 0) { this.contractError = 'Dữ liệu báo cáo chưa hợp lệ.'; this.contractState = 'error'; return; }
        this.contracts = data; this.contractState = 'ready';
        this.saveSnapshot();
      },
      error: error => { this.contractError = this.errorMessage(error); this.contractState = 'error'; }
    }));
    this.requests.add(this.api.get('work', this.filters).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: report => {
        const data = report as WorkReport;
        if (!Number.isSafeInteger(data?.confirmedWorkDays) || data.confirmedWorkDays < 0 || !Number.isSafeInteger(data?.confirmedAbsentDays) || data.confirmedAbsentDays < 0) { this.workError = 'Dữ liệu báo cáo chưa hợp lệ.'; this.workState = 'error'; return; }
        this.work = data; this.workState = 'ready';
        this.saveSnapshot();
      },
      error: error => { this.workError = this.errorMessage(error); this.workState = 'error'; }
    }));
  }

  private loadTrends(): void {
    this.requests.add(this.api.getOverviewTrends().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: months => { this.months = months; this.trendsState = 'ready'; this.saveSnapshot(); },
      error: () => { this.trendsState = 'error'; }
    }));
  }

  private loadDashboardCharts(): void {
    if (!this.isAdmin) {
      this.payrollState = 'denied';
      return;
    }
    this.requests.add(this.api.get('payroll', { ...this.filters, fromDate: '0001-01-01' })
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: report => {
          const batches = (report as PayrollReport).batches;
          this.batches = [...batches].sort((a, b) =>
            b.periodEnd.localeCompare(a.periodEnd) || b.periodId - a.periodId || b.versionNo - a.versionNo);
          this.selectPayroll();
          this.rebuildPayrollQuarters();
          this.payrollState = 'ready';
          this.saveSnapshot();
        },
        error: error => { this.payrollState = error.status === 403 ? 'denied' : 'error'; }
      }));
  }

  seriesMax(series: typeof this.chartSeries.work | typeof this.chartSeries.movement): number {
    return this.axisMax(...this.months.flatMap(month => series.map(item => month[item.key])));
  }

  readonly payrollColors = { net: '#1963a5', deductions: '#d38b13' };

  get activePayrollTotals() {
    return this.payrollViewMode === 'quarter' ? this.selectedQuarter?.totals : this.payroll?.totals;
  }

  get payrollGradient(): string {
    const totals = this.activePayrollTotals;
    const net = Number(totals?.netPayroll);
    const deductions = Number(totals?.deductions);
    const gross = Number(totals?.grossPayroll);
    if (!Number.isFinite(gross) || !Number.isFinite(net) || !Number.isFinite(deductions)
        || gross <= 0 || net < 0 || deductions < 0 || Math.abs(net + deductions - gross) > 0.01) {
      return 'var(--track)';
    }
    const boundary = Math.min(100, net / gross * 100);
    return `conic-gradient(${this.payrollColors.net} 0% ${boundary}%, ${this.payrollColors.deductions} ${boundary}% 100%)`;
  }

  payrollPercent(value: string): number | null {
    const gross = Number(this.activePayrollTotals?.grossPayroll);
    return gross > 0 ? Number(value) / gross * 100 : null;
  }

  money(value: string): string {
    return formatMoney(value.replace(/\.0+$/, '')) + ' ₫';
  }

  get loading(): boolean { return [this.employeeState, this.contractState, this.workState, ...(this.isAdmin || this.isHr ? [this.pendingState] : [])].includes('loading'); }
  get departments(): GroupRow[] { return [...(this.employeeReport?.byDepartment || [])].sort((a, b) => b.employeeCount - a.employeeCount); }
  get departmentMax(): number { return this.axisMax(this.departments.reduce((max, row) => Math.max(max, row.employeeCount), 0)); }
  private pollAttendanceStatus(): void {
    this.requests.add(this.api.getAttendanceStatus().pipe(
      catchError(() => {
        this.attendanceState = 'error';
        return EMPTY;
      }),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(data => {
      this.attendanceStatus = data;
      this.attendanceState = 'ready';
      this.saveSnapshot();
    }));
  }

  get statusItems(): StatusItem[] {
    const status = this.attendanceStatus;
    return [
      { label: 'Đi làm', count: status?.present ?? 0, color: '#194e96' },
      { label: 'Vắng', count: status?.absent ?? 0, color: '#ce3050' },
      { label: 'Nghỉ phép', count: status?.leave ?? 0, color: '#8d398c' },
      { label: 'Có lịch nhưng thiếu check-in/check-out', count: status?.missing ?? 0, color: '#d38b13' }
    ];
  }
  get totalEmployees(): number { return this.statusItems.reduce((total, row) => total + row.count, 0); }
  get activeEmployees(): number { return (this.employeeReport?.byStatus || []).find(row => row.groupCode === 'DANG_LAM')?.employeeCount || 0; }
  get statusGradient(): string {
    const total = this.totalEmployees;
    if (!total) return '#dbe7f1';
    let position = 0;
    const stops = this.statusItems.filter(row => row.count > 0).map(row => {
      const start = position; position += row.count / total * 100;
      return `${row.color} ${start}% ${position}%`;
    });
    return `conic-gradient(${stops.join(',')})`;
  }
  get workMax(): number { return this.axisMax(this.work?.confirmedWorkDays || 0, this.work?.confirmedAbsentDays || 0); }
  get contractMax(): number { return this.axisMax(this.contracts?.effectiveCount || 0, this.contracts?.expiringCount || 0); }
  ticks(max: number): number[] { return [max, max * .75, max * .5, max * .25, 0]; }
  number(value: number): string { return new Intl.NumberFormat(this.language.current() === 'en' ? 'en-US' : 'vi-VN', { maximumFractionDigits: 2 }).format(value); }
  date(value: string): string { const [year, month, day] = value.split('-'); return `${day}/${month}/${year}`; }
  private axisMax(...values: number[]): number { return Math.max(4, Math.ceil(Math.max(0, ...values) / 4) * 4); }
  private failAll(message: string): void {
    this.attendanceState = 'error';
    this.trendsState = 'error';
    this.payrollState = 'error';
    this.employeeError = this.contractError = this.workError = message;
    this.employeeState = this.contractState = this.workState = 'error';
  }
  private errorMessage(error: unknown): string {
    if (error instanceof HttpErrorResponse && error.status === 403) return 'Bạn chưa có quyền xem số liệu tổng quan.';
    if (error instanceof HttpErrorResponse && error.status === 401) return 'Phiên đăng nhập đã hết hạn.';
    return 'Không tải được dữ liệu. Vui lòng thử lại.';
  }
}
