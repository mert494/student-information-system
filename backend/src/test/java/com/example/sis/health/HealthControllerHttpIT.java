package com.example.sis.health;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** MVC mapping/serialization checks for #53; kept outside application unit coverage. */
@Tag("http-contract")
class HealthControllerHttpIT {
    @org.junit.jupiter.api.BeforeAll
    static void bindReportsToBuild() throws Exception {
        String token=System.getProperty("http.contract.buildToken");
        if(token==null||token.isBlank())throw new IllegalStateException("Missing HTTP build token");
        java.time.Instant.parse(token);
        var dir=java.nio.file.Path.of(System.getProperty("http.contract.reportsDirectory"));
        java.nio.file.Files.createDirectories(dir);
        java.nio.file.Files.writeString(dir.resolve(".executed-build-token"),token);
    }
    private HealthService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(HealthService.class);
        mvc = MockMvcBuilders.standaloneSetup(new HealthController(service)).build();
    }

    @Test
    void getHealthReturnsTheServiceSnapshotAsJson() throws Exception {
        when(service.current()).thenReturn(new HealthResponse("UP", "sis-foundation", 72));

        mvc.perform(get("/health").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"status":"UP","service":"sis-foundation","uptimeSeconds":72}
                        """, JsonCompareMode.STRICT));

        verify(service).current();
        verifyNoMoreInteractions(service);
    }

    @Test
    void eachHttpRequestReadsAFreshServiceSnapshot() throws Exception {
        when(service.current()).thenReturn(
                new HealthResponse("UP", "sis-foundation", 0),
                new HealthResponse("UP", "sis-foundation", 15));

        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"status":"UP","service":"sis-foundation","uptimeSeconds":0}
                        """, JsonCompareMode.STRICT));
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"status":"UP","service":"sis-foundation","uptimeSeconds":15}
                        """, JsonCompareMode.STRICT));

        verify(service, times(2)).current();
        verifyNoMoreInteractions(service);
    }

    @Test
    void postHealthUsesTheFrameworkMethodNotAllowedResponse() throws Exception {
        mvc.perform(post("/health"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string(HttpHeaders.ALLOW, containsString("GET")));

        verifyNoInteractions(service);
    }

    @Test
    void anUnmappedPathUsesTheFrameworkNotFoundResponse() throws Exception {
        mvc.perform(get("/unrelated-health-probe"))
                .andExpect(status().isNotFound());

        verifyNoInteractions(service);
    }

    @Test
    void anIncompatibleAcceptHeaderUsesTheFrameworkNotAcceptableResponse() throws Exception {
        mvc.perform(get("/health").accept(MediaType.TEXT_PLAIN))
                .andExpect(status().isNotAcceptable());

        verifyNoInteractions(service);
    }
}
