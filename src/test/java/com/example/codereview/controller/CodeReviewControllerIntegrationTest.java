package com.example.codereview.controller;

import com.example.codereview.model.dto.CodeReviewResponse;
import com.example.codereview.model.dto.ReviewIssue;
import com.example.codereview.service.CodeReviewService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CodeReviewControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private CodeReviewService codeReviewService;

    @Test
    void health_returnsUp() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UP"));
    }

    @Test
    void reviewSnippet_returnsReview() throws Exception {
        CodeReviewResponse mockResponse = CodeReviewResponse.builder()
                .summary("Looks good overall.")
                .overallScore(8)
                .issues(List.of(ReviewIssue.builder()
                        .severity(ReviewIssue.Severity.LOW)
                        .category("Style")
                        .lineNumber(1)
                        .description("Missing javadoc")
                        .suggestion("Add javadoc")
                        .build()))
                .positiveAspects(List.of("Clear naming"))
                .suggestions(List.of("Add tests"))
                .language("Java")
                .build();

        when(codeReviewService.review(any())).thenReturn(mockResponse);

        String body = """
                { "code": "public class Foo {}", "language": "Java" }
                """;

        mockMvc.perform(post("/api/v1/review/snippet")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.overallScore").value(8))
                .andExpect(jsonPath("$.data.issues[0].severity").value("LOW"));
    }

    @Test
    void reviewSnippet_blankCode_returns400() throws Exception {
        String body = """
                { "code": "", "language": "Java" }
                """;

        mockMvc.perform(post("/api/v1/review/snippet")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }
}
