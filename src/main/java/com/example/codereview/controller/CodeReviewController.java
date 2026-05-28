package com.example.codereview.controller;

import com.example.codereview.model.dto.ApiResponse;
import com.example.codereview.model.dto.CodeReviewRequest;
import com.example.codereview.model.dto.CodeReviewResponse;
import com.example.codereview.service.CodeReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CodeReviewController {

    private final CodeReviewService codeReviewService;

    @PostMapping(value = "/review/snippet", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<CodeReviewResponse>> reviewSnippet(
            @Valid @RequestBody CodeReviewRequest request) {
        log.info("Received snippet review request: language={}, length={}",
                request.getLanguage(), request.getCode() == null ? 0 : request.getCode().length());
        CodeReviewResponse response = codeReviewService.review(request);
        return ResponseEntity.ok(ApiResponse.ok("Review completed", response));
    }

    @PostMapping(value = "/review/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<CodeReviewResponse>> reviewFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "language", required = false) String language,
            @RequestParam(value = "reviewFocus", required = false) String reviewFocus) throws IOException {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("file must not be empty");
        }

        String code = new String(file.getBytes(), StandardCharsets.UTF_8);
        List<String> focus = (reviewFocus == null || reviewFocus.isBlank())
                ? null
                : Arrays.stream(reviewFocus.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();

        CodeReviewRequest request = CodeReviewRequest.builder()
                .code(code)
                .language(language)
                .reviewFocus(focus)
                .build();

        log.info("Received file review request: filename={}, size={}", file.getOriginalFilename(), file.getSize());
        CodeReviewResponse response = codeReviewService.review(request, file.getOriginalFilename());
        return ResponseEntity.ok(ApiResponse.ok("Review completed", response));
    }

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<Map<String, String>>> health() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of("status", "UP")));
    }
}
