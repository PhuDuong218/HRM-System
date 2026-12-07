package com.hrm.config;

import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Đảm bảo 2 bảng dbo.projects, dbo.project_members và mã lương PHU_CAP_DU_AN
 * sẵn sàng trên SQL Server nếu script 005_projects_module.sql chưa được chạy thủ công.
 * Không xóa dữ liệu cũ và tự bỏ qua trên H2/test.
 */
/**
 * Thành phần tự động kiểm tra và khởi tạo cấu trúc bảng cho phân hệ Quản lý dự án trên SQL Server khi khởi động.
 * Dùng @Component và @ConditionalOnProperty bật mặc định (matchIfMissing = true) để đảm bảo schema dự án luôn sẵn sàng.
 */
@Component
@ConditionalOnProperty(name = "app.projects.initialize-schema", havingValue = "true", matchIfMissing = true)
public class ProjectSchemaInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(ProjectSchemaInitializer.class);
    private final DataSource dataSource;
    private final JdbcTemplate jdbc;

    /**
     * Chức năng: Khởi tạo ProjectSchemaInitializer với DataSource và JdbcTemplate được inject.
     */
    public ProjectSchemaInitializer(DataSource dataSource, JdbcTemplate jdbc) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
    }

    /**
     * Chức năng: Chạy script SQL kiểm tra và bổ sung các bảng dự án, công việc, báo cáo tiến độ, vấn đề, chi phí và mã phụ cấp dự án.
     * Đầu vào / Annotation: @Override từ ApplicationRunner; nhận ApplicationArguments khi ứng dụng khởi chạy.
     * Xử lý & Kết quả: Bỏ qua nếu không phải SQL Server; nếu là SQL Server thì khóa đồng bộ và tạo bảng nếu chưa tồn tại.
     */
    @Override
    public void run(ApplicationArguments args) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            // Chỉ thực thi DDL tự động trên SQL Server, tránh lỗi cú pháp T-SQL trên H2 khi chạy test
            if (!connection.getMetaData().getDatabaseProductName().equalsIgnoreCase("Microsoft SQL Server")) {
                return;
            }
        }
        try {
            // Khóa transaction bằng sp_getapplock và tạo bổ sung các bảng phân hệ dự án + mã PHU_CAP_DU_AN nếu thiếu
            jdbc.execute("""
                SET XACT_ABORT ON;
                IF DB_NAME() IN (N'master', N'model', N'msdb', N'tempdb') RETURN;
                IF OBJECT_ID(N'dbo.employees', N'U') IS NULL OR OBJECT_ID(N'dbo.accounts', N'U') IS NULL RETURN;
                BEGIN TRY
                    BEGIN TRANSACTION;
                    DECLARE @lock_result int;
                    EXEC @lock_result = sp_getapplock @Resource = N'hrm_projects_schema',
                        @LockMode = 'Exclusive', @LockOwner = 'Transaction', @LockTimeout = 10000;
                    IF @lock_result >= 0
                    BEGIN
                        IF OBJECT_ID(N'dbo.projects', N'U') IS NULL
                        BEGIN
                            CREATE TABLE dbo.projects (
                                project_id    BIGINT IDENTITY(1,1) NOT NULL,
                                project_code  VARCHAR(50)          NOT NULL,
                                project_name  NVARCHAR(200)        NOT NULL,
                                description   NVARCHAR(1000)       NULL,
                                start_date    DATE                 NOT NULL,
                                end_date      DATE                 NULL,
                                status        VARCHAR(30)          NOT NULL CONSTRAINT DF_projects_status DEFAULT ('CHUAN_BI'),
                                created_by    BIGINT               NULL,
                                created_at    DATETIME2(3)         NOT NULL CONSTRAINT DF_projects_created_at DEFAULT (SYSUTCDATETIME()),
                                updated_at    DATETIME2(3)         NULL,
                                CONSTRAINT PK_projects PRIMARY KEY CLUSTERED (project_id),
                                CONSTRAINT UQ_projects_code UNIQUE (project_code),
                                CONSTRAINT FK_projects_created_by FOREIGN KEY (created_by) REFERENCES dbo.accounts(account_id),
                                CONSTRAINT CK_projects_status CHECK (status IN ('CHUAN_BI', 'DANG_THUC_HIEN', 'HOAN_THANH')),
                                CONSTRAINT CK_projects_dates CHECK (end_date IS NULL OR end_date >= start_date),
                                CONSTRAINT CK_projects_code_name CHECK (
                                    LEN(LTRIM(RTRIM(project_code))) > 0 AND LEN(LTRIM(RTRIM(project_name))) > 0
                                )
                            );
                            CREATE INDEX IX_projects_status_start ON dbo.projects (status, start_date DESC);
                        END;

                        IF OBJECT_ID(N'dbo.project_members', N'U') IS NULL
                        BEGIN
                            CREATE TABLE dbo.project_members (
                                project_member_id BIGINT IDENTITY(1,1) NOT NULL,
                                project_id        BIGINT               NOT NULL,
                                employee_id       BIGINT               NOT NULL,
                                project_role      VARCHAR(30)          NOT NULL CONSTRAINT DF_project_members_role DEFAULT ('THANH_VIEN'),
                                joined_date       DATE                 NOT NULL,
                                left_date         DATE                 NULL,
                                project_allowance DECIMAL(19, 4)       NOT NULL CONSTRAINT DF_project_members_allowance DEFAULT (0),
                                note              NVARCHAR(500)        NULL,
                                CONSTRAINT PK_project_members PRIMARY KEY CLUSTERED (project_member_id),
                                CONSTRAINT FK_project_members_project FOREIGN KEY (project_id) REFERENCES dbo.projects(project_id),
                                CONSTRAINT FK_project_members_employee FOREIGN KEY (employee_id) REFERENCES dbo.employees(employee_id),
                                CONSTRAINT CK_project_members_role CHECK (project_role IN ('TRUONG_DU_AN', 'THANH_VIEN')),
                                CONSTRAINT CK_project_members_dates CHECK (left_date IS NULL OR left_date >= joined_date),
                                CONSTRAINT CK_project_members_allowance CHECK (project_allowance >= 0)
                            );
                            CREATE UNIQUE INDEX UX_project_members_active_unique
                                ON dbo.project_members (project_id, employee_id)
                                WHERE left_date IS NULL;
                            CREATE INDEX IX_project_members_project
                                ON dbo.project_members (project_id, left_date, project_role);
                            CREATE INDEX IX_project_members_employee_dates
                                ON dbo.project_members (employee_id, joined_date, left_date)
                                INCLUDE (project_id, project_allowance, project_role);
                        END;

                        IF OBJECT_ID(N'dbo.salary_components', N'U') IS NOT NULL
                           AND NOT EXISTS (SELECT 1 FROM dbo.salary_components WHERE component_code = 'PHU_CAP_DU_AN')
                        BEGIN
                            INSERT INTO dbo.salary_components (component_code, component_name, direction, is_active, created_at)
                            VALUES ('PHU_CAP_DU_AN', N'Phụ cấp dự án', 'ADD', 1, SYSUTCDATETIME());
                        END;

                        /* Migration 006: Bổ sung cột vận hành cho dbo.projects & 4 bảng vận hành dự án */
                        IF COL_LENGTH(N'dbo.projects', N'budget_amount') IS NULL
                            ALTER TABLE dbo.projects ADD budget_amount DECIMAL(19, 4) NOT NULL CONSTRAINT DF_projects_budget_amount DEFAULT (0);
                        IF COL_LENGTH(N'dbo.projects', N'progress_percent') IS NULL
                            ALTER TABLE dbo.projects ADD progress_percent INT NOT NULL CONSTRAINT DF_projects_progress_percent DEFAULT (0);
                        IF COL_LENGTH(N'dbo.projects', N'priority') IS NULL
                            ALTER TABLE dbo.projects ADD priority VARCHAR(20) NOT NULL CONSTRAINT DF_projects_priority DEFAULT ('TRUNG_BINH');
                        IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = N'CK_projects_budget_amount')
                            ALTER TABLE dbo.projects ADD CONSTRAINT CK_projects_budget_amount CHECK (budget_amount >= 0);
                        IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = N'CK_projects_progress_percent')
                            ALTER TABLE dbo.projects ADD CONSTRAINT CK_projects_progress_percent CHECK (progress_percent BETWEEN 0 AND 100);
                        IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = N'CK_projects_priority')
                            ALTER TABLE dbo.projects ADD CONSTRAINT CK_projects_priority CHECK (priority IN ('THAP', 'TRUNG_BINH', 'CAO', 'KHAN_CAP'));

                        IF OBJECT_ID(N'dbo.project_tasks', N'U') IS NULL
                        BEGIN
                            CREATE TABLE dbo.project_tasks (
                                task_id         BIGINT IDENTITY(1,1) NOT NULL,
                                project_id      BIGINT               NOT NULL,
                                assignee_id     BIGINT               NULL,
                                title           NVARCHAR(250)        NOT NULL,
                                description     NVARCHAR(2000)       NULL,
                                priority        VARCHAR(20)          NOT NULL CONSTRAINT DF_project_tasks_priority DEFAULT ('TRUNG_BINH'),
                                status          VARCHAR(20)          NOT NULL CONSTRAINT DF_project_tasks_status DEFAULT ('CAN_LAM'),
                                due_date        DATE                 NULL,
                                completed_at    DATETIME2(3)         NULL,
                                deliverable_url NVARCHAR(500)        NULL,
                                created_by      BIGINT               NULL,
                                created_at      DATETIME2(3)         NOT NULL CONSTRAINT DF_project_tasks_created_at DEFAULT (SYSUTCDATETIME()),
                                CONSTRAINT PK_project_tasks PRIMARY KEY CLUSTERED (task_id),
                                CONSTRAINT FK_project_tasks_project FOREIGN KEY (project_id) REFERENCES dbo.projects(project_id),
                                CONSTRAINT FK_project_tasks_assignee FOREIGN KEY (assignee_id) REFERENCES dbo.employees(employee_id),
                                CONSTRAINT FK_project_tasks_created_by FOREIGN KEY (created_by) REFERENCES dbo.accounts(account_id),
                                CONSTRAINT CK_project_tasks_priority CHECK (priority IN ('THAP', 'TRUNG_BINH', 'CAO', 'KHAN_CAP')),
                                CONSTRAINT CK_project_tasks_status CHECK (status IN ('CAN_LAM', 'DANG_LAM', 'CHO_DUYET', 'HOAN_THANH')),
                                CONSTRAINT CK_project_tasks_title CHECK (LEN(LTRIM(RTRIM(title))) > 0)
                            );
                            CREATE INDEX IX_project_tasks_project_status ON dbo.project_tasks (project_id, status, due_date);
                            CREATE INDEX IX_project_tasks_assignee_status ON dbo.project_tasks (assignee_id, status, due_date);
                        END;

                        IF OBJECT_ID(N'dbo.project_progress_reports', N'U') IS NULL
                        BEGIN
                            CREATE TABLE dbo.project_progress_reports (
                                report_id        BIGINT IDENTITY(1,1) NOT NULL,
                                project_id       BIGINT               NOT NULL,
                                reporter_id      BIGINT               NOT NULL,
                                report_date      DATE                 NOT NULL,
                                progress_percent INT                  NOT NULL CONSTRAINT DF_project_reports_progress DEFAULT (0),
                                work_done        NVARCHAR(2000)       NOT NULL,
                                next_plan        NVARCHAR(2000)       NULL,
                                blockers         NVARCHAR(1000)       NULL,
                                created_at       DATETIME2(3)         NOT NULL CONSTRAINT DF_project_reports_created_at DEFAULT (SYSUTCDATETIME()),
                                CONSTRAINT PK_project_progress_reports PRIMARY KEY CLUSTERED (report_id),
                                CONSTRAINT FK_project_reports_project FOREIGN KEY (project_id) REFERENCES dbo.projects(project_id),
                                CONSTRAINT FK_project_reports_reporter FOREIGN KEY (reporter_id) REFERENCES dbo.employees(employee_id),
                                CONSTRAINT CK_project_reports_progress CHECK (progress_percent BETWEEN 0 AND 100),
                                CONSTRAINT CK_project_reports_work_done CHECK (LEN(LTRIM(RTRIM(work_done))) > 0)
                            );
                            CREATE INDEX IX_project_reports_project_date ON dbo.project_progress_reports (project_id, report_date DESC, report_id DESC);
                        END;

                        IF OBJECT_ID(N'dbo.project_issues', N'U') IS NULL
                        BEGIN
                            CREATE TABLE dbo.project_issues (
                                issue_id        BIGINT IDENTITY(1,1) NOT NULL,
                                project_id      BIGINT               NOT NULL,
                                reported_by     BIGINT               NOT NULL,
                                assignee_id     BIGINT               NULL,
                                title           NVARCHAR(250)        NOT NULL,
                                description     NVARCHAR(2000)       NULL,
                                issue_type      VARCHAR(20)          NOT NULL CONSTRAINT DF_project_issues_type DEFAULT ('PHAT_SINH'),
                                severity        VARCHAR(20)          NOT NULL CONSTRAINT DF_project_issues_severity DEFAULT ('TRUNG_BINH'),
                                status          VARCHAR(20)          NOT NULL CONSTRAINT DF_project_issues_status DEFAULT ('MO'),
                                resolution_note NVARCHAR(1500)       NULL,
                                created_at      DATETIME2(3)         NOT NULL CONSTRAINT DF_project_issues_created_at DEFAULT (SYSUTCDATETIME()),
                                resolved_at     DATETIME2(3)         NULL,
                                CONSTRAINT PK_project_issues PRIMARY KEY CLUSTERED (issue_id),
                                CONSTRAINT FK_project_issues_project FOREIGN KEY (project_id) REFERENCES dbo.projects(project_id),
                                CONSTRAINT FK_project_issues_reporter FOREIGN KEY (reported_by) REFERENCES dbo.employees(employee_id),
                                CONSTRAINT FK_project_issues_assignee FOREIGN KEY (assignee_id) REFERENCES dbo.employees(employee_id),
                                CONSTRAINT CK_project_issues_type CHECK (issue_type IN ('RUI_RO', 'PHAT_SINH')),
                                CONSTRAINT CK_project_issues_severity CHECK (severity IN ('THAP', 'TRUNG_BINH', 'CAO', 'NGHIEM_TRONG')),
                                CONSTRAINT CK_project_issues_status CHECK (status IN ('MO', 'DANG_XU_LY', 'DA_GIAI_QUYET')),
                                CONSTRAINT CK_project_issues_title CHECK (LEN(LTRIM(RTRIM(title))) > 0)
                            );
                            CREATE INDEX IX_project_issues_project_status ON dbo.project_issues (project_id, status, severity);
                        END;

                        IF OBJECT_ID(N'dbo.project_expenses', N'U') IS NULL
                        BEGIN
                            CREATE TABLE dbo.project_expenses (
                                expense_id   BIGINT IDENTITY(1,1) NOT NULL,
                                project_id   BIGINT               NOT NULL,
                                title        NVARCHAR(250)        NOT NULL,
                                category     NVARCHAR(100)        NULL,
                                amount       DECIMAL(19, 4)       NOT NULL,
                                expense_date DATE                 NOT NULL,
                                status       VARCHAR(20)          NOT NULL CONSTRAINT DF_project_expenses_status DEFAULT ('CHO_DUYET'),
                                note         NVARCHAR(1000)       NULL,
                                created_by   BIGINT               NULL,
                                approved_by  BIGINT               NULL,
                                created_at   DATETIME2(3)         NOT NULL CONSTRAINT DF_project_expenses_created_at DEFAULT (SYSUTCDATETIME()),
                                CONSTRAINT PK_project_expenses PRIMARY KEY CLUSTERED (expense_id),
                                CONSTRAINT FK_project_expenses_project FOREIGN KEY (project_id) REFERENCES dbo.projects(project_id),
                                CONSTRAINT FK_project_expenses_created_by FOREIGN KEY (created_by) REFERENCES dbo.accounts(account_id),
                                CONSTRAINT FK_project_expenses_approved_by FOREIGN KEY (approved_by) REFERENCES dbo.accounts(account_id),
                                CONSTRAINT CK_project_expenses_amount CHECK (amount > 0),
                                CONSTRAINT CK_project_expenses_status CHECK (status IN ('CHO_DUYET', 'DA_DUYET', 'TU_CHOI')),
                                CONSTRAINT CK_project_expenses_title CHECK (LEN(LTRIM(RTRIM(title))) > 0)
                            );
                            CREATE INDEX IX_project_expenses_project_status ON dbo.project_expenses (project_id, status, expense_date DESC);
                        END;
                    END;
                    COMMIT TRANSACTION;
                END TRY
                BEGIN CATCH
                    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
                    THROW;
                END CATCH;
                """);
            log.info("Bảng quản lý dự án (dbo.projects, dbo.project_members) đã sẵn sàng.");
        } catch (Exception ex) {
            log.warn("Không thể tự động kiểm tra/khởi tạo bảng dự án: {}", ex.getMessage());
        }
    }
}
