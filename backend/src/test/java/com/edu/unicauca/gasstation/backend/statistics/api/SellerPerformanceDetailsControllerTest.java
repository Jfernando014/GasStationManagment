package com.edu.unicauca.gasstation.backend.statistics.api;
import com.edu.unicauca.gasstation.backend.statistics.application.ScopedSellerComplianceService;
import com.edu.unicauca.gasstation.backend.incentives.MonthlyIncentiveQuery;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
class SellerPerformanceDetailsControllerTest {
    @Test @SuppressWarnings("unchecked")
    void bothQueriesRequireAdminAndExposeMissingAmountSeparatelyFromZero() throws Exception {
        var compliance=mock(ScopedSellerComplianceService.class);
        var query=mock(MonthlyIncentiveQuery.class);
        ObjectProvider<MonthlyIncentiveQuery> provider=mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(query);
        var mvc=MockMvcBuilders.standaloneSetup(new SellerPerformanceDetailsController(compliance,provider))
                .setControllerAdvice(new SellerPerformanceExceptionHandler()).build();
        var admin=new UsernamePasswordAuthenticationToken("test","unused",List.of(new SimpleGrantedAuthority("ADMIN")));
        var user=new UsernamePasswordAuthenticationToken("test","unused",List.of(new SimpleGrantedAuthority("USER")));
        String base="/api/v1/statistics/seller-performance";
        mvc.perform(get(base+"/compliance?from=2026-08-01&to=2026-08-02&measure=FUEL_GALLONS").principal(user))
                .andExpect(status().isForbidden());
        mvc.perform(get(base+"/incentives?month=2026-08&vendorDocument=TEST"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(compliance,query);
        var month=YearMonth.of(2026,8);
        when(query.read(month,"TEST")).thenReturn(new MonthlyIncentiveQuery.Result(month,"TEST",
                month.atEndOfMonth(),"COP","AVAILABLE",null,BigDecimal.ZERO,
                "UNAVAILABLE","INCOMPLETE_SYNC",null,month,List.of(),"TEST SOURCE"));
        mvc.perform(get(base+"/incentives?month=2026-08&vendorDocument=TEST").principal(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.monthTotal").value(0))
                .andExpect(jsonPath("$.accumulatedTotal").isEmpty())
                .andExpect(jsonPath("$.accumulatedReason").value("INCOMPLETE_SYNC"));
    }
}
