// Import các directive, service, component, pipe và tiện ích dùng chung của ứng dụng HRM-System
import { SearchAssistDirective } from '../../shared/search-assist.directive';
import { ActionDialogService } from '../../shared/ui/action-dialog';
import { EditFormDirective } from '../../shared/edit-form.directive';
import { HrmNotice } from '../../shared/ui/notice';
import { PageHeader } from '../../shared/page-header';
import { DetailFocusDirective } from '../../shared/detail-focus.directive';
import { RowViewDirective } from '../../shared/row-view.directive';
import { TranslatePipe } from '../../shared/translate.pipe';
// Import module chuẩn, HTTP client và các API của Angular (component, lifecycle, injection, reactive forms, rxjs)
import { CommonModule } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { AbstractControl, FormArray, FormControl, FormGroup, ReactiveFormsModule, ValidationErrors, ValidatorFn, Validators } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, finalize, forkJoin, map, of, throwError } from 'rxjs';
import { API_BASE_URL } from '../../services/api.config';

// Kiểu chế độ thao tác trên panel chi tiết/biểu mẫu của trang quản lý mẫu ca
type Mode = 'view' | 'create' | 'edit' | 'deactivate' | 'activate';
// Cấu trúc dữ liệu đầu vào khi tạo/cập nhật thông tin mẫu ca làm việc
interface ShiftInput {
  shiftCode: string; shiftName: string; startTime: string; endTime: string;
  endDayOffset: number; breakMinutes: number; active: boolean;
}
// Cấu trúc dữ liệu mẫu ca trả về từ backend (kèm ID định danh)
interface ShiftView extends ShiftInput { shiftId: number; }
// Khoảng nghỉ tính theo số phút lệch (offset) so với thời điểm bắt đầu ca
interface OffsetBreak { startMinute: number; endMinute: number; }
// Payload gửi lên API khi tạo hoặc cập nhật mẫu ca kèm danh sách khoảng nghỉ
interface ShiftPayload { shift: ShiftInput; breaks: OffsetBreak[]; }
// Kiểu FormGroup cho từng dòng khoảng nghỉ trong FormArray
type BreakForm = FormGroup<{ startMinute: FormControl<number>; endMinute: FormControl<number> }>;

// Chuyển chuỗi giờ dạng "HH:mm" thành tổng số phút tính từ 00:00 (0..1439); trả null nếu sai định dạng
function minutes(value: string): number | null {
  if (!/^\d{2}:\d{2}$/.test(value)) return null;
  const [h, m] = value.split(':').map(Number);
  return h < 24 && m < 60 ? h * 60 + m : null;
}
// Validator cấp FormGroup kiểm tra giờ bắt đầu/kết thúc, độ dài ca (<= 24h) và tính hợp lệ/không chồng lấn của các khoảng nghỉ
const shiftValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const start = minutes(control.get('startTime')?.value ?? '');
  const end = minutes(control.get('endTime')?.value ?? '');
  const offset = control.get('endDayOffset')?.value;
  // Kiểm tra định dạng giờ và endDayOffset chỉ được là 0 (cùng ngày) hoặc 1 (sang ngày hôm sau)
  if (start === null || end === null || ![0, 1].includes(offset)) return { timeInvalid: true };
  // Tính tổng thời lượng ca theo phút (1440 phút/ngày) và đảm bảo nằm trong khoảng (0, 1440]
  const duration = end - start + offset * 1440;
  if (duration <= 0 || duration > 1440) return { durationInvalid: true };
  // Sắp xếp các khoảng nghỉ theo startMinute tăng dần để kiểm tra biên và độ chồng chéo
  const intervals = [...(control.get('breaks')?.value as OffsetBreak[] ?? [])].sort((a, b) => a.startMinute - b.startMinute);
  let previousEnd = 0;
  for (const item of intervals) {
    // Mỗi khoảng nghỉ phải có startMinute/endMinute nguyên, startMinute >= 0, endMinute > startMinute và không vượt quá tổng thời lượng ca
    if (!Number.isInteger(item.startMinute) || !Number.isInteger(item.endMinute) || item.startMinute < 0 || item.endMinute <= item.startMinute || item.endMinute > duration) return { breakInvalid: true };
    // Khoảng nghỉ sau không được bắt đầu trước khi khoảng nghỉ trước kết thúc
    if (item.startMinute < previousEnd) return { breakOverlap: true };
    previousEnd = item.endMinute;
  }
  return null;
};

