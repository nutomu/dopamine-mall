package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertTrue;

/**
 * プリベイク済みビットマップフォント（font16/24/32.fnt）の文字カバレッジ回帰テスト（Issue #164）。
 * core/src の Java ソース内「文字列リテラル」のみを対象とし、コメント内の漢字は除外する。
 */
public class FontGlyphCoverageTest {

    private static final String[] FONT_FILES = {
            "android/assets/fonts/font16.fnt",
            "android/assets/fonts/font24.fnt",
            "android/assets/fonts/font32.fnt"
    };

    private static final Pattern CHAR_ID_PATTERN = Pattern.compile("^char id=(\\d+)\\b");

    private static File resolveRepoRoot() {
        File cwd = new File(System.getProperty("user.dir"));
        if (new File(cwd, "android/assets/fonts/font24.fnt").isFile()) {
            return cwd;
        }
        File parent = cwd.getParentFile();
        if (parent != null && new File(parent, "android/assets/fonts/font24.fnt").isFile()) {
            return parent;
        }
        throw new IllegalStateException("Could not locate repository root from user.dir=" + cwd);
    }

    private static Set<Character> loadFontGlyphs(File fntFile) throws IOException {
        Set<Character> glyphs = new HashSet<Character>();
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(fntFile), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                Matcher m = CHAR_ID_PATTERN.matcher(line);
                if (m.find()) {
                    int codePoint = Integer.parseInt(m.group(1));
                    if (codePoint >= 0 && codePoint <= Character.MAX_VALUE) {
                        glyphs.add((char) codePoint);
                    }
                }
            }
        } finally {
            br.close();
        }
        return glyphs;
    }

    private static String readUtf8(File file) throws IOException {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
        try {
            char[] buf = new char[4096];
            int n;
            while ((n = br.read(buf)) != -1) {
                sb.append(buf, 0, n);
            }
        } finally {
            br.close();
        }
        return sb.toString();
    }

    /**
     * Java ソースからコメント（//, /* ... *&#47;）と文字リテラルをスキップし、
     * ダブルクォートで囲まれた文字列リテラルの中身だけを抽出する。
     */
    private static List<String> extractStringLiterals(String source) {
        List<String> literals = new ArrayList<String>();
        int len = source.length();
        int i = 0;
        while (i < len) {
            char c = source.charAt(i);
            if (c == '/' && i + 1 < len && source.charAt(i + 1) == '/') {
                i += 2;
                while (i < len && source.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && i + 1 < len && source.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < len && !(source.charAt(i) == '*' && source.charAt(i + 1) == '/')) {
                    i++;
                }
                i += 2;
            } else if (c == '\'') {
                i++;
                while (i < len) {
                    char ch = source.charAt(i++);
                    if (ch == '\\' && i < len) {
                        i++;
                    } else if (ch == '\'') {
                        break;
                    }
                }
            } else if (c == '"') {
                i++;
                StringBuilder lit = new StringBuilder();
                while (i < len) {
                    char ch = source.charAt(i++);
                    if (ch == '\\' && i < len) {
                        char esc = source.charAt(i++);
                        switch (esc) {
                            case 'n':
                                lit.append('\n');
                                break;
                            case 'r':
                                lit.append('\r');
                                break;
                            case 't':
                                lit.append('\t');
                                break;
                            case '"':
                                lit.append('"');
                                break;
                            case '\\':
                                lit.append('\\');
                                break;
                            case 'u':
                                if (i + 4 <= len) {
                                    String hex = source.substring(i, i + 4);
                                    try {
                                        lit.append((char) Integer.parseInt(hex, 16));
                                        i += 4;
                                    } catch (NumberFormatException ignored) {
                                        lit.append('u');
                                    }
                                }
                                break;
                            default:
                                lit.append(esc);
                                break;
                        }
                    } else if (ch == '"') {
                        break;
                    } else {
                        lit.append(ch);
                    }
                }
                literals.add(lit.toString());
            } else {
                i++;
            }
        }
        return literals;
    }

    @Test
    public void allCoreStringLiteralsAreCoveredByAllBitmapFonts() throws IOException {
        File root = resolveRepoRoot();
        File srcDir = new File(root, "core/src/com/nutomu/dopaminemall");
        File[] javaFiles = srcDir.listFiles();
        assertTrue("core/src directory should contain Java files",
                javaFiles != null && javaFiles.length > 0);
        Arrays.sort(javaFiles);

        List<String> failures = new ArrayList<String>();
        for (String fontRelPath : FONT_FILES) {
            File fontFile = new File(root, fontRelPath);
            Set<Character> glyphs = loadFontGlyphs(fontFile);
            assertTrue("Font file should contain glyphs: " + fontRelPath, glyphs.size() > 100);

            for (File javaFile : javaFiles) {
                if (!javaFile.getName().endsWith(".java")) {
                    continue;
                }
                String source = readUtf8(javaFile);
                List<String> literals = extractStringLiterals(source);
                for (String lit : literals) {
                    for (int idx = 0; idx < lit.length(); idx++) {
                        char ch = lit.charAt(idx);
                        if (ch > 127 && !glyphs.contains(ch)) {
                            failures.add(fontRelPath + " missing '" + ch + "' (U+"
                                    + Integer.toHexString(ch).toUpperCase() + ") in "
                                    + javaFile.getName() + ": \"" + lit + "\"");
                        }
                    }
                }
            }
        }
        assertTrue("Missing glyphs found:\n" + String.join("\n", failures), failures.isEmpty());
    }

    @Test
    public void cartMessagesHaveNoMissingGlyphs() throws IOException {
        File root = resolveRepoRoot();
        String[] keys = {"msg.cart_blocked", "msg.cart_destroy"};
        Localization.Language prev = Localization.getLanguage();
        try {
            Localization.setLanguage(Localization.Language.JAPANESE);
            for (String fontRelPath : FONT_FILES) {
                Set<Character> glyphs = loadFontGlyphs(new File(root, fontRelPath));
                for (String key : keys) {
                    String text = Localization.t(key);
                    boolean hasNonAscii = false;
                    for (int i = 0; i < text.length(); i++) {
                        char ch = text.charAt(i);
                        if (ch > 127) {
                            hasNonAscii = true;
                            assertTrue(fontRelPath + " missing '" + ch + "' in " + key + ": " + text,
                                    glyphs.contains(ch));
                        }
                    }
                    assertTrue("Expected Japanese text with non-ASCII characters for " + key
                            + " but got: " + text, hasNonAscii);
                }
            }
        } finally {
            Localization.setLanguage(prev);
        }
    }
}
