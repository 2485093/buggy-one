package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Per-file outcome of writing the AI fixes to disk. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FixApplyResponse {

    /** Total files we tried to write. */
    private Integer totalFiles;

    /** Files successfully written. */
    private Integer writtenCount;

    /** Files that failed for any reason (path traversal, not found, IO error). */
    private Integer failedCount;

    /** Backup directory, relative to the project root. Null if backups were disabled. */
    private String backupDir;

    /** Detailed outcome per file. */
    private List<FixApplyOutcome> outcomes;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FixApplyOutcome {
        private String filePath;
        /** True iff the file was written successfully. */
        private Boolean written;
        /** Relative path to the backup copy, or null if backup was disabled / skipped. */
        private String backupPath;
        /** Error message if the write failed. */
        private String writeError;
        /** Bytes in the original file. */
        private Integer originalBytes;
        /** Bytes in the newly written file. */
        private Integer newBytes;
    }
}
