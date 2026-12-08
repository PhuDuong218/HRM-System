import { Pagination } from './pagination';
import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription } from 'rxjs';
import { API_BASE_URL } from '../services/api.config';
interface TenureRow {employeeId:number;employeeCode:string;fullName:string;hireDate:string;endDate:string;status:string;tenure:{years:number;months:number;days:number;totalMonths:number;seniorityAllowance?:number;tierLabel?:string}}
interface TenureReport {asOf:string;totalEmployees:number;underOneYear:number;oneToFiveYears:number;fiveYearsOrMore:number;items:TenureRow[];page:number;totalPages:number}
@Component({selector:'app-seniority-report',standalone:true,imports: [Pagination,FormsModule,DatePipe],template:`
<section class="surface p-3 mt-3" aria-label="Thống kê thâm niên">
 <div class="d-flex justify-content-between align-items-start flex-wrap gap-2">
  <div>
   <h2 class="h5 mb-1">🎖️ Thâm niên nhân sự &amp; Định mức Phụ cấp thâm niên</h2>
   <p class="small text-muted mb-2">Tính theo ngày vào làm của đợt công tác hiện tại; dừng tại ngày nghỉ việc. Chính sách phụ cấp thâm niên: <strong>1 năm = 500.000đ</strong> · <strong>2 năm = 800.000đ</strong> · <strong>3–4 năm = 1.200.000đ</strong> · <strong>≥ 5 năm = 1.500.000đ + 300.000đ/năm</strong> (tự động đồng bộ vào Phụ cấp &amp; Bảng lương hàng tháng).</p>
  </div>
 </div>
 <form class="d-flex gap-2 flex-wrap align-items-end" (ngSubmit)="load(0)">
  <label>Ngày thống kê<input class="form-control" type="date" name="asOf" [(ngModel)]="asOf" required></label>
  <label>Mã / tên nhân viên<input class="form-control" name="keyword" [(ngModel)]="keyword" maxlength="200" placeholder="Nhập một phần mã hoặc tên"></label>
  <button class="btn btn-primary" [disabled]="loading">Tìm kiếm</button>
 </form>
 @if(error){<p class="alert alert-danger mt-2" role="alert">{{error}}</p>}
 @if(loading){<p role="status">Đang tải thâm niên…</p>}
 @if(result){
  <div class="d-flex flex-wrap gap-3 my-3 p-2 bg-light rounded border">
   <span>Tổng nhân sự: <strong>{{result.totalEmployees}}</strong></span>
   <span>Dưới 1 năm (0đ): <strong>{{result.underOneYear}}</strong></span>
   <span>Từ 1 đến dưới 5 năm (500k – 1.2tr): <strong>{{result.oneToFiveYears}}</strong></span>
   <span>Từ 5 năm trở lên (≥ 1.5tr): <strong class="text-primary">{{result.fiveYearsOrMore}}</strong></span>
   <span class="ms-auto">Tổng PC thâm niên trang này: <strong class="text-success">{{pageAllowanceTotal.toLocaleString('vi-VN')}} đ/tháng</strong></span>
  </div>
  <div class="table-responsive"><table class="table align-middle"><thead><tr><th>Nhân viên</th><th>Ngày vào làm</th><th>Tính đến</th><th>Thâm niên công tác</th><th>Bậc thâm niên</th><th class="text-end">Phụ cấp thâm niên / kỳ</th><th>Trạng thái</th></tr></thead><tbody>
  @for(row of result.items;track row.employeeId){<tr><td class="fw-semibold">{{row.employeeCode}} – {{row.fullName}}</td><td>{{row.hireDate|date:'dd/MM/yyyy'}}</td><td>{{row.endDate|date:'dd/MM/yyyy'}}</td><td><strong>{{row.tenure.years}} năm</strong> {{row.tenure.months}} tháng {{row.tenure.days}} ngày <small class="text-muted">({{row.tenure.totalMonths}} tháng)</small></td><td><span class="badge" [class.text-bg-primary]="row.tenure.years>=5" [class.text-bg-info]="row.tenure.years>=1&&row.tenure.years<5" [class.text-bg-secondary]="row.tenure.years<1">{{tierLabel(row)}}</span></td><td class="text-end fw-bold" [class.text-success]="allowanceAmount(row)>0" [class.text-muted]="allowanceAmount(row)===0">{{allowanceAmount(row)>0 ? '+'+allowanceAmount(row).toLocaleString('vi-VN')+' đ' : '0 đ (Chưa đủ 1 năm)'}}</td><td>{{row.status==='DA_NGHI'?'Đã nghỉ việc':'Đang làm việc'}}</td></tr>}
  @empty{<tr><td colspan="7">Không có nhân viên phù hợp trong phạm vi được cấp.</td></tr>}
  </tbody></table></div>
  <app-pagination [page]="result.page" [pages]="result.totalPages" [busy]="loading" (pageChange)="load($event)" />
 }
</section>`})
export class SeniorityReport implements OnInit {
 private http=inject(HttpClient);private destroy=inject(DestroyRef);private request?:Subscription;
 asOf=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Ho_Chi_Minh',year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date());keyword='';loading=false;error='';result:TenureReport|null=null;
 ngOnInit(){this.load(0);}
 allowanceAmount(row:TenureRow):number{
  if(typeof row.tenure.seniorityAllowance==='number')return row.tenure.seniorityAllowance;
  const y=row.tenure.years||0;
  if(y<1)return 0;if(y===1)return 500000;if(y===2)return 800000;if(y<=4)return 1200000;return 1500000+(y-5)*300000;
 }
 tierLabel(row:TenureRow):string{
  if(row.tenure.tierLabel)return row.tenure.tierLabel;
  const y=row.tenure.years||0;
  if(y<1)return 'Dưới 1 năm (Chưa hưởng)';if(y===1)return 'Bậc 1 (Đủ 1 năm)';if(y===2)return 'Bậc 2 (Đủ 2 năm)';if(y<=4)return 'Bậc 3 (3 – 4 năm)';return `Bậc 4+ (${y} năm cống hiến)`;
 }
 get pageAllowanceTotal():number{return (this.result?.items||[]).reduce((s,r)=>s+this.allowanceAmount(r),0);}
 load(page:number){this.request?.unsubscribe();this.error='';this.result=null;if(!this.asOf){this.error='Chọn ngày thống kê.';return;}this.loading=true;this.request=this.http.get<TenureReport>(API_BASE_URL+'/reports/seniority',{params:{asOf:this.asOf,keyword:this.keyword.trim(),page,size:10}}).pipe(takeUntilDestroyed(this.destroy)).subscribe({next:r=>{this.result=r;this.loading=false;},error:e=>{this.loading=false;this.error=e.status===403?'Bạn không có quyền xem thâm niên.':e.status===400?'Ngày thống kê không hợp lệ hoặc ở tương lai.':'Không tải được thâm niên. Vui lòng thử lại.';}});}
}
