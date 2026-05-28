package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Asks the server to take a previously-produced set of fixes and write them
 * back to the original files on disk. Only works for PATH-sourced projects —
 * GIT clones and ZIP extractions live in temp dirs that have already been
 * cleaned up.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FixApplyRequest {

    /** Absolute path to the project root. Must be the same path used in the original fix call. */
    private String sourcePath;

    /** When true (default), copy each original to {@code .buggycode-backup/<timestamp>/...} before overwriting. */
    private Boolean createBackup;

    /** Files to write, each with a relative path under the project root and the fixed code. */
    private List<FixFileApply> files;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FixFileApply {
        /** Path relative to the project root. Forward slashes preferred but backslashes accepted. */
        private String filePath;
        /** Full file content that should replace whatever is on disk. */
        private String fixedCode;
    }
}
