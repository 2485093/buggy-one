package com.example.codereview.controller;

import com.example.codereview.model.dto.ApiResponse;
import com.example.codereview.model.dto.CodeFixRequest;
import com.example.codereview.model.dto.CodeFixResponse;
import com.example.codereview.model.dto.FixApplyRequest;
import com.example.codereview.model.dto.FixApplyResponse;
import com.example.codereview.model.dto.ProjectFixRequest;
import com.example.codereview.model.dto.ProjectFixResponse;
import com.example.codereview.model.dto.PushFixRequest;
import com.example.codereview.model.dto.PushFixResponse;
import com.example.codereview.service.CodeFixService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * Endpoints that take review output and produce <strong>patched</strong> code.
 * <ul>
 *   <li>{@code POST /api/v1/fix/snippet} — fix issues in a single snippet</li>
 *   <li>{@code POST /api/v1/fix/project} — re-ingest a project (PATH or GIT),
 *       fix every file the caller specifies, and return the patched files</li>
 * </ul>
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/fix")
@RequiredArgsConstructor
public class CodeFixController {

    private final CodeFixService fixService;

    @PostMapping(value = "/snippet", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<CodeFixResponse>> fixSnippet(@RequestBody CodeFixRequest request) {
        log.info("Fix snippet: lang={} issues={} targets={}",
                request.getLanguage(),
                request.getIssues() == null ? 0 : request.getIssues().size(),
                request.getTargetSeverities());
        CodeFixResponse response = fixService.fix(request);
        return ResponseEntity.ok(ApiResponse.ok("Fixes applied", response));
    }

    @PostMapping(value = "/project", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ProjectFixResponse>> fixProject(@RequestBody ProjectFixRequest request) throws IOException {
        log.info("Fix project: type={} files={} targets={}",
                request.getSourceType(),
                request.getFileIssues() == null ? 0 : request.getFileIssues().size(),
                request.getTargetSeverities());
        ProjectFixResponse response = fixService.fixProject(request);
        return ResponseEntity.ok(ApiResponse.ok("Project fixes applied", response));
    }

    @PostMapping(value = "/apply", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<FixApplyResponse>> applyFixes(@RequestBody FixApplyRequest request) throws IOException {
        log.info("Apply fixes to disk: path={} files={} backup={}",
                request.getSourcePath(),
                request.getFiles() == null ? 0 : request.getFiles().size(),
                request.getCreateBackup());
        FixApplyResponse response = fixService.applyToDisk(request);
        return ResponseEntity.ok(ApiResponse.ok("Fixes written to disk", response));
    }

    @PostMapping(value = "/push", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<PushFixResponse>> pushFixes(@RequestBody PushFixRequest request) throws IOException {
        // Never log the token.
        log.info("Push fixes to git: url={} files={} hasToken={} newBranch={}",
                request.getSourceUrl(),
                request.getFiles() == null ? 0 : request.getFiles().size(),
                request.getToken() != null && !request.getToken().isBlank(),
                request.getNewBranch());
        PushFixResponse response = fixService.pushFixes(request);
        String msg = Boolean.TRUE.equals(response.getSuccess())
                ? "Pushed fix branch to remote"
                : "Push failed";
        return ResponseEntity.ok(ApiResponse.ok(msg, response));
    }
}
