package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Web 版（DopamineAssetFilter.java）と Android/Desktop 版（gradle/asset-excludes.gradle）の
 * 配信アセット除外リスト同期および、アトラス統合済み PNG の除外漏れを動的に検知するテスト（Issue #353）。
 */
public class AssetExclusionSyncTest {

    private static final String FILTER_JAVA_PATH = "html/src/com/nutomu/dopaminemall/gwt/DopamineAssetFilter.java";
    private static final String EXCLUDES_GRADLE_PATH = "gradle/asset-excludes.gradle";
    private static final String SPRITES_DIR_PATH = "android/assets/sprites2d";

    private static File resolveRepoRoot() {
        File cwd = new File(System.getProperty("user.dir"));
        if (new File(cwd, EXCLUDES_GRADLE_PATH).isFile()) {
            return cwd;
        }
        File parent = cwd.getParentFile();
        if (parent != null && new File(parent, EXCLUDES_GRADLE_PATH).isFile()) {
            return parent;
        }
        throw new IllegalStateException("Could not locate repository root from user.dir=" + cwd);
    }

    private static String readUtf8(File file) throws IOException {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } finally {
            br.close();
        }
        return sb.toString();
    }

    private static List<String> extractQuoted(String block, char quote) {
        List<String> result = new ArrayList<String>();
        Pattern p = Pattern.compile(Pattern.quote(String.valueOf(quote)) + "([^" + quote + "]+)" + Pattern.quote(String.valueOf(quote)));
        Matcher m = p.matcher(block);
        while (m.find()) {
            result.add(m.group(1));
        }
        return result;
    }

    private static Set<String> extractJavaArray(String text, String fieldName) {
        Pattern p = Pattern.compile(Pattern.quote(fieldName) + "\\s*=\\s*\\{([^}]+)\\}");
        Matcher m = p.matcher(text);
        assertTrue("Field not found in DopamineAssetFilter.java: " + fieldName, m.find());
        return new TreeSet<String>(extractQuoted(m.group(1), '"'));
    }

    private static Set<String> extractJavaSet(String text, String fieldName) {
        Pattern p = Pattern.compile(Pattern.quote(fieldName) + "\\s*=\\s*new HashSet<String>\\(Arrays\\.asList\\(([^;]+)\\)\\);");
        Matcher m = p.matcher(text);
        assertTrue("Set field not found in DopamineAssetFilter.java: " + fieldName, m.find());
        return new TreeSet<String>(extractQuoted(m.group(1), '"'));
    }

    private static Set<String> extractGradleList(String text, String varName) {
        Pattern p = Pattern.compile("def\\s+" + Pattern.quote(varName) + "\\s*=\\s*\\[([^\\]]+)\\]");
        Matcher m = p.matcher(text);
        assertTrue("List not found in asset-excludes.gradle: " + varName, m.find());
        return new TreeSet<String>(extractQuoted(m.group(1), '\''));
    }

    private static Set<String> normalizeGradleDirs(Set<String> rawDirs) {
        Set<String> normalized = new TreeSet<String>();
        for (String dir : rawDirs) {
            if (dir.endsWith("/**")) {
                normalized.add(dir.substring(0, dir.length() - 3));
            } else {
                normalized.add(dir);
            }
        }
        return normalized;
    }

    private static void parseAtlases(File spritesDir, Set<String> regions, Set<String> pageStems) throws IOException {
        File[] files = spritesDir.listFiles();
        assertTrue("sprites2d directory missing: " + spritesDir, files != null);
        for (File f : files) {
            if (!f.isFile() || !f.getName().endsWith(".atlas")) {
                continue;
            }
            String content = readUtf8(f);
            String[] lines = content.split("\n");
            for (String raw : lines) {
                String line = raw.replace("\r", "");
                if (line.isEmpty() || line.charAt(0) == ' ' || line.charAt(0) == '\t') {
                    continue;
                }
                if (line.indexOf(':') >= 0) {
                    continue;
                }
                String trimmed = line.trim();
                if (trimmed.endsWith(".png")) {
                    pageStems.add(trimmed.substring(0, trimmed.length() - 4));
                } else {
                    regions.add(trimmed);
                }
            }
        }
    }

    private static boolean isExcludedByLists(String stem, Set<String> chibiPrefixes,
                                             Set<String> legacyEnemies, Set<String> singleSprites) {
        if (singleSprites.contains(stem)) {
            return true;
        }
        if (stem.endsWith("_idle")) {
            return true;
        }
        for (String legacy : legacyEnemies) {
            if (stem.equals(legacy)) {
                return true;
            }
            if (stem.length() == legacy.length() + 2
                    && stem.startsWith(legacy)
                    && stem.charAt(legacy.length()) == '_') {
                char dirChar = stem.charAt(legacy.length() + 1);
                if (dirChar >= '0' && dirChar <= '7') {
                    return true;
                }
            }
        }
        for (String prefix : chibiPrefixes) {
            if (stem.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void webAndGradleExclusionListsAreSynchronized() throws IOException {
        File root = resolveRepoRoot();
        String javaText = readUtf8(new File(root, FILTER_JAVA_PATH));
        String gradleText = readUtf8(new File(root, EXCLUDES_GRADLE_PATH));

        assertEquals("PACKED_TILE_DIRS out of sync",
                extractJavaArray(javaText, "PACKED_TILE_DIRS"),
                normalizeGradleDirs(extractGradleList(gradleText, "packedTileDirs")));
        assertEquals("PACKED_CHIBI_PREFIXES out of sync",
                extractJavaArray(javaText, "PACKED_CHIBI_PREFIXES"),
                extractGradleList(gradleText, "packedChibiPrefixes"));
        assertEquals("PACKED_LEGACY_DIR_ENEMIES out of sync",
                extractJavaArray(javaText, "PACKED_LEGACY_DIR_ENEMIES"),
                extractGradleList(gradleText, "packedLegacyDirEnemies"));
        assertEquals("PACKED_SINGLE_SPRITES out of sync",
                extractJavaSet(javaText, "PACKED_SINGLE_SPRITES"),
                extractGradleList(gradleText, "packedSingleSprites"));
    }

    @Test
    public void allAtlasPackedDirectPngsAreExcluded() throws IOException {
        File root = resolveRepoRoot();
        String javaText = readUtf8(new File(root, FILTER_JAVA_PATH));
        Set<String> chibi = extractJavaArray(javaText, "PACKED_CHIBI_PREFIXES");
        Set<String> legacy = extractJavaArray(javaText, "PACKED_LEGACY_DIR_ENEMIES");
        Set<String> single = extractJavaSet(javaText, "PACKED_SINGLE_SPRITES");

        File spritesDir = new File(root, SPRITES_DIR_PATH);
        Set<String> regions = new HashSet<String>();
        Set<String> pageStems = new HashSet<String>();
        parseAtlases(spritesDir, regions, pageStems);

        List<String> leaked = new ArrayList<String>();
        File[] files = spritesDir.listFiles();
        assertTrue("sprites2d directory missing: " + spritesDir, files != null);
        for (File f : files) {
            if (!f.isFile() || !f.getName().endsWith(".png")) {
                continue;
            }
            String stem = f.getName().substring(0, f.getName().length() - 4);
            if (pageStems.contains(stem)) {
                continue;
            }
            if (regions.contains(stem) && !isExcludedByLists(stem, chibi, legacy, single)) {
                leaked.add(f.getName());
            }
        }
        Collections.sort(leaked);
        assertTrue("Atlas-packed PNGs missing from exclusion lists (" + leaked.size() + "): " + leaked,
                leaked.isEmpty());
    }

    @Test
    public void unpackedDirectPngsAreNotAccidentallyExcluded() throws IOException {
        File root = resolveRepoRoot();
        String javaText = readUtf8(new File(root, FILTER_JAVA_PATH));
        Set<String> chibi = extractJavaArray(javaText, "PACKED_CHIBI_PREFIXES");
        Set<String> legacy = extractJavaArray(javaText, "PACKED_LEGACY_DIR_ENEMIES");
        Set<String> single = extractJavaSet(javaText, "PACKED_SINGLE_SPRITES");

        File spritesDir = new File(root, SPRITES_DIR_PATH);
        Set<String> regions = new HashSet<String>();
        Set<String> pageStems = new HashSet<String>();
        parseAtlases(spritesDir, regions, pageStems);

        // Issue #760: unused legacy sprites are no longer packed, but their
        // source PNGs stay in sprites2d/ and must remain delivery-excluded.
        Set<String> intentionallyExcludedUnused = new HashSet<String>();
        for (String legacyName : legacy) {
            intentionallyExcludedUnused.add(legacyName);
            for (int dir = 0; dir < 8; dir++) {
                intentionallyExcludedUnused.add(legacyName + "_" + dir);
            }
        }
        intentionallyExcludedUnused.add("rabbit");
        intentionallyExcludedUnused.add("monkey");
        intentionallyExcludedUnused.add("manager");
        intentionallyExcludedUnused.add("archangel");

        File[] files = spritesDir.listFiles();
        assertTrue("sprites2d directory missing: " + spritesDir, files != null);
        for (File f : files) {
            if (!f.isFile() || !f.getName().endsWith(".png")) {
                continue;
            }
            String stem = f.getName().substring(0, f.getName().length() - 4);
            if (pageStems.contains(stem) || regions.contains(stem) || stem.endsWith("_idle")
                    || intentionallyExcludedUnused.contains(stem)) {
                continue;
            }
            assertFalse("Unpacked PNG is unexpectedly excluded: " + f.getName(),
                    isExcludedByLists(stem, chibi, legacy, single));
        }
    }
}
