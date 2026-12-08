/* ============================================================================
   HRM-Center — Seed dữ liệu mẫu: Dự án & Khen thưởng / Kỷ luật / Bồi thường
   File: HRM_System/database/seed_bonus_and_projects.sql
   - SQL Server 2016+
   - Idempotent: an toàn khi chạy lại nhiều lần, KHÔNG dùng DELETE, KHÔNG xóa dữ liệu cũ.
   - Không hardcode ID (employee_id, account_id, project_id); tự truy vấn động từ DB hiện tại.
   - Tuân thủ tuyệt đối toàn bộ ràng buộc CHECK:
       + dbo.projects (CK_projects_status, CK_projects_dates, UQ_projects_code)
       + dbo.project_members (CK_project_members_role, CK_project_members_dates,
         CK_project_members_allowance, UX_project_members_active_unique)
       + dbo.employee_decisions (CK_decisions_type, CK_decisions_approval,
         CK_decisions_payroll, CK_decisions_business_011, CK_decisions_content)
   ============================================================================ */
USE [hrm_center_full];
GO
SET NOCOUNT ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
SET XACT_ABORT ON;
GO

BEGIN TRY
    BEGIN TRANSACTION;

    /* ========================================================================
       0. KIỂM TRA DATABASE & CÁC BẢNG NỀN TẢNG
       ======================================================================== */
    IF DB_NAME() IN (N'master', N'model', N'msdb', N'tempdb')
        THROW 55300, N'Vui lòng chọn đúng database HRM (VD: USE hrm_center_full;) trước khi chạy seed_bonus_and_projects.sql.', 1;

    IF OBJECT_ID(N'dbo.employees', N'U') IS NULL
       OR OBJECT_ID(N'dbo.accounts', N'U') IS NULL
       OR OBJECT_ID(N'dbo.roles', N'U') IS NULL
       OR OBJECT_ID(N'dbo.employee_decisions', N'U') IS NULL
       OR OBJECT_ID(N'dbo.salary_components', N'U') IS NULL
        THROW 55301, N'Thiếu bảng nền tảng HRM (employees/accounts/roles/employee_decisions/salary_components).', 1;

    IF OBJECT_ID(N'dbo.projects', N'U') IS NULL OR OBJECT_ID(N'dbo.project_members', N'U') IS NULL
        THROW 55302, N'Thiếu bảng dbo.projects hoặc dbo.project_members. Vui lòng chạy 005_projects_module.sql trước.', 1;

    /* ========================================================================
       1. ĐẢM BẢO DANH MỤC THÀNH PHẦN LƯƠNG (PHU_CAP_DU_AN, THUONG, KHAU_TRU)
       ======================================================================== */
    IF NOT EXISTS (SELECT 1 FROM dbo.salary_components WHERE component_code = 'PHU_CAP_DU_AN')
        INSERT INTO dbo.salary_components (component_code, component_name, direction, is_active, created_at)
        VALUES ('PHU_CAP_DU_AN', N'Phụ cấp dự án', 'ADD', 1, SYSUTCDATETIME());

    IF NOT EXISTS (SELECT 1 FROM dbo.salary_components WHERE component_code = 'THUONG')
        INSERT INTO dbo.salary_components (component_code, component_name, direction, is_active, created_at)
        VALUES ('THUONG', N'Tiền thưởng', 'ADD', 1, SYSUTCDATETIME());

    IF NOT EXISTS (SELECT 1 FROM dbo.salary_components WHERE component_code = 'KHAU_TRU')
        INSERT INTO dbo.salary_components (component_code, component_name, direction, is_active, created_at)
        VALUES ('KHAU_TRU', N'Khấu trừ / Phạt', 'DEDUCT', 1, SYSUTCDATETIME());

    /* ========================================================================
       2. TRUY VẤN ĐỘNG TÀI KHOẢN ADMIN/HR, NHÂN VIÊN ĐANG LÀM & KỲ LƯƠNG
       ======================================================================== */
    DECLARE @adminAccId BIGINT = (
        SELECT TOP 1 a.account_id
        FROM dbo.accounts a
        JOIN dbo.roles r ON r.role_id = a.role_id
        WHERE r.role_code = 'ADMIN' AND a.is_active = 1
        ORDER BY a.account_id ASC
    );
    IF @adminAccId IS NULL
        SET @adminAccId = (SELECT TOP 1 account_id FROM dbo.accounts ORDER BY is_active DESC, account_id ASC);

    DECLARE @hrAccId BIGINT = (
        SELECT TOP 1 a.account_id
        FROM dbo.accounts a
        JOIN dbo.roles r ON r.role_id = a.role_id
        WHERE r.role_code = 'HR' AND a.is_active = 1
        ORDER BY a.account_id ASC
    );
    IF @hrAccId IS NULL
        SET @hrAccId = @adminAccId;

    IF @adminAccId IS NULL
        THROW 55303, N'Không tìm thấy tài khoản nào trong dbo.accounts để gán created_by / issued_by / approved_by.', 1;

    /* Danh sách nhân viên DANG_LAM (ưu tiên nhân viên có tài khoản EMPLOYEE đang active
       để đăng nhập Mobile thấy ngay Dự án & Khen thưởng; loại trừ ADMIN nếu còn đủ nhân viên) */
    DECLARE @staff TABLE (
        seq           INT PRIMARY KEY,
        employee_id   BIGINT NOT NULL,
        employee_code VARCHAR(50) NOT NULL,
        full_name     NVARCHAR(200) NOT NULL
    );

    INSERT INTO @staff (seq, employee_id, employee_code, full_name)
    SELECT ROW_NUMBER() OVER (
               ORDER BY
                   CASE WHEN acc.role_code = 'EMPLOYEE' AND acc.is_active = 1 THEN 0
                        WHEN acc.role_code = 'HR'       AND acc.is_active = 1 THEN 1
                        ELSE 2 END,
                   e.employee_id ASC
           ) AS seq,
           e.employee_id,
           e.employee_code,
           e.full_name
    FROM dbo.employees e
    OUTER APPLY (
        SELECT TOP 1 r.role_code, a.is_active
        FROM dbo.accounts a
        JOIN dbo.roles r ON r.role_id = a.role_id
        WHERE a.employee_id = e.employee_id
        ORDER BY a.is_active DESC, a.account_id ASC
    ) acc
    WHERE e.employment_status = 'DANG_LAM'
      AND COALESCE(acc.role_code, 'EMPLOYEE') <> 'ADMIN';

    /* Fallback nếu DB chỉ toàn tài khoản ADMIN */
    IF NOT EXISTS (SELECT 1 FROM @staff)
    BEGIN
        INSERT INTO @staff (seq, employee_id, employee_code, full_name)
        SELECT ROW_NUMBER() OVER (ORDER BY e.employee_id ASC), e.employee_id, e.employee_code, e.full_name
        FROM dbo.employees e
        WHERE e.employment_status = 'DANG_LAM';
    END;

    DECLARE @staffCount INT = (SELECT COUNT(*) FROM @staff);
    IF @staffCount = 0
        THROW 55304, N'Không có nhân viên nào ở trạng thái DANG_LAM trong dbo.employees.', 1;

    /* Chọn tối đa 10 nhân viên động (tự xoay vòng an toàn nếu DB ít nhân sự) */
    DECLARE @e1 BIGINT = (SELECT employee_id FROM @staff WHERE seq = ((0 % @staffCount) + 1));
    DECLARE @e2 BIGINT = (SELECT employee_id FROM @staff WHERE seq = ((1 % @staffCount) + 1));
    DECLARE @e3 BIGINT = (SELECT employee_id FROM @staff WHERE seq = ((2 % @staffCount) + 1));
    DECLARE @e4 BIGINT = (SELECT employee_id FROM @staff WHERE seq = ((3 % @staffCount) + 1));
    DECLARE @e5 BIGINT = (SELECT employee_id FROM @staff WHERE seq = ((4 % @staffCount) + 1));
    DECLARE @e6 BIGINT = (SELECT employee_id FROM @staff WHERE seq = ((5 % @staffCount) + 1));
    DECLARE @e7 BIGINT = (SELECT employee_id FROM @staff WHERE seq = ((6 % @staffCount) + 1));
    DECLARE @e8 BIGINT = (SELECT employee_id FROM @staff WHERE seq = ((7 % @staffCount) + 1));
    DECLARE @e9 BIGINT = (SELECT employee_id FROM @staff WHERE seq = ((8 % @staffCount) + 1));
    DECLARE @e10 BIGINT = (SELECT employee_id FROM @staff WHERE seq = ((9 % @staffCount) + 1));

    /* Truy vấn 2 kỳ lương gần nhất trong dbo.payroll_periods để quyết định nổ thẳng vào kỳ tính lương */
    DECLARE @today DATE = CONVERT(DATE, SYSDATETIMEOFFSET() AT TIME ZONE 'SE Asia Standard Time');
    DECLARE @p1Start DATE, @p1End DATE, @p1Code VARCHAR(50);
    DECLARE @p2Start DATE, @p2End DATE, @p2Code VARCHAR(50);

    IF OBJECT_ID(N'dbo.payroll_periods', N'U') IS NOT NULL
    BEGIN
        ;WITH ranked_periods AS (
            SELECT period_code, period_start, period_end,
                   ROW_NUMBER() OVER (ORDER BY period_end DESC, period_id DESC) AS rn
            FROM dbo.payroll_periods
        )
        SELECT @p1Code = period_code, @p1Start = period_start, @p1End = period_end
        FROM ranked_periods WHERE rn = 1;

        ;WITH ranked_periods AS (
            SELECT period_code, period_start, period_end,
                   ROW_NUMBER() OVER (ORDER BY period_end DESC, period_id DESC) AS rn
            FROM dbo.payroll_periods
        )
        SELECT @p2Code = period_code, @p2Start = period_start, @p2End = period_end
        FROM ranked_periods WHERE rn = 2;
    END;

    IF @p1Start IS NULL
    BEGIN
        SET @p1Start = DATEFROMPARTS(YEAR(@today), MONTH(@today), 1);
        SET @p1End   = EOMONTH(@p1Start);
        SET @p1Code  = CONVERT(VARCHAR(7), @p1Start, 126);
    END;
    IF @p2Start IS NULL
    BEGIN
        SET @p2Start = DATEADD(MONTH, -1, @p1Start);
        SET @p2End   = EOMONTH(@p2Start);
        SET @p2Code  = CONVERT(VARCHAR(7), @p2Start, 126);
    END;

    /* Các mốc ngày apply_date đảm bảo nằm gọn trong [period_start, period_end] */
    DECLARE @p1Day05 DATE = CASE WHEN DATEADD(DAY, 4,  @p1Start) <= @p1End THEN DATEADD(DAY, 4,  @p1Start) ELSE @p1End END;
    DECLARE @p1Day10 DATE = CASE WHEN DATEADD(DAY, 9,  @p1Start) <= @p1End THEN DATEADD(DAY, 9,  @p1Start) ELSE @p1End END;
    DECLARE @p1Day15 DATE = CASE WHEN DATEADD(DAY, 14, @p1Start) <= @p1End THEN DATEADD(DAY, 14, @p1Start) ELSE @p1End END;
    DECLARE @p1Day20 DATE = CASE WHEN DATEADD(DAY, 19, @p1Start) <= @p1End THEN DATEADD(DAY, 19, @p1Start) ELSE @p1End END;
    DECLARE @p2Day15 DATE = CASE WHEN DATEADD(DAY, 14, @p2Start) <= @p2End THEN DATEADD(DAY, 14, @p2Start) ELSE @p2End END;
    DECLARE @nowUtc  DATETIME2(3) = SYSUTCDATETIME();

    /* ========================================================================
       3. SEED DỮ LIỆU DỰ ÁN (dbo.projects) — 5 DỰ ÁN TRUNG TÂM GIÁO DỤC
       ======================================================================== */
    DECLARE @seedProjects TABLE (
        project_code     VARCHAR(50)    NOT NULL,
        project_name     NVARCHAR(200)  NOT NULL,
        description      NVARCHAR(1000) NULL,
        start_date       DATE           NOT NULL,
        end_date         DATE           NULL,
        status           VARCHAR(30)    NOT NULL,
        budget_amount    DECIMAL(19, 4) NOT NULL,
        progress_percent INT            NOT NULL,
        priority         VARCHAR(20)    NOT NULL
    );

    INSERT INTO @seedProjects
        (project_code, project_name, description, start_date, end_date, status, budget_amount, progress_percent, priority)
    VALUES
        ('DA-TSH-2026',
         N'Chiến dịch Tuyển sinh Hè 2026',
         N'Triển khai truyền thông đa kênh, tổ chức hội thảo phụ huynh và tư vấn ghi danh các khóa học hè tại toàn bộ cơ sở.',
         DATEADD(MONTH, -2, @p1Start),
         DATEADD(MONTH, 3, @p1End),
         'DANG_THUC_HIEN', 45000000, 65, 'KHAN_CAP'),

        ('DA-SHBG-2026',
         N'Số hóa bài giảng & Kho học liệu LMS',
         N'Chuẩn hóa giáo trình điện tử, quay dựng video bài giảng tương tác và tích hợp ngân hàng đề thi trực tuyến.',
         DATEADD(MONTH, -3, @p1Start),
         DATEADD(MONTH, 4, @p1End),
         'DANG_THUC_HIEN', 60000000, 50, 'CAO'),

        ('DA-THTA-2026',
         N'Trại hè Tiếng Anh Thực tế 2026',
         N'Xây dựng chương trình ngoại khóa 100% giao tiếp tiếng Anh, khảo sát địa điểm và chuẩn bị đội ngũ trợ giảng.',
         DATEADD(DAY, 15, @p1End),
         DATEADD(MONTH, 5, @p1End),
         'CHUAN_BI', 35000000, 15, 'TRUNG_BINH'),

        ('DA-NCHT-2026',
         N'Nâng cấp Hệ thống Quản lý Đào tạo',
         N'Tích hợp cổng thông tin phụ huynh, điểm danh điện tử QR và tự động báo cáo kết quả học tập định kỳ.',
         DATEADD(MONTH, -1, @p1Start),
         DATEADD(MONTH, 2, @p1End),
         'DANG_THUC_HIEN', 50000000, 40, 'CAO'),

        ('DA-KHCL-2025',
         N'Chuẩn hóa Quy trình Kiểm định Chất lượng',
         N'Rà soát bộ tiêu chuẩn đánh giá giảng viên, khảo sát mức độ hài lòng học viên và hoàn thiện hồ sơ kiểm định.',
         DATEADD(MONTH, -8, @p2Start),
         DATEADD(DAY, -5, @p2Start),
         'HOAN_THANH', 25000000, 100, 'TRUNG_BINH');

    INSERT INTO dbo.projects
        (project_code, project_name, description, start_date, end_date, status, created_by, created_at)
    SELECT sp.project_code, sp.project_name, sp.description, sp.start_date, sp.end_date, sp.status, @adminAccId, @nowUtc
    FROM @seedProjects sp
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.projects p WHERE p.project_code = sp.project_code
    );

    /* Nếu DB đã chạy migration 006_projects_upgrade.sql thì đồng bộ thêm ngân sách, ưu tiên & tiến độ */
    IF COL_LENGTH(N'dbo.projects', N'budget_amount') IS NOT NULL
       AND COL_LENGTH(N'dbo.projects', N'priority') IS NOT NULL
       AND COL_LENGTH(N'dbo.projects', N'progress_percent') IS NOT NULL
    BEGIN
        EXEC sys.sp_executesql N'
            UPDATE dbo.projects SET budget_amount = 45000000, priority = ''KHAN_CAP'',   progress_percent = CASE WHEN progress_percent = 0 THEN 65  ELSE progress_percent END WHERE project_code = ''DA-TSH-2026'' AND budget_amount = 0;
            UPDATE dbo.projects SET budget_amount = 60000000, priority = ''CAO'',        progress_percent = CASE WHEN progress_percent = 0 THEN 50  ELSE progress_percent END WHERE project_code = ''DA-SHBG-2026'' AND budget_amount = 0;
            UPDATE dbo.projects SET budget_amount = 35000000, priority = ''TRUNG_BINH'', progress_percent = CASE WHEN progress_percent = 0 THEN 15  ELSE progress_percent END WHERE project_code = ''DA-THTA-2026'' AND budget_amount = 0;
            UPDATE dbo.projects SET budget_amount = 50000000, priority = ''CAO'',        progress_percent = CASE WHEN progress_percent = 0 THEN 40  ELSE progress_percent END WHERE project_code = ''DA-NCHT-2026'' AND budget_amount = 0;
            UPDATE dbo.projects SET budget_amount = 25000000, priority = ''TRUNG_BINH'', progress_percent = 100                                                               WHERE project_code = ''DA-KHCL-2025'' AND budget_amount = 0;
        ';
    END;

    DECLARE @projTSH  BIGINT = (SELECT project_id FROM dbo.projects WHERE project_code = 'DA-TSH-2026');
    DECLARE @projSHBG BIGINT = (SELECT project_id FROM dbo.projects WHERE project_code = 'DA-SHBG-2026');
    DECLARE @projTHTA BIGINT = (SELECT project_id FROM dbo.projects WHERE project_code = 'DA-THTA-2026');
    DECLARE @projNCHT BIGINT = (SELECT project_id FROM dbo.projects WHERE project_code = 'DA-NCHT-2026');
    DECLARE @projKHCL BIGINT = (SELECT project_id FROM dbo.projects WHERE project_code = 'DA-KHCL-2025');

    /* ========================================================================
       4. SEED PHÂN CÔNG NHÂN SỰ DỰ ÁN (dbo.project_members)
       - Đủ các tình huống kiểm thử tính lương PHU_CAP_DU_AN:
         + Đang tham gia (left_date IS NULL) có phụ cấp 500k - 2.5tr => NỔ VÀO LƯƠNG
         + Thành viên hỗ trợ không phụ cấp (project_allowance = 0)  => KHÔNG nổ dòng 0đ
         + Đã rời dự án TRONG kỳ @p1 (left_date >= @p1Start)        => Vẫn được tính kỳ @p1
         + Đã rời dự án TRƯỚC kỳ @p1 (left_date < @p1Start)         => KHÔNG tính kỳ @p1
       ======================================================================== */
    DECLARE @seedMembers TABLE (
        seq               INT IDENTITY(1,1) PRIMARY KEY,
        project_id        BIGINT         NOT NULL,
        employee_id       BIGINT         NOT NULL,
        project_role      VARCHAR(30)    NOT NULL,
        joined_date       DATE           NOT NULL,
        left_date         DATE           NULL,
        project_allowance DECIMAL(19, 4) NOT NULL,
        note              NVARCHAR(500)  NULL
    );

    INSERT INTO @seedMembers (project_id, employee_id, project_role, joined_date, left_date, project_allowance, note)
    VALUES
        /* Dự án 1: Chiến dịch Tuyển sinh Hè 2026 (DANG_THUC_HIEN) */
        (@projTSH,  @e1,  'TRUONG_DU_AN', DATEADD(MONTH, -2, @p1Start), NULL,     2500000, N'Điều phối tổng thể chiến dịch tuyển sinh hè 2026'),
        (@projTSH,  @e2,  'THANH_VIEN',   DATEADD(MONTH, -2, @p1Start), NULL,     1500000, N'Phụ trách tư vấn ghi danh & chăm sóc phụ huynh'),
        (@projTSH,  @e3,  'THANH_VIEN',   DATEADD(MONTH, -1, @p1Start), NULL,     1000000, N'Phụ trách nội dung truyền thông & sự kiện hội thảo'),
        (@projTSH,  @e4,  'THANH_VIEN',   DATEADD(MONTH, -2, @p1Start), @p1Day15,  800000, N'Hỗ trợ giai đoạn mở đầu, đã bàn giao giữa kỳ hiện tại'),
        (@projTSH,  @e5,  'THANH_VIEN',   DATEADD(MONTH, -1, @p1Start), NULL,           0, N'Thành viên kiêm nhiệm hỗ trợ hậu cần (không phụ cấp dự án)'),

        /* Dự án 2: Số hóa bài giảng & Kho học liệu LMS (DANG_THUC_HIEN) */
        (@projSHBG, @e2,  'TRUONG_DU_AN', DATEADD(MONTH, -3, @p1Start), NULL,     2200000, N'Quản lý tiến độ sản xuất & kiểm duyệt bài giảng số'),
        (@projSHBG, @e6,  'THANH_VIEN',   DATEADD(MONTH, -3, @p1Start), NULL,     1800000, N'Biên soạn kịch bản bài giảng và ngân hàng câu hỏi'),
        (@projSHBG, @e7,  'THANH_VIEN',   DATEADD(MONTH, -2, @p1Start), NULL,     1200000, N'Dựng video bài giảng và tải lên hệ thống LMS'),
        (@projSHBG, @e8,  'THANH_VIEN',   DATEADD(MONTH, -3, @p1Start), DATEADD(DAY, -10, @p1Start), 900000, N'Đã kết thúc hỗ trợ trước kỳ lương hiện tại'),

        /* Dự án 3: Trại hè Tiếng Anh Thực tế 2026 (CHUAN_BI) */
        (@projTHTA, @e3,  'TRUONG_DU_AN', @p1Start,                     NULL,     1500000, N'Lập kế hoạch chương trình & ngân sách trại hè'),
        (@projTHTA, @e9,  'THANH_VIEN',   @p1Start,                     NULL,      600000, N'Khảo sát địa điểm và làm việc với đối tác tổ chức'),
        (@projTHTA, @e10, 'THANH_VIEN',   @p1Start,                     NULL,           0, N'Cố vấn chuyên môn (không hưởng phụ cấp riêng)'),

        /* Dự án 4: Nâng cấp Hệ thống Quản lý Đào tạo (DANG_THUC_HIEN) */
        (@projNCHT, @e1,  'THANH_VIEN',   DATEADD(MONTH, -1, @p1Start), NULL,     1000000, N'Kiểm thử nghiệp vụ đào tạo & phản hồi người dùng'),
        (@projNCHT, @e6,  'TRUONG_DU_AN', DATEADD(MONTH, -1, @p1Start), NULL,     2000000, N'Chủ trì phân tích yêu cầu & tích hợp hệ thống'),
        (@projNCHT, @e5,  'THANH_VIEN',   DATEADD(MONTH, -1, @p1Start), NULL,      500000, N'Hỗ trợ đào tạo sử dụng cho giáo viên cơ sở'),

        /* Dự án 5: Chuẩn hóa Quy trình Kiểm định Chất lượng (HOAN_THANH) */
        (@projKHCL, @e7,  'TRUONG_DU_AN', DATEADD(MONTH, -8, @p2Start), DATEADD(DAY, -5, @p2Start), 2000000, N'Đã nghiệm thu & hoàn thành hồ sơ kiểm định'),
        (@projKHCL, @e8,  'THANH_VIEN',   DATEADD(MONTH, -8, @p2Start), DATEADD(DAY, -5, @p2Start), 1000000, N'Đã hoàn tất tổng hợp khảo sát học viên');

    /* Chèn từng dòng kiểm soát chặt chống trùng UX_project_members_active_unique kể cả khi DB ít nhân sự */
    DECLARE @mSeq INT = 1, @mMax INT = (SELECT MAX(seq) FROM @seedMembers);
    WHILE @mSeq <= @mMax
    BEGIN
        DECLARE @mProj BIGINT, @mEmp BIGINT, @mRole VARCHAR(30),
                @mJoin DATE, @mLeft DATE, @mAllow DECIMAL(19, 4), @mNote NVARCHAR(500);

        SELECT @mProj = project_id, @mEmp = employee_id, @mRole = project_role,
               @mJoin = joined_date, @mLeft = left_date, @mAllow = project_allowance, @mNote = note
        FROM @seedMembers WHERE seq = @mSeq;

        IF @mLeft IS NULL
        BEGIN
            IF NOT EXISTS (
                SELECT 1 FROM dbo.project_members
                WHERE project_id = @mProj AND employee_id = @mEmp AND left_date IS NULL
            )
            BEGIN
                INSERT INTO dbo.project_members
                    (project_id, employee_id, project_role, joined_date, left_date, project_allowance, note)
                VALUES
                    (@mProj, @mEmp, @mRole, @mJoin, NULL, @mAllow, @mNote);
            END;
        END
        ELSE
        BEGIN
            IF NOT EXISTS (
                SELECT 1 FROM dbo.project_members
                WHERE project_id = @mProj AND employee_id = @mEmp AND joined_date = @mJoin AND left_date = @mLeft
            )
            BEGIN
                INSERT INTO dbo.project_members
                    (project_id, employee_id, project_role, joined_date, left_date, project_allowance, note)
                VALUES
                    (@mProj, @mEmp, @mRole, @mJoin, @mLeft, @mAllow, @mNote);
            END;
        END;

        SET @mSeq += 1;
    END;

    /* ========================================================================
       5. SEED DỮ LIỆU KHEN THƯỞNG / KỶ LUẬT / BỒI THƯỜNG (dbo.employee_decisions)
       Lưu ý theo ràng buộc nghiệp vụ CK_decisions_business_011 của hệ thống:
         - KHEN_THUONG: payroll_effect = 'ADD' (có amount > 0, apply_date) hoặc 'NONE' (NULL)
         - KY_LUAT:     payroll_effect = 'NONE', amount = NULL, apply_date = NULL,
                        bắt buộc discipline_form + violation_date
         - BOI_THUONG:  payroll_effect = 'DEDUCT' (khấu trừ lương hợp lệ theo Bộ luật Lao động,
                        amount > 0, apply_date NOT NULL — tự nổ vào dòng Khấu trừ bảng lương!)
       ======================================================================== */
    DECLARE @seedDecisions TABLE (
        employee_id                  BIGINT         NOT NULL,
        decision_number              VARCHAR(50)    NOT NULL,
        decision_type                VARCHAR(20)    NOT NULL,
        content                      NVARCHAR(2000) NOT NULL,
        issued_date                  DATE           NOT NULL,
        issued_by                    BIGINT         NOT NULL,
        approved_by                  BIGINT         NULL,
        approved_at                  DATETIME2(3)   NULL,
        approval_status              VARCHAR(20)    NOT NULL,
        payroll_effect               VARCHAR(10)    NOT NULL,
        amount                       DECIMAL(19, 4) NULL,
        apply_date                   DATE           NULL,
        discipline_form              VARCHAR(30)    NULL,
        violation_date               DATE           NULL,
        salary_increase_delay_months INT            NULL
    );

    INSERT INTO @seedDecisions
        (employee_id, decision_number, decision_type, content, issued_date, issued_by,
         approved_by, approved_at, approval_status, payroll_effect, amount, apply_date,
         discipline_form, violation_date, salary_increase_delay_months)
    VALUES
        /* 1-4. KHEN_THUONG - DA_DUYET - ADD (tự cộng dòng THUONG vào kỳ lương @p1 và @p2) */
        (@e1, 'KT-SEED-001', 'KHEN_THUONG',
         N'Thưởng hoàn thành vượt 125% chỉ tiêu ghi danh giai đoạn 1 Chiến dịch Tuyển sinh Hè 2026.',
         @p1Day05, @hrAccId, @adminAccId, @nowUtc, 'DA_DUYET', 'ADD', 2500000, @p1Day10,
         NULL, NULL, NULL),

        (@e2, 'KT-SEED-002', 'KHEN_THUONG',
         N'Thưởng sáng kiến chuẩn hóa kho học liệu LMS giúp rút ngắn 30% thời gian soạn giảng.',
         @p1Day05, @hrAccId, @adminAccId, @nowUtc, 'DA_DUYET', 'ADD', 1800000, @p1Day15,
         NULL, NULL, NULL),

        (@e6, 'KT-SEED-003', 'KHEN_THUONG',
         N'Thưởng Nhân viên xuất sắc quý — đạt điểm đánh giá hài lòng học viên 4.95/5.0.',
         @p1Day10, @hrAccId, @adminAccId, @nowUtc, 'DA_DUYET', 'ADD', 3000000, @p1Day20,
         NULL, NULL, NULL),

        (@e3, 'KT-SEED-004', 'KHEN_THUONG',
         N'Thưởng hoàn thành xuất sắc công tác tổ chức hội thảo định hướng phụ huynh kỳ ' + @p2Code + N'.',
         @p2Day15, @hrAccId, @adminAccId, DATEADD(DAY, -25, @nowUtc), 'DA_DUYET', 'ADD', 1200000, @p2Day15,
         NULL, NULL, NULL),

        /* 5-6. BOI_THUONG - DA_DUYET - DEDUCT (tự trừ dòng KHAU_TRU vào kỳ lương @p1) */
        (@e4, 'BT-SEED-001', 'BOI_THUONG',
         N'Bồi thường trách nhiệm vật chất do làm hư hỏng bộ điều khiển máy chiếu phòng học B203.',
         @p1Day05, @hrAccId, @adminAccId, @nowUtc, 'DA_DUYET', 'DEDUCT', 450000, @p1Day15,
         NULL, NULL, NULL),

        (@e5, 'BT-SEED-002', 'BOI_THUONG',
         N'Bồi thường chi phí in ấn lại bộ tài liệu tuyển sinh do sai thông tin học phí.',
         @p1Day10, @hrAccId, @adminAccId, @nowUtc, 'DA_DUYET', 'DEDUCT', 250000, @p1Day20,
         NULL, NULL, NULL),

        /* 7. KHEN_THUONG - DA_DUYET - NONE (chỉ ghi nhận hồ sơ, không tác động lương) */
        (@e7, 'KT-SEED-005', 'KHEN_THUONG',
         N'Tuyên dương tinh thần hỗ trợ đồng nghiệp và trực lớp thay đột xuất trước toàn Trung tâm.',
         @p1Day10, @hrAccId, @adminAccId, @nowUtc, 'DA_DUYET', 'NONE', NULL, NULL,
         NULL, NULL, NULL),

        /* 8. KY_LUAT - DA_DUYET - NONE (khiển trách bằng văn bản, đầy đủ discipline_form & violation_date) */
        (@e8, 'KL-SEED-001', 'KY_LUAT',
         N'Khiển trách bằng văn bản do đi làm muộn quá 3 lần/tháng và không bàn giao lịch trực đúng quy định.',
         @p1Day10, @hrAccId, @adminAccId, @nowUtc, 'DA_DUYET', 'NONE', NULL, NULL,
         'KHIEN_TRACH', DATEADD(DAY, -3, @p1Day10), NULL),

        /* 9-10. CHO_DUYET (để test nút Phê duyệt / Từ chối trên giao diện Web Admin/HR) */
        (@e9, 'KT-SEED-006', 'KHEN_THUONG',
         N'Đề xuất thưởng hỗ trợ khảo sát địa điểm và chuẩn bị chương trình Trại hè Tiếng Anh 2026.',
         @p1Day15, @hrAccId, NULL, NULL, 'CHO_DUYET', 'ADD', 1500000, @p1Day20,
         NULL, NULL, NULL),

        (@e10, 'KL-SEED-002', 'KY_LUAT',
         N'Đề xuất kỷ luật kéo dài thời hạn nâng lương 3 tháng do vi phạm quy trình bảo mật danh sách học viên.',
         @p1Day15, @hrAccId, NULL, NULL, 'CHO_DUYET', 'NONE', NULL, NULL,
         'KEO_DAI_NANG_LUONG', DATEADD(DAY, -5, @p1Day15), 3),

        /* 11. TU_CHOI (để test lịch sử & lọc trạng thái bị từ chối) */
        (@e3, 'KT-SEED-007', 'KHEN_THUONG',
         N'Đề xuất thưởng đột xuất chiến dịch truyền thông (từ chối do chưa hoàn tất báo cáo nghiệm thu KPI).',
         @p1Day05, @hrAccId, @adminAccId, @nowUtc, 'TU_CHOI', 'ADD', 2000000, @p1Day15,
         NULL, NULL, NULL);

    INSERT INTO dbo.employee_decisions
        (employee_id, decision_number, decision_type, content, issued_date, issued_by,
         approved_by, approved_at, approval_status, payroll_effect, amount, apply_date,
         created_at, created_by, discipline_form, violation_date, salary_increase_delay_months)
    SELECT sd.employee_id, sd.decision_number, sd.decision_type, sd.content, sd.issued_date, sd.issued_by,
           sd.approved_by, sd.approved_at, sd.approval_status, sd.payroll_effect, sd.amount, sd.apply_date,
           @nowUtc, sd.issued_by, sd.discipline_form, sd.violation_date, sd.salary_increase_delay_months
    FROM @seedDecisions sd
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.employee_decisions ed WHERE ed.decision_number = sd.decision_number
    );

    COMMIT TRANSACTION;

    /* ========================================================================
       6. BÁO CÁO ĐỐI CHIẾU NGAY TRONG SSMS SAU KHI CHẠY SEED
       ======================================================================== */
    PRINT N'>>> Seed dữ liệu Dự án & Khen thưởng/Kỷ luật/Bồi thường hoàn tất thành công!';
    PRINT N'>>> Kỳ lương ưu tiên (gần nhất): ' + @p1Code + N' (' + CONVERT(NVARCHAR(10), @p1Start, 23) + N' -> ' + CONVERT(NVARCHAR(10), @p1End, 23) + N')';

    SELECT N'1. Tổng quan Dự án đã nạp' AS section_title,
           p.project_code,
           p.project_name,
           p.status,
           p.start_date,
           p.end_date,
           COUNT(CASE WHEN pm.left_date IS NULL THEN 1 END) AS active_members,
           COUNT(pm.project_member_id)                      AS total_member_records,
           COALESCE(SUM(CASE WHEN pm.left_date IS NULL THEN pm.project_allowance ELSE 0 END), 0) AS active_monthly_allowance
    FROM dbo.projects p
    LEFT JOIN dbo.project_members pm ON pm.project_id = p.project_id
    WHERE p.project_code IN ('DA-TSH-2026', 'DA-SHBG-2026', 'DA-THTA-2026', 'DA-NCHT-2026', 'DA-KHCL-2025')
    GROUP BY p.project_code, p.project_name, p.status, p.start_date, p.end_date
    ORDER BY p.project_code;

    SELECT N'2. Chi tiết Nhân sự & Phụ cấp dự án (hiệu lực kỳ ' + @p1Code + N')' AS section_title,
           p.project_code,
           e.employee_code,
           e.full_name,
           pm.project_role,
           pm.joined_date,
           pm.left_date,
           pm.project_allowance,
           CASE WHEN pm.joined_date <= @p1End
                 AND (pm.left_date IS NULL OR pm.left_date >= @p1Start)
                 AND pm.project_allowance > 0
                THEN N'CÓ tính vào lương kỳ ' + @p1Code
                ELSE N'Không cộng kỳ này' END AS payroll_status
    FROM dbo.project_members pm
    JOIN dbo.projects p ON p.project_id = pm.project_id
    JOIN dbo.employees e ON e.employee_id = pm.employee_id
    WHERE p.project_code IN ('DA-TSH-2026', 'DA-SHBG-2026', 'DA-THTA-2026', 'DA-NCHT-2026', 'DA-KHCL-2025')
    ORDER BY p.project_code, pm.left_date, pm.project_role, e.employee_code;

    SELECT N'3. Tóm tắt Quyết định Khen thưởng / Kỷ luật / Bồi thường vừa nạp' AS section_title,
           ed.decision_number,
           e.employee_code,
           e.full_name,
           ed.decision_type,
           ed.approval_status,
           ed.payroll_effect,
           ed.amount,
           ed.apply_date,
           ed.discipline_form,
           ed.content
    FROM dbo.employee_decisions ed
    JOIN dbo.employees e ON e.employee_id = ed.employee_id
    WHERE ed.decision_number LIKE 'KT-SEED-%'
       OR ed.decision_number LIKE 'KL-SEED-%'
       OR ed.decision_number LIKE 'BT-SEED-%'
    ORDER BY ed.decision_number;

END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
GO
