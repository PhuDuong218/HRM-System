/* ============================================================================
   HRM-Center — Migration 005: Projects & Project Members Module
   - SQL Server 2016+
   - Idempotent: không xóa dữ liệu cũ, an toàn khi chạy lại nhiều lần.
   - Tạo 2 bảng: dbo.projects và dbo.project_members
   - Bổ sung mã thành phần lương PHU_CAP_DU_AN vào dbo.salary_components
   ============================================================================ */
USE [hrm_center_full]; 
GO
SET XACT_ABORT ON;
GO

BEGIN TRY
    BEGIN TRANSACTION;

    IF DB_NAME() IN (N'master', N'model', N'msdb', N'tempdb')
        THROW 55200, N'Vui lòng chọn đúng database HRM trước khi chạy migration 005_projects_module.sql.', 1;

    IF OBJECT_ID(N'dbo.employees', N'U') IS NULL OR OBJECT_ID(N'dbo.accounts', N'U') IS NULL
        THROW 55201, N'Thiếu bảng nền tảng dbo.employees hoặc dbo.accounts.', 1;

    /* 1. Bảng dbo.projects */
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
                LEN(LTRIM(RTRIM(project_code))) > 0
                AND LEN(LTRIM(RTRIM(project_name))) > 0
            )
        );

        CREATE INDEX IX_projects_status_start ON dbo.projects (status, start_date DESC);
    END;

    /* 2. Bảng dbo.project_members */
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

        /* Chống phân công trùng cùng 1 nhân viên đang hoạt động (left_date IS NULL) trong cùng 1 dự án */
        CREATE UNIQUE INDEX UX_project_members_active_unique
            ON dbo.project_members (project_id, employee_id)
            WHERE left_date IS NULL;

        /* Index hỗ trợ truy vấn nhân sự theo dự án và tính lương theo kỳ */
        CREATE INDEX IX_project_members_project
            ON dbo.project_members (project_id, left_date, project_role);

        CREATE INDEX IX_project_members_employee_dates
            ON dbo.project_members (employee_id, joined_date, left_date)
            INCLUDE (project_id, project_allowance, project_role);
    END;

    /* 3. Bổ sung thành phần lương PHU_CAP_DU_AN (ADD) cho PayrollCalculationEngine */
    IF OBJECT_ID(N'dbo.salary_components', N'U') IS NOT NULL
       AND NOT EXISTS (SELECT 1 FROM dbo.salary_components WHERE component_code = 'PHU_CAP_DU_AN')
    BEGIN
        INSERT INTO dbo.salary_components (component_code, component_name, direction, is_active, created_at)
        VALUES ('PHU_CAP_DU_AN', N'Phụ cấp dự án', 'ADD', 1, SYSUTCDATETIME());
    END;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
GO
