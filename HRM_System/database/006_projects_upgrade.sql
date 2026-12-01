USE [hrm_center_full];
GO
SET XACT_ABORT ON;
GO

BEGIN TRY
    BEGIN TRANSACTION;

    IF DB_NAME() IN (N'master', N'model', N'msdb', N'tempdb')
        THROW 55210, N'Vui lòng chọn đúng database HRM trước khi chạy migration 006_projects_upgrade.sql.', 1;

    IF OBJECT_ID(N'dbo.projects', N'U') IS NULL
        THROW 55211, N'Thiếu bảng dbo.projects. Vui lòng chạy 005_projects_module.sql trước.', 1;

    /* 1. Bổ sung cột quản lý vận hành cho dbo.projects */
    IF COL_LENGTH(N'dbo.projects', N'budget_amount') IS NULL
    BEGIN
        ALTER TABLE dbo.projects
            ADD budget_amount DECIMAL(19, 4) NOT NULL
                CONSTRAINT DF_projects_budget_amount DEFAULT (0);
    END;

    IF COL_LENGTH(N'dbo.projects', N'progress_percent') IS NULL
    BEGIN
        ALTER TABLE dbo.projects
            ADD progress_percent INT NOT NULL
                CONSTRAINT DF_projects_progress_percent DEFAULT (0);
    END;

    IF COL_LENGTH(N'dbo.projects', N'priority') IS NULL
    BEGIN
        ALTER TABLE dbo.projects
            ADD priority VARCHAR(20) NOT NULL
                CONSTRAINT DF_projects_priority DEFAULT ('TRUNG_BINH');
    END;

    /* Dùng EXEC để SQL Server biên dịch ràng buộc sau khi 3 cột trên đã được tạo */
    IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = N'CK_projects_budget_amount')
    BEGIN
        EXEC(N'ALTER TABLE dbo.projects ADD CONSTRAINT CK_projects_budget_amount CHECK (budget_amount >= 0);');
    END;

    IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = N'CK_projects_progress_percent')
    BEGIN
        EXEC(N'ALTER TABLE dbo.projects ADD CONSTRAINT CK_projects_progress_percent CHECK (progress_percent BETWEEN 0 AND 100);');
    END;

    IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = N'CK_projects_priority')
    BEGIN
        EXEC(N'ALTER TABLE dbo.projects ADD CONSTRAINT CK_projects_priority CHECK (priority IN (''THAP'', ''TRUNG_BINH'', ''CAO'', ''KHAN_CAP''));');
    END;

    /* 2. Bảng dbo.project_tasks (Quản lý đầu việc dự án) */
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

        CREATE INDEX IX_project_tasks_project_status
            ON dbo.project_tasks (project_id, status, due_date);

        CREATE INDEX IX_project_tasks_assignee_status
            ON dbo.project_tasks (assignee_id, status, due_date);
    END;

    /* 3. Bảng dbo.project_progress_reports (Báo cáo tiến độ định kỳ) */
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

        CREATE INDEX IX_project_reports_project_date
            ON dbo.project_progress_reports (project_id, report_date DESC, report_id DESC);
    END;

    /* 4. Bảng dbo.project_issues (Quản lý rủi ro & vấn đề phát sinh) */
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

        CREATE INDEX IX_project_issues_project_status
            ON dbo.project_issues (project_id, status, severity);
    END;

    /* 5. Bảng dbo.project_expenses (Quản lý chi phí phát sinh & duyệt chi) */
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

        CREATE INDEX IX_project_expenses_project_status
            ON dbo.project_expenses (project_id, status, expense_date DESC);
    END;

    COMMIT TRANSACTION;
    PRINT N'Nâng cấp module Dự án (006_projects_upgrade.sql) thành công!';
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
GO