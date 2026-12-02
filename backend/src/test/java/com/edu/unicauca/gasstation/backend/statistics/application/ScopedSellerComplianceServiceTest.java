package com.edu.unicauca.gasstation.backend.statistics.application;
import com.edu.unicauca.gasstation.backend.sales.IndividualTargetApprovalPort;
import com.edu.unicauca.gasstation.backend.statistics.domain.calculation.SellerPerformance.*;
import com.edu.unicauca.gasstation.backend.statistics.domain.models.ShiftSaleHistory.EffectiveRole;
import com.edu.unicauca.gasstation.backend.statistics.domain.repositories.ShiftSaleHistoryRepository;
import com.edu.unicauca.gasstation.backend.statistics.exception.SellerPerformanceSourceException;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import static com.edu.unicauca.gasstation.backend.statistics.SellerPerformanceTestData.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
class ScopedSellerComplianceServiceTest {
    final ShiftSaleHistoryRepository history=mock(ShiftSaleHistoryRepository.class);
    final IndividualTargetApprovalPort approvals=mock(IndividualTargetApprovalPort.class);
    @SuppressWarnings("unchecked") final ObjectProvider<IndividualTargetApprovalPort> provider=mock(ObjectProvider.class);
    final ScopedSellerComplianceService service=new ScopedSellerComplianceService(history,provider,
            Optional.of(Clock.fixed(Instant.parse("2026-09-01T12:00:00Z"),ZoneOffset.UTC)));
    IndividualTargetApprovalPort.Approval goal(Window window,String code,String unit) {
        return new IndividualTargetApprovalPort.Approval(A,window.from(),window.to(),
                IndividualTargetApprovalPort.Measure.FUEL_GALLONS,unit,BigDecimal.valueOf(20),code,"APPROVED TEST REVISION");
    }
    @Test void customShiftIncludesBothEffectiveRolesButNeverOtherCodesOrWorkers() {
        var window=new Window(DATE,DATE.plusDays(1));
        var range=history(window,sale(DATE,A,"AP_18-24",EffectiveRole.APOYO,"10","0"),
                sale(DATE.plusDays(1),A,"AP_18-24",EffectiveRole.TITULAR,"20","0"),
                sale(DATE,A,"DIA",EffectiveRole.TITULAR,"999","0"),
                sale(DATE,B,"AP_18-24",EffectiveRole.APOYO,"999","0"));
        when(history.readRange(window.from(),window.to())).thenReturn(range);
        when(provider.getIfAvailable()).thenReturn(approvals);
        when(approvals.read(window.from(),window.to(),IndividualTargetApprovalPort.Measure.FUEL_GALLONS,"AP_18-24"))
                .thenReturn(List.of(goal(window,"AP_18-24","GALLONS")));
        var result=service.read(window,Measure.FUEL_GALLONS,A,"AP_18-24",null,2);
        assertThat(result.approvedRoleScope()).isEqualTo("ALL_ROLES");
        assertThat(result.compliance().sellers()).singleElement().satisfies(row->{
            assertThat(row.sales()).isEqualByComparingTo("30");
            assertThat(row.target()).isEqualByComparingTo("20");
            assertThat(row.percent()).isEqualByComparingTo("150");
        });
        assertThat(range.days().getFirst().processing().saleCount()).isEqualTo(3);
        verify(approvals).read(window.from(),window.to(),IndividualTargetApprovalPort.Measure.FUEL_GALLONS,"AP_18-24");
        verifyNoMoreInteractions(approvals);
    }
    @Test void aBroaderApprovalIsNotReusedForNarrowerRole() {
        var result=service.read(SINGLE_DAY,Measure.FUEL_GALLONS,A,"DIA",EffectiveRole.TITULAR,2);
        assertThat(result.compliance().reason()).isEqualTo(Reason.APPROVAL_ROLE_SCOPE_MISMATCH);
        verifyNoInteractions(provider,history);
    }
    @Test void wrongUnitOrCodeAndDuplicateApprovalsAreSourceFailures() {
        when(provider.getIfAvailable()).thenReturn(approvals);
        when(history.readRange(DATE,DATE)).thenReturn(history(SINGLE_DAY,sale(A,"10","0")));
        for(var invalid:List.of(List.of(goal(SINGLE_DAY,"DIA","COP")),
                List.of(goal(SINGLE_DAY,null,"GALLONS")),
                List.of(goal(SINGLE_DAY,"DIA","GALLONS"),goal(SINGLE_DAY,"DIA","GALLONS")))) {
            when(approvals.read(DATE,DATE,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,"DIA")).thenReturn(invalid);
            assertThatThrownBy(()->service.read(SINGLE_DAY,Measure.FUEL_GALLONS,A,"DIA",null,2))
                    .isInstanceOf(SellerPerformanceSourceException.class);
        }
    }
    @Test void missingShiftApprovalDoesNotFallbackToPeriodTargetOrSalesZero() {
        when(provider.getIfAvailable()).thenReturn(approvals);
        when(history.readRange(DATE,DATE)).thenReturn(history(SINGLE_DAY,sale(A,"0","0")));
        when(approvals.read(DATE,DATE,IndividualTargetApprovalPort.Measure.FUEL_GALLONS,"DIA")).thenReturn(List.of());
        var result=service.read(SINGLE_DAY,Measure.FUEL_GALLONS,A,"DIA",null,2).compliance().sellers().getFirst();
        assertThat(result.sales()).isEqualByComparingTo("0");
        assertThat(result.target()).isNull();
        assertThat(result.percent()).isNull();
        assertThat(result.reason()).isEqualTo(Reason.TARGET_NOT_PROVIDED);
    }
}
