import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { API_BASE_URL } from './api.config';
import { SpringPage } from '../models/page.model';
import {
  ProjectExpenseDecisionRequest,
  ProjectExpenseRequest,
  ProjectExpenseResponse,
  ProjectExpenseStatus,
  ProjectExpenseSummaryResponse,
  ProjectFilterParams,
  ProjectIssueRequest,
  ProjectIssueResolveRequest,
  ProjectIssueResponse,
  ProjectIssueSeverity,
  ProjectIssueStatus,
  ProjectIssueType,
  ProjectMemberEndRequest,
  ProjectMemberRequest,
  ProjectMemberResponse,
  ProjectPriority,
  ProjectProgressReportRequest,
  ProjectProgressReportResponse,
  ProjectRequest,
  ProjectResponse,
  ProjectStatus,
  ProjectTaskRequest,
  ProjectTaskResponse,
  ProjectTaskStatus,
  ProjectTaskStatusUpdateRequest,
} from '../models/project.model';

@Injectable({ providedIn: 'root' })
export class ProjectService {
  private http = inject(HttpClient);
  private readonly baseUrl = `${API_BASE_URL}/projects`;

  // ================= DỰ ÁN =================

  list(filters?: ProjectFilterParams): Observable<ProjectResponse[]> {
    let params = new HttpParams();
    if (filters?.keyword?.trim()) {
      params = params.set('keyword', filters.keyword.trim());
    }
    if (filters?.status) {
      params = params.set('status', filters.status);
    }
    return this.http
      .get<ProjectResponse[] | SpringPage<ProjectResponse>>(this.baseUrl, { params })
      .pipe(map((res) => (Array.isArray(res) ? res : res?.content ?? [])));
  }

  getById(projectId: number): Observable<ProjectResponse> {
    return this.http.get<ProjectResponse>(`${this.baseUrl}/${projectId}`);
  }

  create(body: ProjectRequest): Observable<ProjectResponse> {
    return this.http.post<ProjectResponse>(this.baseUrl, body);
  }

  update(projectId: number, body: ProjectRequest): Observable<ProjectResponse> {
    return this.http.put<ProjectResponse>(`${this.baseUrl}/${projectId}`, body);
  }

  updateStatus(projectId: number, status: ProjectStatus): Observable<ProjectResponse> {
    return this.http.patch<ProjectResponse>(`${this.baseUrl}/${projectId}/status`, { status });
  }

