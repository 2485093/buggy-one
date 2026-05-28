package com.example.codereview.service;

import com.example.codereview.model.dto.CodeReviewRequest;
import com.example.codereview.model.dto.CodeReviewResponse;
import com.example.codereview.util.LanguageDetector;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class CodeReviewService {

    private static final int MAX_CODE_CHARS = 80_000;

    private final PromptBuilderService promptBuilder;
    private final GeminiService geminiService;
    private final LanguageDetector languageDetector;

    public CodeReviewResponse review(CodeReviewRequest request) {
        return review(request, null);
    }

    public CodeReviewResponse review(CodeReviewRequest request, String filename) {
        String code = request.getCode();
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("code must not be blank");
        }
        if (code.length() > MAX_CODE_CHARS) {
            throw new IllegalArgumentException(
                    "code exceeds maximum size of " + MAX_CODE_CHARS + " characters");
        }

        String language = languageDetector.resolve(request.getLanguage(), filename, code);
        log.info("Reviewing code: language={}, length={}, focus={}",
                language, code.length(), request.getReviewFocus());

        String prompt = promptBuilder.buildReviewPrompt(code, language, request.getReviewFocus());
        CodeReviewResponse response = geminiService.generate(prompt, CodeReviewResponse.class);
        if (response.getLanguage() == null) {
            response.setLanguage(language);
        }
        return response;
    }
}
