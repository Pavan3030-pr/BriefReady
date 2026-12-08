package com.briefready.brief;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest
@AutoConfigureMockMvc
class BriefControllerTest {
    @Autowired MockMvc mvc;
    @Test void health() throws Exception {
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
    }
    @Test void draftPreservesEvidence() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
            .content("{\"request\":\"The site must include a contact form. Make it modern.\"}"))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
            .andExpect(jsonPath("$.originalRequest").value("The site must include a contact form. Make it modern."))
            .andExpect(jsonPath("$.confirmedRequirements[0].quote").value("The site must include a contact form."))
            .andExpect(jsonPath("$.ambiguities[0].quote").value("Make it modern."))
            .andExpect(jsonPath("$.mode").value("RULE_BASED_DRAFT"));
    }
    @Test void blank() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON).content("{\"request\":\"  \"}"))
            .andExpect(status().isBadRequest());
    }
    @Test void oversize() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
            .content("{\"request\":\"" + "x".repeat(12001) + "\"}")).andExpect(status().isBadRequest());
    }
    @Test void malformed() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON).content("{"))
            .andExpect(status().isBadRequest());
    }
    @Test void conditionalIsNotConfirmed() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
            .content("{\"request\":\"The site must have chat if budget permits.\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.confirmedRequirements").isEmpty());
    }
    @Test void malformedErrorDoesNotEchoUserText() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
            .content("{\"request\":\"private sample\",\"unexpected\":true}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_JSON"))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("private sample"))));
    }
    @Test void trailingJsonRejected() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
            .content("{\"request\":\"Build a dashboard.\"} {}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_JSON"));
    }
    @Test void excessiveExcerptsRejected() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
            .content("{\"request\":\""+ "Build a page. ".repeat(201)+"\"}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TOO_MANY_EXCERPTS"));
    }
}
