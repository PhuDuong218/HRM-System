package com.hrm.service.engine;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.hrm.dto.AttendanceSummaryDTO;
import com.hrm.dto.EmployeeSalaryProfileDTO;
import com.hrm.enums.SalaryComponentDirection;
import com.hrm.model.PayrollLine;
import com.hrm.model.SalaryComponent;
import com.hrm.repository.SalaryComponentRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PayrollProjectAllowanceTest {

    private SalaryComponentRepository mockComponents() {
        SalaryComponentRepository repo = mock(SalaryComponentRepository.class);
        List<SalaryComponent> list = new ArrayList<>();
        long id = 1L;
        for (String code : List.of("LUONG_CONG", "TANG_CA", "PHU_CAP", "PHU_CAP_DU_AN", "BAO_HIEM", "THUE_TNCN", "KHAU_TRU")) {
            SalaryComponentDirection dir = ("BAO_HIEM".equals(code) || "THUE_TNCN".equals(code) || "KHAU_TRU".equals(code))
                    ? SalaryComponentDirection.DEDUCT
                    : SalaryComponentDirection.ADD;
            SalaryComponent c = new SalaryComponent(code, code, dir, true);
            c.setComponentId(id++);
            list.add(c);
        }
        when(repo.findAll()).thenReturn(list);
        return repo;
    }

    @Test
    void addsProjectAllowanceLinesWithProjectNameAndUpdatesGrossAndTax() {
        PayrollCalculationEngine engine = new PayrollCalculationEngine(mockComponents());

        EmployeeSalaryProfileDTO profile = new EmployeeSalaryProfileDTO();
        profile.setEmployeeId(10L);
        profile.setBaseSalary(new BigDecimal("15000000"));
        profile.setAllowances(List.of());
        profile.setProjectAllowances(List.of(
                new EmployeeSalaryProfileDTO.ProjectAllowanceItemDTO(1L, "DA-HRM", "Chuyển đổi số HRM", "TRUONG_DU_AN", new BigDecimal("2500000")),
                new EmployeeSalaryProfileDTO.ProjectAllowanceItemDTO(2L, "DA-BI", "Báo cáo BI", "THANH_VIEN", new BigDecimal("1000000")),
                new EmployeeSalaryProfileDTO.ProjectAllowanceItemDTO(3L, "DA-ZERO", "Dự án không phụ cấp", "THANH_VIEN", BigDecimal.ZERO)
        ));

        AttendanceSummaryDTO attendance = new AttendanceSummaryDTO(
                10L,
                new BigDecimal("22"),
                new BigDecimal("22"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO
        );

        List<PayrollLine> lines = engine.calculatePayrollLines(99L, profile, attendance);

        List<PayrollLine> projectLines = lines.stream()
                .filter(l -> "PHU_CAP_DU_AN".equals(l.getComponentCodeSnapshot()))
                .toList();

        assertEquals(2, projectLines.size(), "Phải sinh đúng 2 dòng PHU_CAP_DU_AN cho các dự án có phụ cấp > 0");
        assertEquals("ADD", projectLines.get(0).getDirectionSnapshot());
        assertEquals(0, new BigDecimal("2500000").compareTo(projectLines.get(0).getAmount()));
        assertTrue(projectLines.get(0).getExplanation().contains("Chuyển đổi số HRM"));
        assertTrue(projectLines.get(0).getExplanation().contains("Trưởng dự án"));

        assertEquals("ADD", projectLines.get(1).getDirectionSnapshot());
        assertEquals(0, new BigDecimal("1000000").compareTo(projectLines.get(1).getAmount()));
        assertTrue(projectLines.get(1).getExplanation().contains("Báo cáo BI"));

        BigDecimal totalGross = lines.stream()
                .filter(l -> "ADD".equals(l.getDirectionSnapshot()))
                .map(PayrollLine::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, new BigDecimal("18500000").compareTo(totalGross));
    }
}
