package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.Assert.assertTrue;

/**
 * core/src 配下の既知 GWT 非互換 API 使用を PR CI（:core:test）時点で検出する軽量回帰テスト（Issue #672）。
 * コメントおよび文字列・文字リテラルを除外した実コードに対して検査する。
 */
public class GwtCompatibilityTest {

    private static final class ForbiddenRule {
        final String label;
        final Pattern pattern;

        ForbiddenRule(String label, String regex) {
            this.label = label;
            this.pattern = Pattern.compile(regex);
        }
    }

    private static final List<ForbiddenRule> FORBIDDEN_RULES = Arrays.asList(
            new ForbiddenRule(".clone()", "\\.clone\\s*\\("),
            new ForbiddenRule("java.time", "\\bjava\\.time\\b"),
            new ForbiddenRule("String.format()", "\\bString\\.format\\s*\\("),
            new ForbiddenRule("java.lang.reflect", "\\bjava\\.lang\\.reflect\\b"),
            new ForbiddenRule("java.nio", "\\bjava\\.nio\\b"),
            new ForbiddenRule("java.io.File", "\\bjava\\.io\\.File\\b"),
            new ForbiddenRule("java.util.regex", "\\bjava\\.util\\.regex\\b"),
            new ForbiddenRule("Class.forName()", "\\bClass\\.forName\\s*\\(")
    );

    private static File resolveCoreSrcDir() {
        File cwd = new File(System.getProperty("user.dir"));
        File direct = new File(cwd, "core/src");
        if (direct.isDirectory()) {
            return direct;
        }
        File local = new File(cwd, "src");
        if (local.isDirectory() && new File(local, "com/nutomu/dopaminemall/FloorGenerator.java").isFile()) {
            return local;
        }
        File parent = cwd.getParentFile();
        if (parent != null) {
            File fromParent = new File(parent, "core/src");
            if (fromParent.isDirectory()) {
                return fromParent;
            }
        }
        throw new IllegalStateException("Could not locate core/src from user.dir=" + cwd);
    }

    private static void collectJavaFiles(File dir, List<File> out) {
        File[] children = dir.listFiles();
        if (children == null) {
            return;
        }
        Arrays.sort(children);
        for (File child : children) {
            if (child.isDirectory()) {
                collectJavaFiles(child, out);
            } else if (child.getName().endsWith(".java")) {
                out.add(child);
            }
        }
    }

    /**
     * 行番号を維持したまま、コメント（//, /* ... *&#47;）および文字列・文字リテラルの中身を空白へ置換する。
     */
    static String stripCommentsAndLiterals(String src) {
        StringBuilder sb = new StringBuilder(src.length());
        int n = src.length();
        int i = 0;
        while (i < n) {
            char c = src.charAt(i);
            char next = (i + 1 < n) ? src.charAt(i + 1) : '\0';
            if (c == '/' && next == '/') {
                sb.append("  ");
                i += 2;
                while (i < n && src.charAt(i) != '\n') {
                    sb.append(' ');
                    i++;
                }
            } else if (c == '/' && next == '*') {
                sb.append("  ");
                i += 2;
                while (i < n) {
                    char ch = src.charAt(i);
                    if (ch == '*' && i + 1 < n && src.charAt(i + 1) == '/') {
                        sb.append("  ");
                        i += 2;
                        break;
                    }
                    sb.append(ch == '\n' ? '\n' : ' ');
                    i++;
                }
            } else if (c == '"' || c == '\'') {
                char quote = c;
                sb.append(' ');
                i++;
                while (i < n) {
                    char ch = src.charAt(i);
                    if (ch == '\\' && i + 1 < n) {
                        sb.append("  ");
                        i += 2;
                        continue;
                    }
                    sb.append(ch == '\n' ? '\n' : ' ');
                    i++;
                    if (ch == quote) {
                        break;
                    }
                }
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    @Test
    public void coreSourcesAvoidKnownGwtIncompatibleApis() throws IOException {
        File coreSrc = resolveCoreSrcDir();
        List<File> javaFiles = new ArrayList<File>();
        collectJavaFiles(coreSrc, javaFiles);
        assertTrue("Expected Java files under " + coreSrc, javaFiles.size() >= 10);

        List<String> violations = new ArrayList<String>();
        for (File file : javaFiles) {
            String raw = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            String stripped = stripCommentsAndLiterals(raw);
            String[] lines = stripped.split("\n", -1);
            String rel = coreSrc.toURI().relativize(file.toURI()).getPath();
            for (int lineIdx = 0; lineIdx < lines.length; lineIdx++) {
                String line = lines[lineIdx];
                for (ForbiddenRule rule : FORBIDDEN_RULES) {
                    if (rule.pattern.matcher(line).find()) {
                        violations.add(rel + ":" + (lineIdx + 1) + " uses GWT-incompatible " + rule.label);
                    }
                }
            }
        }
        Collections.sort(violations);
        assertTrue("Found GWT-incompatible API usages in core/src:\n" + String.join("\n", violations),
                violations.isEmpty());
    }

    @Test
    public void stripCommentsAndLiteralsIgnoresCommentsAndStrings() {
        String sample = "// arr.clone()\n"
                + "/* java.time.Instant */\n"
                + "String s = \"foo.clone()\";\n"
                + "int x = 1;\n";
        String stripped = stripCommentsAndLiterals(sample);
        for (ForbiddenRule rule : FORBIDDEN_RULES) {
            assertTrue("Comment/literal should not trigger " + rule.label,
                    !rule.pattern.matcher(stripped).find());
        }
        assertTrue("Real code should remain intact", stripped.contains("int x = 1;"));
    }
}
