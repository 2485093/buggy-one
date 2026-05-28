package com.example.codereview.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PromptBuilderServiceTest {

    private PromptBuilderService service;

    @BeforeEach
    void setUp() {
        service = new PromptBuilderService();
    }

    @Test
    void buildReviewPrompt_includesLanguageAndCode() {
        String code = "public class Foo {}";
        String prompt = service.buildReviewPrompt(code, "Java", List.of("security", "performance"));

        assertThat(prompt).contains("Language: Java");
        assertThat(prompt).contains("security, performance");
        assertThat(prompt).contains(code);
        assertThat(prompt).contains("STRICT JSON");
    }

    @Test
    void buildReviewPrompt_usesDefaultFocusWhenNullOrEmpty() {
        String prompt = service.buildReviewPrompt("x", "Python", null);
        assertThat(prompt).contains("security");
        assertThat(prompt).contains("performance");
        assertThat(prompt).contains("readability");

        String prompt2 = service.buildReviewPrompt("x", "Python", List.of());
        assertThat(prompt2).contains("best-practices");
    }
}
