package com.nutomu.dopaminemall;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #573: 床本体パスを通常床（tilesAtlas）と店内床（shopInteriorFloorAtlas）の
 * 2パスへ分離し、テクスチャ往復を削減しつつ描画結果不変を保つことを検証する単体テスト。
 */
public class FloorPassSeparationTest {

    @Test
    public void renderCallsTwoPassFloorMethodBeforeSlipperyOverlay() throws IOException {
        String src = readMallScreenSource();

        int floorPassIdx = src.indexOf("drawFloorBasePasses(x0, x1, y0, y1);");
        int slipperyIdx = src.indexOf("drawFloorSlipperyOverlay(x, y, floorVariant(x, y));", floorPassIdx);
        assertTrue("drawFloorBasePasses call not found in render()", floorPassIdx >= 0);
        assertTrue("drawFloorSlipperyOverlay should run after drawFloorBasePasses",
                slipperyIdx > floorPassIdx);
        assertFalse("legacy single-pass drawFloorBase call should be removed",
                src.contains("drawFloorBase(x, y, floorVariant(x, y));"));
    }

    @Test
    public void floorBasePassesSeparateRegularAndShopInteriorTexturesAndSkipEmptyPass()
            throws IOException {
        String src = readMallScreenSource();

        String body = extractMethodBody(src, "private void drawFloorBasePasses(int x0, int x1, int y0, int y1)");
        int skipIdx = body.indexOf("if (!hasShopInteriorFloor)");
        assertTrue("drawFloorBasePasses should skip pass 2 when no shop interior floor is visible",
                skipIdx >= 0);

        String pass1 = body.substring(0, skipIdx);
        String pass2 = body.substring(skipIdx);

        assertTrue("pass 1 should track hasShopInteriorFloor",
                pass1.contains("hasShopInteriorFloor = true;"));
        assertTrue("pass 1 should draw regular floor tiles",
                pass1.contains("drawRegularFloorBase("));
        assertFalse("pass 1 should not draw shop interior floor tiles",
                pass1.contains("drawShopInteriorFloorBase("));

        assertTrue("pass 2 should draw shop interior floor tiles",
                pass2.contains("drawShopInteriorFloorBase("));
        assertFalse("pass 2 should not draw regular floor tiles",
                pass2.contains("drawRegularFloorBase("));

        // テクスチャ参照が各ヘルパーに限定されていることを確認
        String regularBody = extractMethodBody(src,
                "private void drawRegularFloorBase(int x, int y, Floor.Tile t, int variant)");
        assertTrue("drawRegularFloorBase should use sprites.floorTexture",
                regularBody.contains("sprites.floorTexture("));
        assertFalse("drawRegularFloorBase should not use shopInteriorFloorTexture",
                regularBody.contains("sprites.shopInteriorFloorTexture("));

        String shopBody = extractMethodBody(src,
                "private void drawShopInteriorFloorBase(int x, int y, Floor.Tile t, int variant,");
        assertTrue("drawShopInteriorFloorBase should use sprites.shopInteriorFloorTexture",
                shopBody.contains("sprites.shopInteriorFloorTexture("));
        assertFalse("drawShopInteriorFloorBase should not use sprites.floorTexture",
                shopBody.contains("sprites.floorTexture("));
    }

    @Test
    public void floorBaseColorPreservesUnenteredDoorAndShopTintRules() throws IOException {
        String src = readMallScreenSource();
        String colorBody = extractMethodBody(src,
                "private void applyFloorBaseColor(int x, int y, Floor.Tile t, boolean isShopInterior,");

        int unenteredIdx = colorBody.indexOf("floor.isInUnenteredRoom(x, y)");
        int doorIdx = colorBody.indexOf("floor.doors[x][y]");
        int shopIdx = colorBody.indexOf("else if (isShopInterior)");
        int regularTintIdx = colorBody.indexOf("LowerMallStyle.floorTint(floor, floorNumber, zone)");

        assertTrue("unentered room shading should be checked first",
                unenteredIdx >= 0 && doorIdx > unenteredIdx);
        assertTrue("door tint should take precedence over shop interior neutral color",
                shopIdx > doorIdx);
        assertTrue("regular floor tint should be applied with pre-resolved zone",
                regularTintIdx > shopIdx);
    }

    @Test
    public void regularFloorBaseResolvesZoneOnceAndWallStyleAvoidsPerFrameArrayAlloc() throws IOException {
        String mallSrc = readMallScreenSource();
        String regularBody = extractMethodBody(mallSrc,
                "private void drawRegularFloorBase(int x, int y, Floor.Tile t, int variant)");
        int firstZoneCall = regularBody.indexOf("lowerMallStyleCache.floorZoneAt(");
        assertTrue("drawRegularFloorBase should read cached FloorZone once", firstZoneCall >= 0);
        assertTrue("drawRegularFloorBase should not read cached FloorZone more than once",
                regularBody.indexOf("lowerMallStyleCache.floorZoneAt(", firstZoneCall + 1) < 0);
        assertFalse("drawRegularFloorBase should not call resolveFloorZone directly per frame",
                regularBody.contains("LowerMallStyle.resolveFloorZone("));
        assertTrue("drawRegularFloorBase should pass pre-resolved zone to floorTextureKind",
                regularBody.contains("LowerMallStyle.floorTextureKind(floor, floorNumber, zone)"));
        assertTrue("drawRegularFloorBase should pass pre-resolved zone to applyFloorBaseColor",
                regularBody.contains("applyFloorBaseColor(x, y, t, false, zone)"));

        String styleSrc = readLowerMallStyleSource();
        String wallBody = extractMethodBody(styleSrc,
                "public static ShopInteriorStyle shopInteriorStyleForWall(");
        assertFalse("shopInteriorStyleForWall must not allocate int[] dx per call",
                wallBody.contains("int[] dx"));
        assertFalse("shopInteriorStyleForWall must not allocate int[] dy per call",
                wallBody.contains("int[] dy"));
        assertFalse("shopInteriorStyleForWall must not allocate arrays per call",
                wallBody.contains("new int["));
    }

    private static String readLowerMallStyleSource() throws IOException {
        File srcFile = new File("core/src/com/nutomu/dopaminemall/LowerMallStyle.java");
        if (!srcFile.exists()) {
            srcFile = new File("src/com/nutomu/dopaminemall/LowerMallStyle.java");
        }
        assertTrue("LowerMallStyle.java should be locatable for allocation verification", srcFile.exists());
        return new String(Files.readAllBytes(srcFile.toPath()), StandardCharsets.UTF_8);
    }

    private static String readMallScreenSource() throws IOException {
        File srcFile = new File("core/src/com/nutomu/dopaminemall/MallScreen.java");
        if (!srcFile.exists()) {
            srcFile = new File("src/com/nutomu/dopaminemall/MallScreen.java");
        }
        assertTrue("MallScreen.java should be locatable for pass-order verification", srcFile.exists());
        return new String(Files.readAllBytes(srcFile.toPath()), StandardCharsets.UTF_8);
    }

    private static String extractMethodBody(String src, String signature) {
        int start = src.indexOf(signature);
        assertTrue("method not found: " + signature, start >= 0);
        int braceStart = src.indexOf('{', start);
        assertTrue("opening brace not found: " + signature, braceStart >= 0);
        int depth = 0;
        for (int i = braceStart; i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return src.substring(braceStart, i + 1);
                }
            }
        }
        throw new AssertionError("unclosed method body: " + signature);
    }
}
