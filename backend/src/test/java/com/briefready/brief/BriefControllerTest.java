package com.briefready.brief;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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

    @Test void duplicateJsonMembersAreRejected() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
            .content("{\"request\":\"Build a dashboard.\",\"allowExternalAi\":false,\"allowExternalAi\":true}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_JSON"));
    }
    @Test void missingOrNullResolutionOffsetsCannotDefaultToZero() throws Exception {
        for(String resolution:new String[]{"{\"requestStart\":0}","{\"requestStart\":null,\"clarificationStart\":0}","{\"clarificationStart\":0}"}){
            mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
                .content("{\"request\":\"Make it modern.\",\"clarification\":\"The app must use a two-column layout.\",\"resolutions\":["+resolution+"]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
    }
    @Test void missingConflictAndCriterionOffsetsAreRejected() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
            .content("{\"request\":\"Build a dashboard.\",\"conflictChoices\":[{\"keptStart\":0,\"supersededStart\":1}]}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
            .content("{\"request\":\"Build a dashboard.\",\"criterionLinks\":[{\"deliverableSource\":\"REQUEST\",\"criterionSource\":\"CLARIFICATION\",\"criterionStart\":0}]}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }
    @Test void fractionalOffsetsAreRejectedRatherThanTruncated() throws Exception {
        mvc.perform(post("/api/v1/briefs").contentType(MediaType.APPLICATION_JSON)
            .content("{\"request\":\"Make it modern.\",\"resolutions\":[{\"requestStart\":0.7,\"clarificationStart\":0}]}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_JSON"));
    }
}
