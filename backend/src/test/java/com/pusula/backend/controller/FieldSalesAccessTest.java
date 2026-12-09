package com.pusula.backend.controller;

import com.pusula.backend.entity.User;
import com.pusula.backend.service.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@WebMvcTest({RetailSaleController.class,MaintenanceController.class})
@ContextConfiguration(classes={RetailSaleController.class,MaintenanceController.class,InventoryControllerSecurityTest.TestSecurityConfig.class})
class FieldSalesAccessTest {
    @Autowired MockMvc mvc; @MockBean RetailSaleService sales; @MockBean MaintenanceOffice office;
    private RequestPostProcessor tech(){User u=User.builder().id(2L).companyId(7L).role("TECHNICIAN").build();
        return authentication(new UsernamePasswordAuthenticationToken(u,null,u.getAuthorities()));}
    @Test void catalogOnlyReturnsSellingValuesAndBuyerPickerOnlyReturnsNameAndId() throws Exception {
        when(sales.catalog(7L,true)).thenReturn(List.of(new RetailSaleService.Product("PART",8L,"Filtre",BigDecimal.TEN,BigDecimal.ONE)));
        mvc.perform(get("/api/retail-sales/catalog").with(tech())).andExpect(status().isOk()).andExpect(content().json("[{\"kind\":\"PART\",\"id\":8,\"label\":\"Filtre\",\"price\":10,\"stock\":1}]",true));
        when(sales.buyers(7L)).thenReturn(List.of(new RetailSaleService.Buyer(8L,"Demo")));
        mvc.perform(get("/api/retail-sales/customers").with(tech())).andExpect(status().isOk()).andExpect(content().json("[{\"id\":8,\"name\":\"Demo\"}]",true));
        mvc.perform(get("/api/retail-sales/customer/8").with(tech())).andExpect(status().isOk());
        verify(sales).sellerHistory(7L,2L,8L);verify(sales,never()).history(any(),any());
    }
    @Test void technicianCannotOpenOfficePlanOrWarrantyClaim() throws Exception {
        mvc.perform(post("/api/maintenance/plans").with(tech()).contentType(APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/maintenance/customers/8/equipment").with(tech())).andExpect(status().isForbidden());
        mvc.perform(put("/api/retail-sales/5/lines/0/claims/"+UUID.randomUUID()).with(tech())).andExpect(status().isForbidden());
        verifyNoInteractions(sales,office);
    }
}
