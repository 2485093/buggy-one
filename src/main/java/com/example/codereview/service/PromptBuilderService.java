package com.example.codereview.service;

import com.example.codereview.model.dto.ReviewIssue;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class PromptBuilderService {

    private static final List<String> DEFAULT_FOCUS = List.of(
            "security", "performance", "readability", "best-practices", "bugs"
    );

    public String buildReviewPrompt(String code, String language, List<String> reviewFocus) {
        List<String> focus = (reviewFocus == null || reviewFocus.isEmpty()) ? DEFAULT_FOCUS : reviewFocus;

        return """
                You are a senior software engineer performing a meticulous code review.

                Language: %s
                Review focus areas: %s

                Analyze the code below for: bugs and logic errors, security vulnerabilities,
                performance issues, code smells, naming, readability, maintainability, and
                violations of idiomatic best practices for the given language.

                Respond with a STRICT JSON object that exactly matches this schema (no
                markdown fences, no commentary outside the JSON):

                {
                  "summary": "string — concise overall assessment (2-4 sentences)",
                  "overallScore": integer between 1 and 10,
                  "issues": [
                    {
                      "severity": "LOW" | "MEDIUM" | "HIGH" | "CRITICAL",
                      "category": "string — e.g. Security, Performance, Readability, Bug, Style",
                      "lineNumber": integer or null,
                      "description": "string — what the issue is",
                      "suggestion": "string — how to fix it"
                    }
                  ],
                  "positiveAspects": ["string", ...],
                  "suggestions": ["string", ...]
                }

                Rules:
                - Output JSON only. Do not wrap it in ``` fences.
                - lineNumber should be the 1-based line in the snippet below, or null.
                - If the code is too short or trivial, still return the full structure with
                  empty arrays where applicable.

                --- BEGIN CODE ---
                %s
                --- END CODE ---
                """.formatted(language, String.join(", ", focus), code);
    }

    /**
     * Build a single prompt that asks Gemini to review an entire project: per-file
     * issues, architecture, and overall summary — all in one structured JSON response.
     */
    public String buildProjectReviewPrompt(
            String projectName,
            String fileTree,
            List<ProjectFileBlock> files,
            Map<String, Integer> languageBreakdown,
            int totalDiscoveredFiles,
            int totalLines,
            List<String> reviewFocus) {

        List<String> focus = (reviewFocus == null || reviewFocus.isEmpty()) ? DEFAULT_FOCUS : reviewFocus;

        StringBuilder filesBlock = new StringBuilder();
        for (ProjectFileBlock f : files) {
            filesBlock.append("\n--- FILE: ").append(f.path())
                    .append(" (language: ").append(f.language() == null ? "Unknown" : f.language()).append(") ---\n")
                    .append(f.content())
                    .append(f.content().endsWith("\n") ? "" : "\n")
                    .append("--- END FILE: ").append(f.path()).append(" ---\n");
        }

        StringBuilder langStats = new StringBuilder();
        languageBreakdown.forEach((lang, count) -> langStats.append(lang).append("=").append(count).append(", "));
        if (langStats.length() > 0) langStats.setLength(langStats.length() - 2);

        return """
                You are a senior staff engineer performing a thorough code review of an
                ENTIRE PROJECT. You are given:
                  * a project summary,
                  * a directory tree, and
                  * the contents of the most important source files (some may be truncated).

                Project name: %s
                Files discovered: %d
                Approximate total lines: %d
                Languages: %s
                Files included in this review: %d
                Review focus areas: %s

                Your job:
                  1. For EACH included file, produce a short per-file review: 1-3 sentence
                     summary of the file's role, a 1-10 score, and the top issues you see
                     in that file. Be specific — point at code, not generalities.
                  2. Assess the OVERALL ARCHITECTURE: layering, module boundaries, design
                     patterns in use, strengths, concerns, and concrete recommendations.
                  3. Produce a PROJECT-LEVEL summary: overall health score (1-10), an
                     executive summary (3-5 sentences), the top cross-cutting issues
                     (worst-first), and top project-level suggestions.

                Respond with a STRICT JSON object matching this schema exactly. No markdown
                fences, no commentary outside the JSON:

                {
                  "projectName": "string",
                  "overallSummary": "string — 3-5 sentence executive summary",
                  "overallScore": integer 1-10,
                  "topIssues": [
                    {
                      "severity": "LOW" | "MEDIUM" | "HIGH" | "CRITICAL",
                      "category": "string",
                      "lineNumber": null,
                      "description": "string — cross-cutting issue, mention affected files",
                      "suggestion": "string"
                    }
                  ],
                  "topSuggestions": ["string", ...],
                  "architecture": {
                    "style": "string — e.g. 'Layered Spring MVC', 'Hexagonal', ...",
                    "patterns": ["string", ...],
                    "moduleBoundaries": "string — observation about packages/modules",
                    "strengths": ["string", ...],
                    "concerns": ["string", ...],
                    "recommendations": ["string", ...]
                  },
                  "fileReviews": [
                    {
                      "filePath": "string — relative path exactly as given below",
                      "language": "string",
                      "summary": "string — 1-3 sentences on what this file does and how it looks",
                      "score": integer 1-10,
                      "issues": [
                        {
                          "severity": "LOW" | "MEDIUM" | "HIGH" | "CRITICAL",
                          "category": "string",
                          "lineNumber": integer or null,
                          "description": "string",
                          "suggestion": "string"
                        }
                      ]
                    }
                  ]
                }

                Rules:
                  * Output JSON only.
                  * Use the EXACT relative paths from the FILE headers below for filePath.
                  * If a file looks clean, return it with an empty issues array and a high score.
                  * "topIssues" is for CROSS-CUTTING issues (affects multiple files, missing
                    layer, security pattern, etc.). Per-file findings go in fileReviews[].issues.
                  * Keep descriptions concrete and actionable. Reference code idioms or symbols
                    when relevant.

                --- BEGIN DIRECTORY TREE ---
                %s
                --- END DIRECTORY TREE ---
                %s
                """.formatted(
                projectName,
                totalDiscoveredFiles,
                totalLines,
                langStats.toString(),
                files.size(),
                String.join(", ", focus),
                fileTree,
                filesBlock.toString()
        );
    }

    /** Lightweight pair used by the project prompt builder. */
    public record ProjectFileBlock(String path, String language, String content) {}

    /**
     * Build a prompt that asks the model to fix the targeted issues in the code.
     * The model is told to preserve unrelated logic and make minimal changes.
     */
    public String buildFixPrompt(String code, String language, String filePath, List<ReviewIssue> issues) {
        StringBuilder issuesBlock = new StringBuilder();
        int n = 1;
        for (ReviewIssue issue : issues) {
            issuesBlock.append("[").append(n++).append("] [")
                    .append(issue.getSeverity() == null ? "?" : issue.getSeverity().name())
                    .append("] ")
                    .append(issue.getCategory() == null ? "Issue" : issue.getCategory());
            if (issue.getLineNumber() != null) {
                issuesBlock.append(" @ line ").append(issue.getLineNumber());
            }
            issuesBlock.append("\n    description: ")
                    .append(issue.getDescription() == null ? "" : issue.getDescription());
            if (issue.getSuggestion() != null && !issue.getSuggestion().isBlank()) {
                issuesBlock.append("\n    suggestion:  ").append(issue.getSuggestion());
            }
            issuesBlock.append("\n");
        }

        String fileLine = (filePath == null || filePath.isBlank()) ? "" : "File: " + filePath + "\n";

        return """
                You are a senior software engineer. Your job is to FIX the listed issues
                in the source code below.

                STRICT RULES:
                - Address EVERY issue listed below. If you cannot fix one safely, leave it
                  alone and explain in "notes".
                - Preserve unrelated logic, formatting, structure, comments, and imports.
                - Make the MINIMUM changes necessary to fix the targeted issues.
                - Keep the public API stable (method signatures, class names) unless a fix
                  fundamentally requires a change.
                - Do not invent new libraries or dependencies. If a fix would require new
                  imports, add them; list any non-stdlib additions in "notes".
                - Do NOT add chatter, headers, banners, or trailing commentary inside the
                  fixed code.

                Language: %s
                %sIssues to fix (numbered):
                %s
                Respond with STRICT JSON matching this schema exactly. No markdown
                fences, no text before or after the JSON:

                {
                  "fixedCode": "string — the COMPLETE fixed source file, ready to save to disk",
                  "summary":   "string — one paragraph (2-4 sentences) describing the changes",
                  "appliedFixes": ["string — describe each fix you applied; map each to one of the numbered issues above"],
                  "notes":        ["string — caveats, partial fixes, anything the user should know"]
                }

                --- BEGIN CODE ---
                %s
                --- END CODE ---
                """.formatted(
                        language == null ? "Unknown" : language,
                        fileLine,
                        issuesBlock.toString(),
                        code
                );
    }
}
