package com.example.fleamarketsystem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named="RUN_DB_TESTS",matches="true")
class DatabaseAndSecurityTest {
    @Autowired MockMvc mvc;
    @Test void appStartsAndLoginAccessible() throws Exception { mvc.perform(get("/login")).andExpect(status().isOk()); }
    @Test void purchaseRequiresLogin() throws Exception { mvc.perform(post("/orders/initiate-purchase").with(csrf()).param("itemId","1")).andExpect(status().is3xxRedirection()); }
    @Test void webhookIsReachableButDisabledWithoutKeys() throws Exception {
        mvc.perform(post("/orders/stripe-webhook").contentType("application/json").content("{}")).andExpect(status().isServiceUnavailable());
    }
}
