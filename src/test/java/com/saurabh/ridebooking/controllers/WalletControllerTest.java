package com.saurabh.ridebooking.controllers;

import com.saurabh.ridebooking.exceptions.GlobalExceptionHandler;
import com.saurabh.ridebooking.services.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WalletControllerTest {

    private WalletService walletService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        walletService = mock(WalletService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new WalletController(walletService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"amount\":0}",
            "{\"amount\":-50}",
            "{\"amount\":10.005}",
            "{\"amount\":10000.01}",
            "{\"amount\":\"abc\"}"
    })
    void rejectsInvalidTopUpAmounts(String body) throws Exception {
        mockMvc.perform(post("/wallet/top-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(walletService);
    }

    @Test
    void acceptsAValidTopUp() throws Exception {
        mockMvc.perform(post("/wallet/top-up")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":250.50}"))
                .andExpect(status().isOk());

        verify(walletService).topUp(new BigDecimal("250.50"));
    }
}