  delete(projectId: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${projectId}`);
  }

  // ================= NHÂN SỰ & PHỤ CẤP =================

  listMembers(projectId: number, activeOnly?: boolean): Observable<ProjectMemberResponse[]> {
    let params = new HttpParams();
    if (activeOnly !== undefined) {
      params = params.set('activeOnly', String(activeOnly));
    }
    return this.http
      .get<ProjectMemberResponse[] | SpringPage<ProjectMemberResponse>>(
        `${this.baseUrl}/${projectId}/members`,
        { params }
      )
      .pipe(map((res) => (Array.isArray(res) ? res : res?.content ?? [])));
  }

  addMember(projectId: number, body: ProjectMemberRequest): Observable<ProjectMemberResponse> {
    return this.http.post<ProjectMemberResponse>(`${this.baseUrl}/${projectId}/members`, body);
  }

  updateMember(
    projectId: number,
    memberId: number,
    body: Partial<ProjectMemberRequest>
  ): Observable<ProjectMemberResponse> {
    return this.http.put<ProjectMemberResponse>(
      `${this.baseUrl}/${projectId}/members/${memberId}`,
      body
    );
  }

  endMemberParticipation(
    projectId: number,
    memberId: number,
    body: ProjectMemberEndRequest
  ): Observable<ProjectMemberResponse> {
    return this.http.patch<ProjectMemberResponse>(
      `${this.baseUrl}/${projectId}/members/${memberId}/leave`,
      body
    );
  }

  // ================= CÔNG VIỆC & SẢN PHẨM BÀN GIAO (TASKS) =================

  listTasks(
    projectId: number,
    filters?: { status?: ProjectTaskStatus | ''; priority?: ProjectPriority | ''; assigneeId?: number | null }
  ): Observable<ProjectTaskResponse[]> {
    let params = new HttpParams();
    if (filters?.status) params = params.set('status', filters.status);
    if (filters?.priority) params = params.set('priority', filters.priority);
    if (filters?.assigneeId) params = params.set('assigneeId', String(filters.assigneeId));
    return this.http.get<ProjectTaskResponse[]>(`${this.baseUrl}/${projectId}/tasks`, { params });
  }

  createTask(projectId: number, body: ProjectTaskRequest): Observable<ProjectTaskResponse> {
    return this.http.post<ProjectTaskResponse>(`${this.baseUrl}/${projectId}/tasks`, body);
  }

  updateTask(
    projectId: number,
    taskId: number,
    body: ProjectTaskRequest
  ): Observable<ProjectTaskResponse> {
    return this.http.put<ProjectTaskResponse>(`${this.baseUrl}/${projectId}/tasks/${taskId}`, body);
  }

  updateTaskStatus(
    projectId: number,
    taskId: number,
    body: ProjectTaskStatusUpdateRequest
  ): Observable<ProjectTaskResponse> {
    return this.http.patch<ProjectTaskResponse>(
      `${this.baseUrl}/${projectId}/tasks/${taskId}/status`,
      body
    );
  }

  deleteTask(projectId: number, taskId: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${projectId}/tasks/${taskId}`);
  }

  // ================= BÁO CÁO TIẾN ĐỘ (REPORTS) =================

  listReports(projectId: number): Observable<ProjectProgressReportResponse[]> {
    return this.http.get<ProjectProgressReportResponse[]>(`${this.baseUrl}/${projectId}/reports`);
  }

  createReport(
    projectId: number,
    body: ProjectProgressReportRequest
  ): Observable<ProjectProgressReportResponse> {
    return this.http.post<ProjectProgressReportResponse>(`${this.baseUrl}/${projectId}/reports`, body);
  }

  // ================= RỦI RO / VẤN ĐỀ PHÁT SINH (ISSUES) =================

  listIssues(
    projectId: number,
    filters?: {
      status?: ProjectIssueStatus | '';
      severity?: ProjectIssueSeverity | '';
      issueType?: ProjectIssueType | '';
    }
  ): Observable<ProjectIssueResponse[]> {
    let params = new HttpParams();
    if (filters?.status) params = params.set('status', filters.status);
    if (filters?.severity) params = params.set('severity', filters.severity);
    if (filters?.issueType) params = params.set('issueType', filters.issueType);
    return this.http.get<ProjectIssueResponse[]>(`${this.baseUrl}/${projectId}/issues`, { params });
  }

  createIssue(projectId: number, body: ProjectIssueRequest): Observable<ProjectIssueResponse> {
    return this.http.post<ProjectIssueResponse>(`${this.baseUrl}/${projectId}/issues`, body);
  }

  updateIssue(
    projectId: number,
    issueId: number,
    body: ProjectIssueRequest
  ): Observable<ProjectIssueResponse> {
    return this.http.put<ProjectIssueResponse>(`${this.baseUrl}/${projectId}/issues/${issueId}`, body);
  }

  resolveIssue(
    projectId: number,
    issueId: number,
    body: ProjectIssueResolveRequest
  ): Observable<ProjectIssueResponse> {
    return this.http.patch<ProjectIssueResponse>(
      `${this.baseUrl}/${projectId}/issues/${issueId}/resolve`,
      body
    );
  }

  deleteIssue(projectId: number, issueId: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${projectId}/issues/${issueId}`);
  }

  // ================= NGÂN SÁCH & CHI PHÍ PHÁT SINH (EXPENSES) =================

  getExpenseSummary(
    projectId: number,
    status?: ProjectExpenseStatus | ''
  ): Observable<ProjectExpenseSummaryResponse> {
    let params = new HttpParams();
    if (status) params = params.set('status', status);
    return this.http.get<ProjectExpenseSummaryResponse>(`${this.baseUrl}/${projectId}/expenses`, {
      params,
    });
  }

  createExpense(projectId: number, body: ProjectExpenseRequest): Observable<ProjectExpenseResponse> {
    return this.http.post<ProjectExpenseResponse>(`${this.baseUrl}/${projectId}/expenses`, body);
  }

  updateExpense(
    projectId: number,
    expenseId: number,
    body: ProjectExpenseRequest
  ): Observable<ProjectExpenseResponse> {
    return this.http.put<ProjectExpenseResponse>(
      `${this.baseUrl}/${projectId}/expenses/${expenseId}`,
      body
    );
  }

  approveExpense(
    projectId: number,
    expenseId: number,
    body?: ProjectExpenseDecisionRequest
  ): Observable<ProjectExpenseResponse> {
    return this.http.patch<ProjectExpenseResponse>(
      `${this.baseUrl}/${projectId}/expenses/${expenseId}/approve`,
      body ?? {}
    );
  }

  rejectExpense(
    projectId: number,
    expenseId: number,
    body: ProjectExpenseDecisionRequest
  ): Observable<ProjectExpenseResponse> {
    return this.http.patch<ProjectExpenseResponse>(
      `${this.baseUrl}/${projectId}/expenses/${expenseId}/reject`,
      body
    );
  }

  deleteExpense(projectId: number, expenseId: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${projectId}/expenses/${expenseId}`);
  }
}
