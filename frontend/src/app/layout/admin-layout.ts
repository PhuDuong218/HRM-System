import {NotificationBell} from '../shared/notification-bell';
import {FormControl, FormGroup, ReactiveFormsModule, Validators} from '@angular/forms';
import {ExitWorkflowBanner} from '../shared/exit-workflow-banner';
import {HrmNotice} from '../shared/ui/notice';
import {Breadcrumb} from '../shared/breadcrumb';
import {ToastOutlet} from '../shared/ui/toast-outlet';
import {HrmIcon} from '../shared/ui/icon';
import {PendingEditorService} from '../services/pending-editor.service';
import {TranslatePipe} from '../shared/translate.pipe';
import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, HostListener, DestroyRef, ElementRef, ViewChild, inject } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter, finalize } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { navigation, NavigationItem } from '../navigation';
import { LanguageService } from '../services/language.service';
import { ThemeService } from '../services/theme.service';

@Component({
  selector: 'app-admin-layout',
  standalone: true,
  imports:[NotificationBell,ReactiveFormsModule,ExitWorkflowBanner,HrmNotice,ToastOutlet,Breadcrumb,HrmIcon, DatePipe, RouterLink, RouterLinkActive, RouterOutlet,TranslatePipe],
  templateUrl: './admin-layout.html',
  styleUrl: './admin-layout.css'
})
export class AdminLayout {
  private pendingEditor=inject(PendingEditorService);
  @ViewChild('profileDialog') private profileDialog?: ElementRef<HTMLDialogElement>;
  @ViewChild('passwordDialog') private passwordDialog?: ElementRef<HTMLDialogElement>;
  @ViewChild('passwordForm') private passwordForm?: ElementRef<HTMLFormElement>;
  @ViewChild('logoutDialog') private logoutDialog?: ElementRef<HTMLDialogElement>;
  private router = inject(Router);
  private destroyRef = inject(DestroyRef);
  auth = inject(AuthService);
  language = inject(LanguageService);
  private theme = inject(ThemeService);
  showLoginSuccess = (this.router.getCurrentNavigation()?.extras.info as { showLoginSuccess?: boolean } | undefined)?.showLoginSuccess === true;
  loggingOut = false;
  profileLoading = false;
  profileError = '';
  private profileVersion='';
  profileEditing = false;
  profileSaving = false;
  profileMessage = '';
  readonly contactForm = new FormGroup({
    email:new FormControl('',{nonNullable:true,validators:[Validators.email,Validators.maxLength(254)]}),
    phone:new FormControl('',{nonNullable:true,validators:[Validators.pattern('^(?:0[35789][0-9]{8})?$')]}),
    address:new FormControl('',{nonNullable:true,validators:[Validators.maxLength(500)]})
  });
  editProfile(): void {
    const p=this.auth.profile(); if(!p||this.profileSaving)return;
    this.profileLoading=true;this.profileError='';this.profileMessage='';
    this.auth.ownProfile().pipe(takeUntilDestroyed(this.destroyRef),finalize(()=>this.profileLoading=false)).subscribe({next:details=>{
      this.profileVersion=details.version;
      this.contactForm.reset({email:details.email??'',phone:details.phone??'',address:details.address??''});this.profileEditing=true;
    },error:()=>this.profileError='Không tải được phiên bản hồ sơ. Vui lòng thử lại.'});
  }
  cancelProfileEdit(): void {if(!this.profileSaving){this.profileEditing=false;this.profileError='';}}
  saveProfile(): void {
    if(this.profileSaving)return;
    this.contactForm.markAllAsTouched();
    if(this.contactForm.invalid){this.profileError='Kiểm tra email, số điện thoại 10 chữ số và địa chỉ tối đa 500 ký tự.';return;}
    this.profileSaving=true;this.profileError='';
    this.auth.updateProfile({...this.contactForm.getRawValue(),version:this.profileVersion,reason:'Người dùng tự cập nhật thông tin liên hệ'}).pipe(takeUntilDestroyed(this.destroyRef),finalize(()=>this.profileSaving=false)).subscribe({
      next:()=>{this.profileEditing=false;this.profileMessage='Đã cập nhật hồ sơ cá nhân.';},
      error:e=>{this.profileError=e instanceof HttpErrorResponse?(e.error?.loi_chi_tiet??e.error?.detail??'Không lưu được hồ sơ. Vui lòng thử lại.'):'Không lưu được hồ sơ.';}
    });
  }

  passwordLoading = false;
  passwordError = '';
  showCurrentPassword = false;
  showNewPassword = false;
  showConfirmPassword = false;
  get darkMode(): boolean { return this.theme.darkMode(); }
  toggleTheme(): void { this.theme.toggle(); }

