package com.example.codereview.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Result of an AI fix pass on a single source file or snippet. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CodeFixResponse {

    /** The patched code, ready to drop back into the file. */
    private String fixedCode;

    /** The original code before fixing (echoed back so the UI can show a diff). */
    private String originalCode;

    /** Programming language. */
    private String language;

    /** Relative file path (project file fixes only). */
    private String filePath;

    /** One-paragraph summary of what was changed. */
    private String summary;

    /** Specific fixes applied, one entry per issue addressed. */
    private List<String> appliedFixes;

    /** Caveats, warnings, partial fixes, or things the model deliberately didn't change. */
    private List<String> notes;

    /** True when the model returned a fixedCode that differs from originalCode. */
    private Boolean modified;

    /** Set when the fix call itself failed; fixedCode will be null in that case. */
    private String error;
}
