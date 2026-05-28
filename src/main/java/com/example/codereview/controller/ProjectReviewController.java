package com.example.codereview.controller;

import com.example.codereview.model.dto.ApiResponse;
import com.example.codereview.model.dto.ProjectReviewRequest;
import com.example.codereview.model.dto.ProjectReviewResponse;
import com.example.codereview.service.ProjectReviewService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * Endpoints for whole-project review. JSON endpoint handles folder paths and
 * git URLs; multipart endpoint handles zip uploads from the browser.
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/review/project")
@RequiredArgsConstructor
public class ProjectReviewController {

    private final ProjectReviewService projectReviewService;
    private final ObjectMapper objectMapper;

    /** Folder path OR git URL, sent as JSON. */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProjectReviewResponse>> reviewProject(
            @RequestBody ProjectReviewRequest request) throws IOException {

        if (request.getSourceType() == null) {
            // Infer: URL-ish → GIT, else PATH
            String s = request.getSourceUrl();
            if (s != null && !s.isBlank()) {
                request.setSourceType(ProjectReviewRequest.SourceType.GIT);
            } else {
                request.setSourceType(ProjectReviewRequest.SourceType.PATH);
            }
        }

        log.info("Project review request: type={} path={} url={} name={}",
                request.getSourceType(), request.getSourcePath(), request.getSourceUrl(), request.getProjectName());

        ProjectReviewResponse response = switch (request.getSourceType()) {
            case PATH -> projectReviewService.reviewFolder(request);
            case GIT  -> projectReviewService.reviewGit(request);
        };

        return ResponseEntity.ok(ApiResponse.ok("Project review completed", response));
    }

    /** Zip upload from the browser. Optional 'request' JSON part for options. */
    @PostMapping(value = "/zip", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ProjectReviewResponse>> reviewProjectZip(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "projectName", required = false) String projectName,
            @RequestParam(value = "reviewFocus", required = false) String reviewFocus,
            @RequestParam(value = "maxFiles", required = false) Integer maxFiles) throws IOException {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("zip file must not be empty");
        }

        List<String> focus = (reviewFocus == null || reviewFocus.isBlank())
                ? null
                : Arrays.stream(reviewFocus.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();

        ProjectReviewRequest request = ProjectReviewRequest.builder()
                .projectName(projectName)
                .reviewFocus(focus)
                .maxFiles(maxFiles)
                .build();

        log.info("Project review (zip): filename={} size={} maxFiles={} focus={}",
                file.getOriginalFilename(), file.getSize(), maxFiles, focus);

        ProjectReviewResponse response = projectReviewService.reviewZip(file, request);
        // sourceType isn't filled by reviewZip since we route via reviewAndCleanup;
        // ProjectReviewService already sets it from the IngestResult.
        return ResponseEntity.ok(ApiResponse.ok("Project review completed", response));
    }
}
