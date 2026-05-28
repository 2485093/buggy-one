package com.example.codereview.util;

import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class LanguageDetector {

    private static final Map<String, String> EXTENSION_MAP = Map.ofEntries(
            Map.entry("java", "Java"),
            Map.entry("kt", "Kotlin"),
            Map.entry("kts", "Kotlin"),
            Map.entry("py", "Python"),
            Map.entry("js", "JavaScript"),
            Map.entry("jsx", "JavaScript"),
            Map.entry("ts", "TypeScript"),
            Map.entry("tsx", "TypeScript"),
            Map.entry("go", "Go"),
            Map.entry("rs", "Rust"),
            Map.entry("rb", "Ruby"),
            Map.entry("php", "PHP"),
            Map.entry("cs", "C#"),
            Map.entry("c", "C"),
            Map.entry("h", "C"),
            Map.entry("cpp", "C++"),
            Map.entry("hpp", "C++"),
            Map.entry("cc", "C++"),
            Map.entry("swift", "Swift"),
            Map.entry("scala", "Scala"),
            Map.entry("sh", "Shell"),
            Map.entry("sql", "SQL"),
            Map.entry("html", "HTML"),
            Map.entry("css", "CSS"),
            Map.entry("yml", "YAML"),
            Map.entry("yaml", "YAML"),
            Map.entry("json", "JSON"),
            Map.entry("xml", "XML")
    );

    public String detectFromFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return null;
        }
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return null;
        }
        String ext = filename.substring(dot + 1).toLowerCase();
        return EXTENSION_MAP.get(ext);
    }

    public String detectFromContent(String code) {
        if (code == null || code.isBlank()) {
            return "Unknown";
        }
        String trimmed = code.stripLeading();
        if (trimmed.startsWith("package ") && trimmed.contains(";")) return "Java";
        if (trimmed.startsWith("#!") && trimmed.contains("python")) return "Python";
        if (trimmed.startsWith("import ") && trimmed.contains("from ")) return "Python";
        if (trimmed.contains("def ") && trimmed.contains(":\n")) return "Python";
        if (trimmed.contains("func ") && trimmed.contains("package ")) return "Go";
        if (trimmed.contains("fn ") && trimmed.contains("let mut")) return "Rust";
        if (trimmed.startsWith("<?php")) return "PHP";
        if (trimmed.contains("function ") || trimmed.contains("const ") || trimmed.contains("=>")) return "JavaScript";
        return "Unknown";
    }

    public String resolve(String hint, String filename, String code) {
        if (hint != null && !hint.isBlank()) {
            return hint;
        }
        String fromFile = detectFromFilename(filename);
        if (fromFile != null) {
            return fromFile;
        }
        return detectFromContent(code);
    }
}