// Khai báo Angular Standalone Component cho màn hình Danh mục ca (/work-shifts)
@Component({
  selector: 'app-work-shifts', standalone: true,
  imports: [SearchAssistDirective, EditFormDirective, HrmNotice, PageHeader, DetailFocusDirective, RowViewDirective, CommonModule, ReactiveFormsModule, TranslatePipe],
  templateUrl: './work-shifts.html', styleUrl: '../work-module.css',
})
export class WorkShiftsPage implements OnInit {
  // Tiêm hộp thoại xác nhận hành động và các dependency dịch vụ/hạ tầng của Angular
  private actionDialogInPage = inject(ActionDialogService);

  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  // Đường dẫn gốc API quản lý ca làm việc
  private readonly url = `${API_BASE_URL}/management/shifts`;
  // Danh sách toàn bộ mẫu ca tải từ backend
  records: ShiftView[] = [];
  // Danh sách lịch sử thao tác (audit) của mẫu ca đang chọn
  history: Array<{ id: number; action: string; actor: string; occurredAt: string; reason: string | null; beforeJson: string | null; afterJson: string | null }> = [];
  // Trạng thái tải lịch sử, thông báo lỗi và bộ đếm phiên bản chống race-condition khi đổi ca nhanh
  historyLoading = false; historyError = ''; private historyVersion = 0;
  // Tải lịch sử thay đổi của mẫu ca hiện đang được chọn
  loadHistory(): void {
    if (!this.selected) return; const id = this.selected.shiftId, version = ++this.historyVersion;
    this.history = []; this.historyError = ''; this.historyLoading = true;
    this.http.get<typeof this.history>(this.url + '/' + id + '/history').pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      // Chỉ cập nhật state nếu response thuộc lần gọi mới nhất và đúng mẫu ca đang mở
      next: rows => { if (version === this.historyVersion && this.selected?.shiftId === id) { this.history = rows; this.historyLoading = false; } },
      error: e => { if (version === this.historyVersion && this.selected?.shiftId === id) { this.historyError = 'Không tải được lịch sử thao tác. Vui lòng thử lại.'; this.historyLoading = false; } }
    });
  }
  // Việt hóa mã hành động audit sang nhãn hiển thị tiếng Việt
  historyLabel(action: string): string { return ({ WORK_SHIFT_CREATE: 'Tạo ca', WORK_SHIFT_UPDATE: 'Sửa ca', WORK_SHIFT_BASIC_INFO_UPDATE: 'Đổi tên ca', WORK_SHIFT_ACTIVATE: 'Mở khóa ca', WORK_SHIFT_DEACTIVATE: 'Khóa ca' } as Record<string, string>)[action] ?? action; }
  // So sánh beforeJson và afterJson để trích xuất các trường thay đổi phục vụ hiển thị lịch sử
  historyChanges(h: { beforeJson: string | null; afterJson: string | null }): Array<{ label: string; before: string; after: string }> {
    const labels: Record<string, string> = { shiftName: 'Tên ca', startTime: 'Giờ bắt đầu', endTime: 'Giờ kết thúc', endDayOffset: 'Ngày kết thúc (+ngày)', breakMinutes: 'Tổng phút nghỉ', active: 'Trạng thái' };
    try {
      const before = JSON.parse(h.beforeJson || '{}') || {}, after = JSON.parse(h.afterJson || '{}') || {}; const value = (k: string, v: unknown) => v == null ? '—' : k === 'active' ? (v ? 'Hoạt động' : 'Đã khóa') : String(v);
      return Object.entries(labels).filter(([k]) => Object.hasOwn(after, k) && JSON.stringify(before[k]) !== JSON.stringify(after[k])).map(([k, label]) => ({ label, before: value(k, before[k]), after: value(k, after[k]) }));
    } catch { return []; }
  }
  // Trạng thái mẫu ca đang chọn, khoảng nghỉ chi tiết và cờ báo đã tải/cảnh báo dữ liệu nghỉ
  selected: ShiftView | null = null;
  selectedBreaks: OffsetBreak[] = [];
  breaksLoaded = false;
  detailsWarning = '';
  // Chế độ làm việc hiện tại và trạng thái mở/sẵn sàng của panel bên cạnh
  mode: Mode = 'view';
  panelOpen = false; detailsReady = false;
  // Các cờ trạng thái đang tải danh sách, tải chi tiết hoặc đang lưu dữ liệu
  loading = false; detailLoading = false; saving = false;
  // Thông báo lỗi chung, lỗi trên panel và thông báo thao tác thành công
  error = ''; panelError = ''; success = '';
  // Cờ đánh dấu ca dữ liệu cũ có breakMinutes > 0 nhưng chưa có bản ghi khoảng nghỉ chi tiết
  private unresolvedLegacyBreaks = false;
  // Validator chặn lưu khi gặp dữ liệu nghỉ cũ chưa khai báo chi tiết khoảng nghỉ
  private readonly legacyBreakValidator: ValidatorFn = control =>
    this.unresolvedLegacyBreaks && (control.get('breaks')?.value as OffsetBreak[]).length === 0
      ? { legacyBreakDetails: true } : null;
  // FormControl nhập lý do bắt buộc khi khóa hoặc mở khóa mẫu ca
  readonly deactivateReason = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.maxLength(1000)],
  });
  // FormGroup chính cho biểu mẫu tạo/chỉnh sửa mẫu ca và danh sách khoảng nghỉ
  readonly form = new FormGroup({
    shiftCode: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(50), Validators.pattern(/^[A-Za-z0-9_-]+$/)] }),
    shiftName: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(200)] }),
    startTime: new FormControl('08:00', { nonNullable: true, validators: [Validators.required] }),
    endTime: new FormControl('17:00', { nonNullable: true, validators: [Validators.required] }),
    endDayOffset: new FormControl(0, { nonNullable: true, validators: [Validators.required] }),
    active: new FormControl(true, { nonNullable: true }),
    breaks: new FormArray<BreakForm>([]),
  }, { validators: [shiftValidator, this.legacyBreakValidator] });
  // FormGroup cho bộ lọc tìm kiếm danh sách mẫu ca ở phía trên bảng
  readonly searchForm = new FormGroup({
    keyword: new FormControl('', { nonNullable: true }),
    startFrom: new FormControl('', { nonNullable: true }), startTo: new FormControl('', { nonNullable: true }),
    endFrom: new FormControl('', { nonNullable: true }), endTo: new FormControl('', { nonNullable: true }),
    status: new FormControl<'all' | 'active' | 'inactive'>('all', { nonNullable: true }),
  });
  // Lưu bộ lọc đã được áp dụng (chỉ cập nhật khi bấm Tìm kiếm hoặc Xóa lọc)
  private appliedFilters = this.searchForm.getRawValue();
  // Getter truy cập nhanh FormArray các khoảng nghỉ
  get breaks(): FormArray<BreakForm> { return this.form.controls.breaks; }
  // Cờ tổng hợp cho biết trang đang bận xử lý bất đồng bộ hay không
  get busy(): boolean { return this.loading || this.detailLoading || this.saving; }
  // Tính tổng số phút nghỉ hợp lệ từ các dòng khoảng nghỉ hiện tại
  get totalBreakMinutes(): number { return this.breaks.getRawValue().reduce((sum, b) => sum + Math.max(0, b.endMinute - b.startMinute), 0); }
  // Tiêu đề động của panel theo chế độ đang mở
  get panelTitle(): string {
    return { view: 'Thông tin chi tiết', create: 'Thêm ca làm việc', edit: 'Chỉnh sửa ca làm việc', deactivate: 'Xác nhận khóa ca', activate: 'Xác nhận mở khóa ca' }[this.mode];
  }
  // Trạng thái mở dropdown gợi ý từ khóa tìm kiếm và danh sách gợi ý khớp từ khóa
  shiftSuggestionsOpen = false;
  get shiftSuggestions(): ShiftView[] { const q = this.normalize(this.searchForm.controls.keyword.value); return q ? this.records.filter(r => this.normalize(r.shiftCode + ' ' + r.shiftName).includes(q)) : []; }
  // Chọn một gợi ý mẫu ca, điền mã ca vào ô tìm kiếm và thực hiện lọc ngay
  chooseShiftSuggestion(row: ShiftView): void { this.searchForm.controls.keyword.setValue(row.shiftCode); this.shiftSuggestionsOpen = false; this.search(); }
  // Chuẩn hóa chuỗi tiếng Việt (bỏ dấu, chuyển đ/Đ thành d/D, viết thường) để tìm kiếm không dấu/không phân biệt hoa thường
  private normalize(value: string): string {
    return value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd').replace(/Đ/g, 'D').toLowerCase().trim();
  }
  // Kiểm tra tính hợp lệ của khoảng giờ lọc bắt đầu / kết thúc trước khi lọc
  get filterError(): string {
    const f = this.searchForm.getRawValue();
    if (f.startFrom && f.startTo && f.startFrom > f.startTo) return 'Khoảng giờ bắt đầu không hợp lệ: Từ giờ phải nhỏ hơn hoặc bằng Đến giờ.';
    if (f.endFrom && f.endTo && f.endFrom > f.endTo) return 'Khoảng giờ kết thúc không hợp lệ: Từ giờ phải nhỏ hơn hoặc bằng Đến giờ.';
    return '';
  }
  // Lọc danh sách mẫu ca theo từ khóa, khung giờ bắt đầu/kết thúc và trạng thái hoạt động
  get filteredRecords(): ShiftView[] {
    const f = this.appliedFilters, keyword = this.normalize(f.keyword);
    return this.records.filter(row => {
      const start = row.startTime.slice(0, 5), end = row.endTime.slice(0, 5);
      return (!keyword || this.normalize(`${row.shiftCode} ${row.shiftName}`).includes(keyword))
        && (!f.startFrom || start >= f.startFrom) && (!f.startTo || start <= f.startTo)
        && (!f.endFrom || end >= f.endFrom) && (!f.endTo || end <= f.endTo)
        && (f.status === 'all' || (f.status === 'active' ? row.active : !row.active));
    });
  }
  // Áp dụng các giá trị hiện tại của searchForm nếu không có lỗi khoảng giờ lọc
  search(): void {
    if (this.filterError) return;
    this.appliedFilters = this.searchForm.getRawValue();
  }
  // Đặt lại toàn bộ bộ lọc tìm kiếm về mặc định và cập nhật danh sách hiển thị
  clearFilters(): void {
    this.searchForm.reset();
    this.appliedFilters = this.searchForm.getRawValue();
  }
  // Tự động tải danh sách mẫu ca khi component khởi tạo
  ngOnInit(): void { this.load(); }
  // Gọi tải danh sách mẫu ca nếu component không đang bận xử lý
  load(): void { if (!this.busy) this.fetchList(); }
  // Gửi HTTP GET lấy danh sách mẫu ca từ backend
  private fetchList(): void {
    this.loading = true; this.error = '';
    this.http.get<ShiftView[]>(this.url).pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.loading = false)).subscribe({
      next: rows => this.records = rows,
      error: e => this.error = this.message(e),
    });
  }
  // Mở panel tạo mới mẫu ca và reset form về giá trị mặc định
  openCreate(): void {
    if (this.busy) return;
    this.mode = 'create'; this.panelOpen = true; this.selected = null; this.selectedBreaks = [];
    this.breaksLoaded = true; this.detailsWarning = '';
    this.unresolvedLegacyBreaks = false;
    this.detailsReady = true; this.panelError = ''; this.success = '';
    this.breaks.clear();
    this.form.reset({ shiftCode: '', shiftName: '', startTime: '08:00', endTime: '17:00', endDayOffset: 0, active: true });
    this.form.controls.shiftCode.enable();
  }
  // Mở panel ở chế độ xem chi tiết một mẫu ca
  view(row: ShiftView): void { this.openExisting(row, 'view'); }
  // Mở panel ở chế độ chỉnh sửa một mẫu ca
  edit(row: ShiftView): void { this.openExisting(row, 'edit'); }
  // Tải thông tin chi tiết mẫu ca, lịch sử và danh sách khoảng nghỉ khi xem hoặc sửa
  private openExisting(row: ShiftView, mode: 'view' | 'edit'): void {
    if (this.busy) return;
    this.mode = mode; this.panelOpen = true; this.selected = row; this.selectedBreaks = []; this.loadHistory();
    this.breaksLoaded = false; this.detailsWarning = '';
    this.detailsReady = false; this.detailLoading = true; this.panelError = ''; this.success = '';
    // Hai chế độ cấu hình backend công bố API khoảng nghỉ ở hai URL khác nhau.
    // Chỉ thử URL thay thế khi URL đầu trả 404; không vượt qua lỗi phân quyền.
    const breakRequest = this.http.get<{ shift: ShiftView; breaks: OffsetBreak[] }>(
      `${this.url}/${row.shiftId}/details`,
    ).pipe(
      catchError((e: unknown) => e instanceof HttpErrorResponse && e.status === 404
        ? this.http.get<{ shiftId: number; breaks: OffsetBreak[] }>(`${API_BASE_URL}/management/work-time-details/shifts/${row.shiftId}/breaks`)
        : throwError(() => e)),
      map(detail => ({ breaks: detail.breaks as OffsetBreak[] | null, warning: '' })),
      catchError((e: unknown) => of({
        breaks: null as OffsetBreak[] | null,
        warning: `Đã tải thông tin ca nhưng chưa tải được khoảng nghỉ chi tiết. ${this.message(e)} Không thể sửa khi chưa tải đủ dữ liệu.`,
      })),
    );
    // Gọi song song API lấy thông tin ca và API lấy khoảng nghỉ chi tiết
    forkJoin({
      shift: this.http.get<ShiftView>(`${this.url}/${row.shiftId}`),
      detail: breakRequest,
    }).pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.detailLoading = false)).subscribe({
      next: ({ shift, detail }) => {
        this.selected = shift;
        this.breaksLoaded = detail.breaks !== null;
        this.detailsWarning = detail.warning;
        this.selectedBreaks = (detail.breaks ?? []).map(b => ({ ...b }));
        // Phát hiện trường hợp ca cũ có tổng phút nghỉ nhưng danh sách khoảng nghỉ chi tiết đang trống
        this.unresolvedLegacyBreaks = this.breaksLoaded && shift.breakMinutes > 0 && this.selectedBreaks.length === 0;
        if (this.unresolvedLegacyBreaks) {
          this.detailsWarning = `Ca cũ có ${shift.breakMinutes} phút nghỉ tổng nhưng chưa có giờ nghỉ chi tiết. Hãy nhập các khoảng nghỉ thực tế trước khi lưu; hệ thống không tự suy đoán giờ nghỉ.`;
        }
        // Nếu chưa tải được khoảng nghỉ chi tiết thì ép về chế độ xem để tránh lưu thiếu dữ liệu
        if (!this.breaksLoaded) this.mode = 'view';
        this.patchForm(shift, this.selectedBreaks); this.detailsReady = true;
      },
      error: e => this.panelError = this.message(e),
    });
  }
  // Tải lại chi tiết mẫu ca hiện tại khi người dùng bấm thử lại sau lỗi
  retryDetails(): void { if (this.selected) this.openExisting(this.selected, this.mode === 'edit' ? 'edit' : 'view'); }
  // Đổ dữ liệu mẫu ca và danh sách khoảng nghỉ vào FormGroup/FormArray và khóa shiftCode khi sửa
  private patchForm(shift: ShiftView, intervals: OffsetBreak[]): void {
    // FormArray cần tạo control trước khi bind dữ liệu.
    this.breaks.clear({ emitEvent: false });
    intervals.forEach(b => this.breaks.push(this.createBreak(b), { emitEvent: false }));
    this.form.patchValue({ shiftCode: shift.shiftCode, shiftName: shift.shiftName, startTime: shift.startTime.slice(0, 5), endTime: shift.endTime.slice(0, 5), endDayOffset: shift.endDayOffset, active: shift.active });
    this.form.controls.shiftCode.disable({ emitEvent: false });
    this.form.updateValueAndValidity(); this.form.markAsPristine(); this.form.markAsUntouched();
  }
  // Tạo một FormGroup đại diện cho khoảng nghỉ (startMinute, endMinute) kèm validator cơ bản
  private createBreak(b: OffsetBreak = { startMinute: 0, endMinute: 1 }): BreakForm {
    return new FormGroup({
      startMinute: new FormControl(b.startMinute, { nonNullable: true, validators: [Validators.required, Validators.min(0)] }),
      endMinute: new FormControl(b.endMinute, { nonNullable: true, validators: [Validators.required, Validators.min(1)] }),
    });
  }
  // Quy đổi phút lệch (offset) của một khoảng nghỉ sang giờ đồng hồ "HH:mm" để hiển thị trên giao diện
  breakClock(index: number, key: 'startMinute' | 'endMinute'): string {
    const start = minutes(this.form.controls.startTime.value), offset = this.breaks.at(index).controls[key].value;
    if (start === null || !Number.isFinite(offset)) return ''; const total = (start + offset) % 1440; return String(Math.floor(total / 60)).padStart(2, '0') + ':' + String(total % 60).padStart(2, '0');
  }
  // Xác định mốc thời gian của khoảng nghỉ rơi vào cùng ngày hay ngày hôm sau so với giờ bắt đầu ca
  breakDay(index: number, key: 'startMinute' | 'endMinute'): string { const start = minutes(this.form.controls.startTime.value); return start !== null && start + this.breaks.at(index).controls[key].value >= 1440 ? 'Ngày hôm sau' : 'Cùng ngày'; }
  // Cập nhật phút lệch (offset) trong FormArray khi người dùng nhập giờ đồng hồ trên input
  setBreakClock(index: number, key: 'startMinute' | 'endMinute', event: Event): void {
    const value = minutes((event.target as HTMLInputElement).value), start = minutes(this.form.controls.startTime.value); let offset = NaN;
    if (value !== null && start !== null) { offset = value - start; if (this.form.controls.endDayOffset.value === 1 && (offset < 0 || key === 'endMinute' && offset === 0)) offset += 1440; }
    this.breaks.at(index).controls[key].setValue(offset); this.breaks.at(index).controls[key].markAsTouched(); this.form.markAsDirty();
  }
  // Thêm một dòng khoảng nghỉ mới vào FormArray
  addBreak(): void { if (!this.busy) { this.breaks.push(this.createBreak()); this.form.markAsDirty(); } }
  // Xóa một dòng khoảng nghỉ theo vị trí index
  removeBreak(index: number): void { if (!this.busy) { this.breaks.removeAt(index); this.form.markAsDirty(); } }
  // Validate form, hiển thị hộp thoại xác nhận và gửi POST (tạo mới) hoặc PUT (cập nhật) mẫu ca
  async save(): Promise<void> {
    if (this.busy || !this.detailsReady || !this.breaksLoaded || !['create', 'edit'].includes(this.mode)) return;
    this.form.markAllAsTouched();
    const v = this.form.getRawValue(), name = v.shiftName.trim();
    if (!name) this.form.controls.shiftName.setErrors({ required: true });
    if (this.form.invalid) return;
    const creating = this.mode === 'create', target = this.selected;
    if (!creating && !target) return;
    // Chuẩn hóa và sắp xếp danh sách khoảng nghỉ trước khi gửi payload lên server
    const intervals = v.breaks.map(b => ({ ...b })).sort((a, b) => a.startMinute - b.startMinute);
    const body: ShiftPayload = {
      shift: {
        shiftCode: creating ? v.shiftCode.trim() : target!.shiftCode, shiftName: name,
        startTime: `${v.startTime}:00`, endTime: `${v.endTime}:00`, endDayOffset: v.endDayOffset,
        breakMinutes: this.totalBreakMinutes, active: v.active,
      }, breaks: intervals
    };
    const endDay = v.endDayOffset === 1 ? ' (ngày hôm sau)' : '';
    const question = creating
      ? 'Bạn có chắc chắn muốn thêm ca làm việc này?'
      : 'Bạn có chắc chắn muốn lưu các thay đổi của ca làm việc này?';
    // Chờ người dùng xác nhận trong dialog trước khi gọi API ghi dữ liệu
    if (!(await this.actionDialogInPage.confirm(`${question}\n\nMã ca: ${body.shift.shiftCode}\nTên ca: ${name}\nThời gian: ${v.startTime} – ${v.endTime}${endDay}\nTổng phút nghỉ: ${body.shift.breakMinutes}`))) return;
    const request = creating ? this.http.post<ShiftView>(this.url, body) : this.http.put<ShiftView>(`${this.url}/${target!.shiftId}`, body);
    this.saving = true; this.panelError = ''; this.success = '';
    request.pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.saving = false)).subscribe({
      next: saved => {
        this.selected = saved; this.selectedBreaks = intervals; this.patchForm(saved, intervals); this.mode = 'view';
        this.success = creating ? 'Đã thêm ca làm việc.' : 'Đã cập nhật ca làm việc.'; this.loadHistory();
        this.fetchList();
      },
      error: e => this.panelError = this.message(e),
    });
  }
  // Hủy chỉnh sửa (quay về chế độ xem nếu đang sửa) hoặc đóng panel
  cancel(): void {
    if (this.busy) return;
    if (this.mode === 'edit' && this.selected && this.detailsReady) {
      this.patchForm(this.selected, this.selectedBreaks); this.mode = 'view'; this.panelError = '';
    } else this.close();
  }
  // Mở panel xác nhận khóa hoặc mở khóa mẫu ca và reset ô nhập lý do
  askDeactivate(row: ShiftView): void {
    if (this.busy) return;
    this.mode = row.active ? 'deactivate' : 'activate'; this.panelOpen = true; this.selected = row; this.selectedBreaks = [];
    this.detailsReady = false; this.panelError = ''; this.success = '';
    this.deactivateReason.reset();
  }
  // Kiểm tra lý do bắt buộc, xác nhận qua dialog và gửi PATCH activate/deactivate kèm lý do
  async confirmDeactivate(): Promise<void> {
    if (this.busy || !['deactivate', 'activate'].includes(this.mode) || !this.selected) return;
    const activating = this.mode === 'activate';
    this.deactivateReason.markAsTouched();
    const reason = this.deactivateReason.value.trim();
    if (!reason) this.deactivateReason.setErrors({ required: true });
    if (this.deactivateReason.invalid) return;
    if (!(await this.actionDialogInPage.confirm(`Bạn có chắc chắn muốn ${activating ? 'mở khóa' : 'khóa'} ca làm việc này?\n\nMã ca: ${this.selected.shiftCode}\nTên ca: ${this.selected.shiftName}\nLý do: ${reason}\n\nCa sẽ chuyển sang trạng thái ${activating ? 'hoạt động' : 'ngừng hoạt động'}.`))) return;
    this.saving = true; this.panelError = '';
    const id = this.selected.shiftId;
    // API khóa thống nhất ở cả hai chế độ backend, luôn lưu lý do vào audit.
    this.http.patch<ShiftView>(`${this.url}/${id}/${activating ? 'activate' : 'deactivate'}`, { reason }).pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.saving = false),
    ).subscribe({
      next: () => {
        this.panelOpen = false; this.selected = null; this.mode = 'view';
        this.success = activating ? 'Đã mở khóa ca làm việc.' : 'Đã khóa ca làm việc.'; this.fetchList();
      },
      error: e => this.panelError = this.message(e),
    });
  }
  // Đóng panel và dọn dẹp trạng thái chi tiết/cảnh báo đang mở
  close(): void {
    if (this.busy) return;
    this.panelOpen = false; this.selected = null; this.selectedBreaks = [];
    this.breaksLoaded = false; this.detailsWarning = '';
    this.detailsReady = false; this.mode = 'view'; this.panelError = '';
  }
  // Trích xuất thông báo lỗi chi tiết từ HttpErrorResponse hoặc trả về thông báo dự phòng theo mã HTTP
  private message(error: unknown): string {
    if (!(error instanceof HttpErrorResponse)) return 'Không thể xử lý yêu cầu.';
    const body: unknown = error.error;
    let detail = '';
    if (body && typeof body === 'object') {
      const data = body as Record<string, unknown>;
      for (const key of ['detail', 'loi_chi_tiet', 'message']) {
        if (typeof data[key] === 'string') { detail = data[key] as string; break; }
      }
    }
    const fallback = error.status === 401 ? 'Phiên đăng nhập không hợp lệ.'
      : error.status === 403 ? 'Bạn không có quyền thực hiện thao tác này.'
        : error.status === 404 ? 'Không tìm thấy ca hoặc API.'
          : error.status === 409 ? 'Dữ liệu hoặc trạng thái ca không cho phép thao tác.'
            : `Yêu cầu thất bại (HTTP ${error.status || 'network'}).`;
    return detail ? `${fallback} ${detail}` : fallback;
  }
}