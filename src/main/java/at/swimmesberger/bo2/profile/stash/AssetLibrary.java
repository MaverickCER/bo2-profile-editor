package at.swimmesberger.bo2.profile.stash;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * BL2's Asset Library Manager mapping: resolves the (lib, asset) index pairs
 * stored in item serials to full asset paths like
 * "GD_Weap_SMG.A_Weapons.WT_SMG_Dahl", and back.
 *
 * Loaded from the bundled asset-library-manager.json (extracted from the game
 * data by Gibbed's tools). Set 0 is the base game; other sets are DLC packages.
 * The top bit of a serial's "lib" value selects between set 0 (bit clear) and
 * the serial's set field (bit set).
 */
public final class AssetLibrary {

    public enum LibraryType {
        WEAPON_TYPES("WeaponTypes"),
        WEAPON_PARTS("WeaponParts"),
        ITEM_TYPES("ItemTypes"),
        ITEM_PARTS("ItemParts"),
        MANUFACTURERS("Manufacturers"),
        BALANCE_DEFS("BalanceDefs");

        private final String jsonName;

        LibraryType(String jsonName) {
            this.jsonName = jsonName;
        }

        public String getJsonName() {
            return jsonName;
        }

        static LibraryType fromJsonName(String name) {
            for (LibraryType type : values()) {
                if (type.jsonName.equals(name)) return type;
            }
            return null;
        }
    }

    /** Bit-layout of one library type, from the "configs" section of the JSON. */
    public static final class Config {
        public final int sublibraryBits;
        public final int assetBits;

        Config(int sublibraryBits, int assetBits) {
            this.sublibraryBits = sublibraryBits;
            this.assetBits = assetBits;
        }

        /** Lib value with all bits set — combined with maxAsset() it is the "none" sentinel. */
        public int maxLib() {
            return (1 << sublibraryBits) - 1;
        }

        public int maxAsset() {
            return (1 << assetBits) - 1;
        }

        /** Bit inside the lib value that switches the lookup from set 0 to the serial's set. */
        int useSetBit() {
            return 1 << (sublibraryBits - 1);
        }
    }

    /** A (lib, asset) index pair plus the asset-library set it must be resolved against. */
    public static final class EncodedAsset {
        public final int lib;
        public final int asset;
        /** 0 for base-game assets; a DLC set id when the serial's set field must be this value. */
        public final int setId;

        EncodedAsset(int lib, int asset, int setId) {
            this.lib = lib;
            this.asset = asset;
            this.setId = setId;
        }
    }

    private static final class Sublibrary {
        final String packageName; // null for placeholder sublibraries without assets
        final List<String> assets;

        Sublibrary(String packageName, List<String> assets) {
            this.packageName = packageName;
            this.assets = assets;
        }
    }

    private final Map<LibraryType, Config> configs;
    // set id → library type → sublibraries; LinkedHashMap keeps set 0 first for encode()
    private final Map<Integer, Map<LibraryType, List<Sublibrary>>> setsById;

    private AssetLibrary(Map<LibraryType, Config> configs,
                         Map<Integer, Map<LibraryType, List<Sublibrary>>> setsById) {
        this.configs = configs;
        this.setsById = setsById;
    }

    private static final class Holder {
        static final AssetLibrary INSTANCE = load();
    }

    public static AssetLibrary get() {
        return Holder.INSTANCE;
    }

    public Config getConfig(LibraryType type) {
        return configs.get(type);
    }

    /** True when (lib, asset) is the all-bits-set "none"/empty-slot sentinel. */
    public boolean isNone(LibraryType type, int lib, int asset) {
        Config config = configs.get(type);
        return lib == config.maxLib() && asset == config.maxAsset();
    }

    /**
     * Resolve a (lib, asset) pair to its full asset path.
     *
     * @param setId the serial's set field, used when the lib value has the use-set bit
     * @return the asset path, or null when the pair is the "none" sentinel or does not
     *         resolve to a known asset
     */
    public String lookup(LibraryType type, int lib, int asset, int setId) {
        Config config = configs.get(type);
        if (isNone(type, lib, asset)) return null;

        boolean useSet = (lib & config.useSetBit()) != 0;
        int sublibraryIndex = lib & (config.useSetBit() - 1);

        Map<LibraryType, List<Sublibrary>> set = setsById.get(useSet ? setId : 0);
        if (set == null) return null;
        List<Sublibrary> sublibraries = set.get(type);
        if (sublibraries == null || sublibraryIndex >= sublibraries.size()) return null;

        Sublibrary sublibrary = sublibraries.get(sublibraryIndex);
        if (sublibrary.packageName == null || asset < 0 || asset >= sublibrary.assets.size()) return null;
        return sublibrary.packageName + "." + sublibrary.assets.get(asset);
    }

    /**
     * Find an asset by its full path (case-insensitive). Base game (set 0) is
     * searched first, then the DLC sets.
     *
     * @return the encoded pair, or null when no library contains the asset
     */
    public EncodedAsset tryEncode(LibraryType type, String assetPath) {
        Config config = configs.get(type);
        for (Map.Entry<Integer, Map<LibraryType, List<Sublibrary>>> setEntry : setsById.entrySet()) {
            int setId = setEntry.getKey();
            List<Sublibrary> sublibraries = setEntry.getValue().get(type);
            if (sublibraries == null) continue;
            for (int s = 0; s < sublibraries.size(); s++) {
                Sublibrary sublibrary = sublibraries.get(s);
                if (sublibrary.packageName == null) continue;
                int prefixLength = sublibrary.packageName.length() + 1;
                if (assetPath.length() <= prefixLength
                        || !assetPath.regionMatches(true, 0, sublibrary.packageName, 0, prefixLength - 1)
                        || assetPath.charAt(prefixLength - 1) != '.') {
                    continue;
                }
                for (int a = 0; a < sublibrary.assets.size(); a++) {
                    String asset = sublibrary.assets.get(a);
                    if (assetPath.length() == prefixLength + asset.length()
                            && assetPath.regionMatches(true, prefixLength, asset, 0, asset.length())) {
                        int lib = setId != 0 ? (s | config.useSetBit()) : s;
                        return new EncodedAsset(lib, a, setId);
                    }
                }
            }
        }
        return null;
    }

    /** Like {@link #tryEncode} but throws with a search hint when the asset is unknown. */
    public EncodedAsset encode(LibraryType type, String assetPath) {
        EncodedAsset encoded = tryEncode(type, assetPath);
        if (encoded == null) {
            throw new IllegalArgumentException(
                    "Unknown " + type.jsonName + " asset: " + assetPath
                            + " (search valid names with: bl2 stash assets)");
        }
        return encoded;
    }

    /**
     * All asset paths in a library matching a filter, across every set, sorted
     * and de-duplicated. The filter is split into words on spaces, dots and
     * underscores, and every word must appear somewhere in the path
     * (case-insensitive) — so "shield body" and "Shield_Body" both find
     * GD_Shields.Body.Body5_Maliwan, not just assets that contain the literal
     * string. A null/empty filter returns all assets.
     */
    public List<String> search(LibraryType type, String filter) {
        String[] terms = filter == null ? new String[0] : filter.toLowerCase().split("[\\s._]+");
        TreeSet<String> matches = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Map<LibraryType, List<Sublibrary>> set : setsById.values()) {
            List<Sublibrary> sublibraries = set.get(type);
            if (sublibraries == null) continue;
            for (Sublibrary sublibrary : sublibraries) {
                if (sublibrary.packageName == null) continue;
                for (String asset : sublibrary.assets) {
                    String full = sublibrary.packageName + "." + asset;
                    if (matchesAllTerms(full.toLowerCase(), terms)) {
                        matches.add(full);
                    }
                }
            }
        }
        return new ArrayList<>(matches);
    }

    private static boolean matchesAllTerms(String haystack, String[] terms) {
        for (String term : terms) {
            if (!term.isEmpty() && !haystack.contains(term)) return false;
        }
        return true;
    }

    // ── Loading ───────────────────────────────────────────────────────────────

    private static AssetLibrary load() {
        try (InputStream in = AssetLibrary.class.getResourceAsStream("asset-library-manager.json")) {
            if (in == null) {
                throw new IOException("Bundled asset-library-manager.json resource not found");
            }
            return parse(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to load the BL2 asset library", e);
        }
    }

    static AssetLibrary parse(InputStream in) throws IOException {
        Map<LibraryType, Config> configs = new EnumMap<>(LibraryType.class);
        Map<Integer, Map<LibraryType, List<Sublibrary>>> setsById = new LinkedHashMap<>();

        try (JsonParser parser = new JsonFactory().createParser(in)) {
            requireToken(parser.nextToken(), JsonToken.START_OBJECT);
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String field = parser.getCurrentName();
                parser.nextToken();
                if ("configs".equals(field)) {
                    parseConfigs(parser, configs);
                } else if ("sets".equals(field)) {
                    parseSets(parser, setsById);
                } else {
                    parser.skipChildren();
                }
            }
        }
        for (LibraryType type : LibraryType.values()) {
            if (!configs.containsKey(type)) {
                throw new IOException("Asset library JSON is missing the config for " + type.jsonName);
            }
        }
        if (!setsById.containsKey(0)) {
            throw new IOException("Asset library JSON is missing the base-game set 0");
        }
        checkFieldWidths(configs);
        return new AssetLibrary(configs, setsById);
    }

    /**
     * SerialDecoder/DecodedSerial hardcode the bit widths used to split a serial's
     * (lib, asset) fields, matching the widths this JSON was generated with. If the
     * JSON is ever regenerated with different widths, decoding would silently split
     * at the wrong bit and produce plausible-but-wrong items — so fail loudly here
     * instead.
     */
    private static void checkFieldWidths(Map<LibraryType, Config> configs) throws IOException {
        checkAssetBits(configs, LibraryType.WEAPON_TYPES, DecodedSerial.TYPE_WEAPON_ASSET_BITS);
        checkAssetBits(configs, LibraryType.ITEM_TYPES, DecodedSerial.TYPE_ITEM_ASSET_BITS);
        checkAssetBits(configs, LibraryType.WEAPON_PARTS, DecodedSerial.PART_WEAPON_ASSET_BITS);
        checkAssetBits(configs, LibraryType.ITEM_PARTS, DecodedSerial.PART_ITEM_ASSET_BITS);
        checkAssetBits(configs, LibraryType.MANUFACTURERS, DecodedSerial.MANUFACTURER_ASSET_BITS);
        checkAssetBits(configs, LibraryType.BALANCE_DEFS, DecodedSerial.BALANCE_ASSET_BITS);

        // DecodedSerial.Builder hardcodes the "no manufacturer" sentinel as (1 << 4) - 1.
        int manufacturerSublibraryBits = configs.get(LibraryType.MANUFACTURERS).sublibraryBits;
        if (manufacturerSublibraryBits != 4) {
            throw new IOException("Asset library JSON has " + manufacturerSublibraryBits
                    + " Manufacturers sublibrary bits, but DecodedSerial.Builder hardcodes 4");
        }

        // DecodedSerial.PART_LIB_BITS (the "no part" sentinel's lib width) is shared by both.
        checkSublibraryBits(configs, LibraryType.WEAPON_PARTS, DecodedSerial.PART_LIB_BITS);
        checkSublibraryBits(configs, LibraryType.ITEM_PARTS, DecodedSerial.PART_LIB_BITS);
    }

    private static void checkSublibraryBits(Map<LibraryType, Config> configs, LibraryType type, int expected)
            throws IOException {
        int actual = configs.get(type).sublibraryBits;
        if (actual != expected) {
            throw new IOException("Asset library JSON has " + actual + " sublibrary bits for " + type.jsonName
                    + ", but DecodedSerial.PART_LIB_BITS expects " + expected);
        }
    }

    private static void checkAssetBits(Map<LibraryType, Config> configs, LibraryType type, int expected)
            throws IOException {
        int actual = configs.get(type).assetBits;
        if (actual != expected) {
            throw new IOException("Asset library JSON has " + actual + " asset bits for " + type.jsonName
                    + ", but DecodedSerial expects " + expected);
        }
    }

    private static void parseConfigs(JsonParser parser, Map<LibraryType, Config> configs) throws IOException {
        requireToken(parser.currentToken(), JsonToken.START_OBJECT);
        while (parser.nextToken() != JsonToken.END_OBJECT) {
            LibraryType type = LibraryType.fromJsonName(parser.getCurrentName());
            requireToken(parser.nextToken(), JsonToken.START_OBJECT);
            int sublibraryBits = -1;
            int assetBits = -1;
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String field = parser.getCurrentName();
                parser.nextToken();
                if ("sublibrary_bits".equals(field)) {
                    sublibraryBits = parser.getIntValue();
                } else if ("asset_bits".equals(field)) {
                    assetBits = parser.getIntValue();
                } else {
                    parser.skipChildren();
                }
            }
            if (type != null) {
                if (sublibraryBits < 0 || assetBits < 0) {
                    throw new IOException("Incomplete asset library config for " + type.jsonName);
                }
                configs.put(type, new Config(sublibraryBits, assetBits));
            }
        }
    }

    private static void parseSets(JsonParser parser,
                                  Map<Integer, Map<LibraryType, List<Sublibrary>>> setsById) throws IOException {
        requireToken(parser.currentToken(), JsonToken.START_ARRAY);
        while (parser.nextToken() != JsonToken.END_ARRAY) {
            requireToken(parser.currentToken(), JsonToken.START_OBJECT);
            int id = -1;
            Map<LibraryType, List<Sublibrary>> libraries = new EnumMap<>(LibraryType.class);
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String field = parser.getCurrentName();
                parser.nextToken();
                if ("id".equals(field)) {
                    id = parser.getIntValue();
                } else if ("libraries".equals(field)) {
                    parseLibraries(parser, libraries);
                } else {
                    parser.skipChildren();
                }
            }
            if (id < 0) {
                throw new IOException("Asset library set without an id");
            }
            setsById.put(id, libraries);
        }
    }

    private static void parseLibraries(JsonParser parser,
                                       Map<LibraryType, List<Sublibrary>> libraries) throws IOException {
        requireToken(parser.currentToken(), JsonToken.START_OBJECT);
        while (parser.nextToken() != JsonToken.END_OBJECT) {
            LibraryType type = LibraryType.fromJsonName(parser.getCurrentName());
            requireToken(parser.nextToken(), JsonToken.START_OBJECT);
            List<Sublibrary> sublibraries = new ArrayList<>();
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String field = parser.getCurrentName();
                parser.nextToken();
                if ("sublibraries".equals(field)) {
                    parseSublibraries(parser, sublibraries);
                } else {
                    parser.skipChildren();
                }
            }
            if (type != null) {
                libraries.put(type, sublibraries);
            }
        }
    }

    private static void parseSublibraries(JsonParser parser, List<Sublibrary> sublibraries) throws IOException {
        requireToken(parser.currentToken(), JsonToken.START_ARRAY);
        while (parser.nextToken() != JsonToken.END_ARRAY) {
            requireToken(parser.currentToken(), JsonToken.START_OBJECT);
            String packageName = null;
            List<String> assets = new ArrayList<>();
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                String field = parser.getCurrentName();
                parser.nextToken();
                if ("package".equals(field)) {
                    packageName = parser.getValueAsString();
                } else if ("assets".equals(field)) {
                    requireToken(parser.currentToken(), JsonToken.START_ARRAY);
                    while (parser.nextToken() != JsonToken.END_ARRAY) {
                        assets.add(parser.getValueAsString());
                    }
                } else {
                    parser.skipChildren();
                }
            }
            sublibraries.add(new Sublibrary(packageName, Collections.unmodifiableList(assets)));
        }
    }

    private static void requireToken(JsonToken actual, JsonToken expected) throws IOException {
        if (actual != expected) {
            throw new IOException("Invalid asset library JSON: expected " + expected + " but found " + actual);
        }
    }
}