  get menu():NavigationItem[]{
    const role=this.auth.profile()?.role||'';
    if(!role)return [];
    if(!['ADMIN','HR'].includes(role))return this.auth.profile()?.departmentHead?[{id:'personnel',label:'Nhân sự phòng ban',children:[{path:'employees',label:'Nhân viên'},{path:'department/assignments',label:'Phân công / Điều chuyển'}]},{id:'time',label:'Thời gian & Đơn từ',children:[{path:'department/schedules',label:'Lịch làm việc'},{path:'department/attendance',label:'Chấm công'},{path:'department/summary',label:'Tổng hợp công theo kỳ'},{path:'department/overtime',label:'Tăng ca'},{path:'requests/head',label:'Quản lý đơn từ'}]},{id:'reports',label:'Báo cáo phòng ban',children:[{path:'department/reports',label:'Báo cáo công phòng ban'}]}]:[];
    const extra=this.auth.profile()?.departmentHead?[{path:'requests/head',label:'Duyệt cấp 1'}]:[];
    return navigation.filter(item=>!item.roles||item.roles.includes(role)).map(item=>item.children?{...item,children:[...item.children.filter(child=>!child.roles||child.roles.includes(role)),...(item.id==='time'?extra:[])]}:item);
  }
  @ViewChild('mobilePanel') private mobilePanel?: ElementRef<HTMLElement>;
  @ViewChild('menuTrigger') private menuTrigger?: ElementRef<HTMLButtonElement>;
  menuOpen = false;
  toggleMobileMenu(): void {
    this.menuOpen = !this.menuOpen;
    if(this.menuOpen) requestAnimationFrame(()=>this.mobilePanel?.nativeElement.querySelector<HTMLButtonElement>('.mobile-close')?.focus());
  }
  closeMobileMenu(): void { this.menuOpen=false;this.menuTrigger?.nativeElement.focus(); }
  @HostListener('document:keydown.escape') closeMenuOnEscape(): void { this.closeFlyout(); if(this.menuOpen)this.closeMobileMenu(); }
  menuKeydown(event: KeyboardEvent): void {
    if(!this.menuOpen||event.key!=='Tab'||!window.matchMedia('(max-width:1023px)').matches)return;
    const controls=Array.from(this.mobilePanel?.nativeElement.querySelectorAll<HTMLElement>('a[href],button:not(:disabled)')||[]).filter(x=>x.getClientRects().length>0);
    const first=controls[0],last=controls[controls.length-1];
    if(event.shiftKey&&document.activeElement===first){event.preventDefault();last?.focus();}
    else if(!event.shiftKey&&document.activeElement===last){event.preventDefault();first?.focus();}
  }
  sidebarCollapsed = false;
  flyout: NavigationItem | null = null;
  flyoutTop = 12;
  readonly menuIcons: Record<string, string> = {
    overview: 'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z',
    personnel: 'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8 M22 21v-2a4 4 0 0 0-3-3.87 M16 3.13a4 4 0 0 1 0 7.75',
    time: 'M12 8v4l3 2 M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0',
    pay: 'M3 6h18v14H3z M3 6l14-3v3 M16 11h5v5h-5z M17 13h1',
    projects: 'M3 7h18v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7z M8 7V5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2 M3 12h18',
    organization: 'M9 3h6v5H9z M3 16h6v5H3z M15 16h6v5h-6z M12 8v4 M6 16v-4h12v4',
    reports: 'M4 3h12l4 4v14H4z M15 3v5h5 M8 17v-3 M12 17v-6 M16 17v-4',
    system: 'M12 3v3 M12 18v3 M3 12h3 M18 12h3 M5.6 5.6l2.1 2.1 M16.3 16.3l2.1 2.1 M5.6 18.4l2.1-2.1 M16.3 7.7l2.1-2.1 M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0'
  };

  toggleSidebar(): void {
    this.sidebarCollapsed = !this.sidebarCollapsed;
    this.closeFlyout();
  }

  previewGroup(item: NavigationItem, event?: Event): void {
    if (!this.sidebarCollapsed || !window.matchMedia('(min-width:1024px)').matches) return;
    const rect = (event?.currentTarget as HTMLElement | null)?.getBoundingClientRect();
    this.flyoutTop = Math.max(12, Math.min(rect?.top ?? 100, window.innerHeight - 360));
    this.flyout = item;
  }

  closeFlyout(): void { this.flyout = null; }

  railFocusOut(event: FocusEvent): void {
    if (!(event.currentTarget as HTMLElement).contains(event.relatedTarget as Node | null)) this.closeFlyout();
  }

  expandedGroups = new Set<string>();

