package at.swimmesberger.bo2.profile.stash;

import at.swimmesberger.bo2.profile.stash.AssetLibrary.EncodedAsset;
import at.swimmesberger.bo2.profile.stash.AssetLibrary.LibraryType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class AssetLibraryTest {

    private final AssetLibrary library = AssetLibrary.get();

    // ── configs ───────────────────────────────────────────────────────────────

    @Test
    public void get_loadsBundledLibrary() {
        assertNotNull(library);
    }

    @Test
    public void configs_matchAssetLibraryManagerBitLayout() {
        assertEquals(7, library.getConfig(LibraryType.WEAPON_TYPES).sublibraryBits);
        assertEquals(6, library.getConfig(LibraryType.WEAPON_TYPES).assetBits);
        assertEquals(6, library.getConfig(LibraryType.WEAPON_PARTS).sublibraryBits);
        assertEquals(11, library.getConfig(LibraryType.WEAPON_PARTS).assetBits);
        assertEquals(9, library.getConfig(LibraryType.ITEM_TYPES).sublibraryBits);
        assertEquals(8, library.getConfig(LibraryType.ITEM_TYPES).assetBits);
        assertEquals(6, library.getConfig(LibraryType.ITEM_PARTS).sublibraryBits);
        assertEquals(10, library.getConfig(LibraryType.ITEM_PARTS).assetBits);
        assertEquals(4, library.getConfig(LibraryType.MANUFACTURERS).sublibraryBits);
        assertEquals(7, library.getConfig(LibraryType.MANUFACTURERS).assetBits);
        assertEquals(10, library.getConfig(LibraryType.BALANCE_DEFS).sublibraryBits);
        assertEquals(10, library.getConfig(LibraryType.BALANCE_DEFS).assetBits);
    }

    // ── lookup / encode round-trip ────────────────────────────────────────────

    @Test
    public void encode_knownBaseGameManufacturer_returnsSetZero() {
        EncodedAsset encoded = library.encode(LibraryType.MANUFACTURERS, "GD_Manufacturers.Manufacturers.Dahl");
        assertEquals(0, encoded.setId);
        assertEquals(1, encoded.lib);
        assertEquals(2, encoded.asset);
    }

    @Test
    public void lookup_isInverseOfEncode_baseGame() {
        String name = "GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor";
        EncodedAsset encoded = library.encode(LibraryType.BALANCE_DEFS, name);
        assertEquals(name, library.lookup(LibraryType.BALANCE_DEFS, encoded.lib, encoded.asset, 0));
    }

    @Test
    public void encode_dlcAsset_requiresItsSetAndSetsUseSetBit() {
        String name = "GD_Orchid_RaidWeapons.SMG.Tattler.Orchid_Seraph_Tattler_Balance";
        EncodedAsset encoded = library.encode(LibraryType.BALANCE_DEFS, name);
        assertEquals(1, encoded.setId, "Tattler balance lives in the Captain Scarlett DLC set");
        assertTrue((encoded.lib & library.getConfig(LibraryType.BALANCE_DEFS).useSetBit()) != 0,
                "DLC assets must carry the use-set bit in their lib value");
        assertEquals(name, library.lookup(LibraryType.BALANCE_DEFS, encoded.lib, encoded.asset, encoded.setId));
    }

    @Test
    public void encode_isCaseInsensitive() {
        EncodedAsset expected = library.encode(LibraryType.MANUFACTURERS, "GD_Manufacturers.Manufacturers.Dahl");
        EncodedAsset actual = library.encode(LibraryType.MANUFACTURERS, "gd_manufacturers.manufacturers.dahl");
        assertEquals(expected.lib, actual.lib);
        assertEquals(expected.asset, actual.asset);
        assertEquals(expected.setId, actual.setId);
    }

    @Test
    public void encode_unknownAsset_throws() {
        assertThrows(IllegalArgumentException.class,
                () -> library.encode(LibraryType.MANUFACTURERS, "GD_Manufacturers.Manufacturers.DoesNotExist"));
    }

    @Test
    public void tryEncode_unknownAsset_returnsNull() {
        assertNull(library.tryEncode(LibraryType.WEAPON_TYPES, "No.Such.Asset"));
    }

    // ── none sentinel ─────────────────────────────────────────────────────────

    @Test
    public void isNone_allBitsSet_isTrue() {
        assertTrue(library.isNone(LibraryType.WEAPON_PARTS, 63, 2047));
        assertTrue(library.isNone(LibraryType.ITEM_PARTS, 63, 1023));
    }

    @Test
    public void isNone_realAsset_isFalse() {
        assertFalse(library.isNone(LibraryType.WEAPON_PARTS, 11, 136));
    }

    @Test
    public void lookup_noneSentinel_returnsNull() {
        assertNull(library.lookup(LibraryType.WEAPON_PARTS, 63, 2047, 0));
    }

    @Test
    public void lookup_outOfRangeIndices_returnsNull() {
        assertNull(library.lookup(LibraryType.MANUFACTURERS, 2, 9999, 0));
    }

    // ── search ────────────────────────────────────────────────────────────────

    @Test
    public void search_findsKnownAsset() {
        List<String> matches = library.search(LibraryType.BALANCE_DEFS, "emperor");
        assertTrue(matches.contains("GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor"),
                "expected the Emperor balance in " + matches);
    }

    @Test
    public void search_isCaseInsensitive() {
        assertEquals(library.search(LibraryType.MANUFACTURERS, "DAHL"),
                library.search(LibraryType.MANUFACTURERS, "dahl"));
    }

    @Test
    public void search_noMatches_returnsEmptyList() {
        assertTrue(library.search(LibraryType.MANUFACTURERS, "zzz-no-such-asset").isEmpty());
    }

    @Test
    public void search_nullFilter_returnsEverything() {
        assertFalse(library.search(LibraryType.MANUFACTURERS, null).isEmpty());
    }

    @Test
    public void search_multipleWords_matchAnywhereInPath() {
        // "shield" only appears in the package (GD_Shields), "body" in the part name
        List<String> matches = library.search(LibraryType.ITEM_PARTS, "shield body");
        assertTrue(matches.contains("GD_Shields.Body.Body5_Maliwan"),
                "expected base-game shield bodies in " + matches);
        assertTrue(matches.contains("GD_Orchid_RaidWeapons.Shield.Anshin.Orchid_Seraph_Anshin_Shield_Body"),
                "expected literal Shield_Body assets too");
    }

    @Test
    public void search_underscoresSeparateWordsLikeSpaces() {
        assertEquals(library.search(LibraryType.ITEM_PARTS, "shield body"),
                library.search(LibraryType.ITEM_PARTS, "Shield_body"));
    }

    @Test
    public void search_multiWordFilter_stillFindsExactNames() {
        // A full asset path used as the filter must always match itself
        String name = "GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor";
        assertTrue(library.search(LibraryType.BALANCE_DEFS, name).contains(name));
    }
}
