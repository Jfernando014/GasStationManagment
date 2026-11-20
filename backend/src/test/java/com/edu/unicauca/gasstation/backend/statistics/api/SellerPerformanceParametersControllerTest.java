package com.edu.unicauca.gasstation.backend.statistics.api;

import com.edu.unicauca.gasstation.backend.statistics.infrastructure.persistence.PersistedSellerPerformanceParameters;
import com.edu.unicauca.gasstation.backend.security.infrastructure.config.SecurityConfig;
import com.edu.unicauca.gasstation.backend.security.infrastructure.jwt.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.userdetails.*;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers=SellerPerformanceParametersController.class,properties="server.port=0")
@Import({SecurityConfig.class,JwtAuthenticationFilter.class,JwtService.class})
class SellerPerformanceParametersControllerTest {
    @Autowired MockMvc mvc;@Autowired JwtService jwt;
    @MockBean UserDetailsService users;@MockBean AuthenticationProvider authentication;
    @MockBean PersistedSellerPerformanceParameters parameters;
    @ParameterizedTest @ValueSource(strings={"targets","multipliers","classifications"})
    void sellerCannotRegisterAnyParameter(String kind)throws Exception{
        var user=User.withUsername("seller").password("unused").authorities("SELLER").build();when(users.loadUserByUsername("seller")).thenReturn(user);
        mvc.perform(post("/api/v1/statistics/seller-performance/parameters/"+kind).header("Authorization","Bearer "+jwt.generateToken(user)).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());verifyNoInteractions(parameters);
    }
}