  constructor() {
    if (this.showLoginSuccess) {
      const timer = setTimeout(() => this.showLoginSuccess = false, 5000);
      this.destroyRef.onDestroy(() => clearTimeout(timer));
    }
    this.refreshProfile();
    this.expandCurrentGroup();
    this.router.events.pipe(
      filter(event => event instanceof NavigationEnd),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(() => {
      this.expandCurrentGroup();
      this.closeFlyout();
      this.menuOpen = false;
    });
  }

  openProfile(): void {
    this.profileEditing=false;this.profileMessage='';
    this.profileDialog?.nativeElement.showModal();
    this.refreshProfile();
  }

  closeProfile(): void {
    if(!this.profileSaving)this.profileDialog?.nativeElement.close();
  }

  openPasswordDialog(): void {
    this.profileDialog?.nativeElement.close();
    this.passwordError = '';
    this.passwordDialog?.nativeElement.showModal();
  }

  backToProfile(): void {
    if (this.passwordLoading) return;
    this.passwordDialog?.nativeElement.close();
    this.profileDialog?.nativeElement.showModal();
  }

  resetPasswordForm(): void {
    this.passwordForm?.nativeElement.reset();
    this.passwordError = '';
    this.showCurrentPassword = this.showNewPassword = this.showConfirmPassword = false;
  }

  preventPasswordCloseWhileSaving(event: Event): void {
    if (this.passwordLoading) event.preventDefault();
  }

  changePassword(event: Event, currentPassword: string, newPassword: string, confirmPassword: string): void {
    event.preventDefault();
    if (this.passwordLoading) return;
    this.passwordError = '';
    if (!currentPassword.trim() || !newPassword.trim() || !confirmPassword.trim()) {
      this.passwordError = 'Vui lòng nhập đầy đủ mật khẩu.';
      return;
    }
    if (newPassword.length < 8 || newPassword.length > 72) {
      this.passwordError = 'Mật khẩu mới phải có từ 8 đến 72 ký tự.';
      return;
    }
    if (newPassword !== confirmPassword) {
      this.passwordError = 'Mật khẩu xác nhận không khớp.';
      return;
    }
    if (newPassword === currentPassword) {
      this.passwordError = 'Mật khẩu mới phải khác mật khẩu hiện tại.';
      return;
    }
    this.passwordLoading = true;
    this.auth.changePassword(currentPassword, newPassword, confirmPassword).pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.passwordLoading = false)
    ).subscribe({
      next: () => {
        this.passwordDialog?.nativeElement.close();
        void this.router.navigateByUrl('/login', { state: { passwordChanged: true } });
      },
      error: (error: unknown) => {
        this.passwordError = error instanceof HttpErrorResponse && error.status === 400 &&
          typeof error.error?.loi_chi_tiet === 'string'
          ? error.error.loi_chi_tiet
          : 'Không thể đổi mật khẩu. Vui lòng kiểm tra kết nối và thử lại.';
      }
    });
  }

  refreshProfile(): void {
    if (this.profileLoading) return;
    this.profileLoading = true;
    this.profileError = '';
    this.auth.loadCurrentUser().pipe(
      takeUntilDestroyed(this.destroyRef), finalize(() => this.profileLoading = false)
    ).subscribe({ error: () => this.profileError = 'Không tải được hồ sơ. Vui lòng thử lại.' });
  }

  toggleGroup(id: string, event?: Event): void {
    if (this.sidebarCollapsed && window.matchMedia('(min-width:1024px)').matches) {
      const group = this.menu.find(item => item.id === id);
      if (group) this.previewGroup(group, event);
      return;
    }
    if (this.expandedGroups.has(id)) this.expandedGroups.delete(id); else this.expandedGroups.add(id);
  }

  isGroupActive(item: NavigationItem): boolean {
    return item.children?.some(child => this.router.isActive('/' + child.path, {
      paths: 'subset', queryParams: 'ignored', fragment: 'ignored', matrixParams: 'ignored'
    })) ?? false;
  }

  private expandCurrentGroup(): void {
    const current = this.menu.find(item => this.isGroupActive(item));
    if (current) this.expandedGroups.add(current.id);
  }

  confirmLogout(): void {
    if (this.loggingOut) return;
    this.logoutDialog?.nativeElement.showModal();
  }

  cancelLogout(): void {
    if (!this.loggingOut) this.logoutDialog?.nativeElement.close();
  }

  preventLogoutCloseWhileSaving(event: Event): void {
    if (this.loggingOut) event.preventDefault();
  }

  logout(): void {
    if (this.loggingOut) return;
    this.loggingOut = true;
    this.auth.logout().pipe(takeUntilDestroyed(this.destroyRef), finalize(() => this.loggingOut = false)).subscribe({
      next: loggedOut => {
        if (!loggedOut) return;
        this.logoutDialog?.nativeElement.close();
        void this.router.navigateByUrl('/login', { replaceUrl: true });
      }
    });
  }
}
