package at.swimmesberger.bo2.profile.stash;

import at.swimmesberger.bo2.profile.stash.AssetLibrary.EncodedAsset;
import at.swimmesberger.bo2.profile.stash.AssetLibrary.LibraryType;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Translates between the index fields of a {@link DecodedSerial} and
 * human-readable asset names, both for inspecting items and for building
 * new serials (create) or modifying existing ones (edit).
 */
public final class ItemResolver {

    /** Part slot names by index, weapons: body ... title. */
    public static final String[] WEAPON_PART_SLOTS = {
            "body", "grip", "barrel", "sight", "stock", "element",
            "accessory1", "accessory2", "material", "prefix", "title"};

    /** Part slot names by index, non-weapon items (shields, grenades, COMs, relics). */
    public static final String[] ITEM_PART_SLOTS = {
            "alpha", "beta", "gamma", "delta", "epsilon", "zeta",
            "eta", "theta", "material", "prefix", "title"};

    /** Part value that empties a slot in {@link Edits#parts}. */
    public static final String NONE = "none";

    private final AssetLibrary library;

    public ItemResolver() {
        this(AssetLibrary.get());
    }

    ItemResolver(AssetLibrary library) {
        this.library = Objects.requireNonNull(library);
    }

    public static String[] partSlots(boolean isWeapon) {
        return (isWeapon ? WEAPON_PART_SLOTS : ITEM_PART_SLOTS).clone();
    }

    /** Index of a part slot name (case-insensitive), or -1 when unknown. */
    public static int partSlotIndex(boolean isWeapon, String slotName) {
        String[] slots = isWeapon ? WEAPON_PART_SLOTS : ITEM_PART_SLOTS;
        for (int i = 0; i < slots.length; i++) {
            if (slots[i].equalsIgnoreCase(slotName)) return i;
        }
        return -1;
    }

    // ── Inspection ────────────────────────────────────────────────────────────

    public ResolvedItem resolve(DecodedSerial serial) {
        LibraryType typeLibrary = serial.isWeapon ? LibraryType.WEAPON_TYPES : LibraryType.ITEM_TYPES;
        LibraryType partLibrary = serial.isWeapon ? LibraryType.WEAPON_PARTS : LibraryType.ITEM_PARTS;

        String type = resolveName(typeLibrary, serial.typeLib, serial.typeAsset, serial.set);
        String balance = resolveName(LibraryType.BALANCE_DEFS, serial.balanceLib, serial.balanceAsset, serial.set);
        String manufacturer = resolveName(LibraryType.MANUFACTURERS,
                serial.manufacturerLib, serial.manufacturerAsset, serial.set);

        String[] parts = new String[DecodedSerial.PART_COUNT];
        for (int i = 0; i < DecodedSerial.PART_COUNT; i++) {
            parts[i] = resolveName(partLibrary, serial.partLib[i], serial.partAsset[i], serial.set);
        }
        return new ResolvedItem(serial, type, balance, manufacturer, parts);
    }

    private String resolveName(LibraryType type, int lib, int asset, int setId) {
        if (library.isNone(type, lib, asset)) return null;
        String name = library.lookup(type, lib, asset, setId);
        return name != null ? name : "(unknown lib=" + lib + " asset=" + asset + ")";
    }

    // ── Creation ──────────────────────────────────────────────────────────────

    /** Everything needed to build a brand-new item serial from asset names. */
    public static final class ItemSpec {
        public boolean weapon;
        public String type;                // required
        public String balance;             // required
        public String manufacturer;        // optional; null = none
        /** Part slot index → asset path; unset slots stay empty. */
        public final Map<Integer, String> parts = new LinkedHashMap<>();
        public int grade;
        public int gameStage;
        public int seed;
    }

    /**
     * True when the type asset lives in the WeaponTypes library, false for
     * ItemTypes; throws when it exists in neither.
     */
    public boolean isWeaponType(String typeAssetPath) {
        if (library.tryEncode(LibraryType.WEAPON_TYPES, typeAssetPath) != null) return true;
        if (library.tryEncode(LibraryType.ITEM_TYPES, typeAssetPath) != null) return false;
        throw new IllegalArgumentException("Unknown type asset: " + typeAssetPath
                + " (search valid names with: bl2 stash assets weapon-types or item-types)");
    }

    public DecodedSerial buildSerial(ItemSpec spec) {
        LibraryType typeLibrary = spec.weapon ? LibraryType.WEAPON_TYPES : LibraryType.ITEM_TYPES;
        LibraryType partLibrary = spec.weapon ? LibraryType.WEAPON_PARTS : LibraryType.ITEM_PARTS;

        SetTracker tracker = new SetTracker();
        DecodedSerial.Builder builder = DecodedSerial.builder(spec.weapon);

        EncodedAsset type = library.encode(typeLibrary, spec.type);
        tracker.require(type.setId, "type " + spec.type);
        builder.type(type.lib, type.asset);

        EncodedAsset balance = library.encode(LibraryType.BALANCE_DEFS, spec.balance);
        tracker.require(balance.setId, "balance " + spec.balance);
        builder.balance(balance.lib, balance.asset);

        if (spec.manufacturer != null && !spec.manufacturer.equalsIgnoreCase(NONE)) {
            EncodedAsset manufacturer = library.encode(LibraryType.MANUFACTURERS, spec.manufacturer);
            tracker.require(manufacturer.setId, "manufacturer " + spec.manufacturer);
            builder.manufacturer(manufacturer.lib, manufacturer.asset);
        }

        for (Map.Entry<Integer, String> part : spec.parts.entrySet()) {
            if (part.getValue().equalsIgnoreCase(NONE)) continue;
            EncodedAsset encoded = library.encode(partLibrary, part.getValue());
            tracker.require(encoded.setId, "part " + part.getValue());
            builder.part(part.getKey(), encoded.lib, encoded.asset);
        }

        return builder
                .grade(spec.grade)
                .gameStage(spec.gameStage)
                .seed(spec.seed)
                .set(tracker.setId())
                .build();
    }

    // ── Editing ───────────────────────────────────────────────────────────────

    /** Changes to apply to an existing serial; null fields are left untouched. */
    public static final class Edits {
        public String type;
        public String balance;
        public String manufacturer;        // asset path or "none"
        /** Part slot index → asset path or "none". */
        public final Map<Integer, String> parts = new LinkedHashMap<>();
        public Integer grade;
        public Integer gameStage;
        public Integer seed;

        public boolean isEmpty() {
            return type == null && balance == null && manufacturer == null
                    && parts.isEmpty() && grade == null && gameStage == null && seed == null;
        }
    }

    public DecodedSerial applyEdits(DecodedSerial original, Edits edits) {
        boolean weapon = original.isWeapon;
        LibraryType typeLibrary = weapon ? LibraryType.WEAPON_TYPES : LibraryType.ITEM_TYPES;
        LibraryType partLibrary = weapon ? LibraryType.WEAPON_PARTS : LibraryType.ITEM_PARTS;

        DecodedSerial.Builder builder = original.toBuilder();
        SetTracker tracker = new SetTracker();

        // Fields that stay untouched pin the original set when they reference it
        if (edits.type == null) {
            pinIfSetReferenced(tracker, typeLibrary, original.typeLib, original.typeAsset, original.set, "type");
        }
        if (edits.balance == null) {
            pinIfSetReferenced(tracker, LibraryType.BALANCE_DEFS,
                    original.balanceLib, original.balanceAsset, original.set, "balance");
        }
        if (edits.manufacturer == null) {
            pinIfSetReferenced(tracker, LibraryType.MANUFACTURERS,
                    original.manufacturerLib, original.manufacturerAsset, original.set, "manufacturer");
        }
        for (int i = 0; i < DecodedSerial.PART_COUNT; i++) {
            if (!edits.parts.containsKey(i)) {
                pinIfSetReferenced(tracker, partLibrary,
                        original.partLib[i], original.partAsset[i], original.set,
                        partSlots(weapon)[i] + " part");
            }
        }

        if (edits.type != null) {
            EncodedAsset type = library.encode(typeLibrary, edits.type);
            tracker.require(type.setId, "type " + edits.type);
            builder.type(type.lib, type.asset);
        }
        if (edits.balance != null) {
            EncodedAsset balance = library.encode(LibraryType.BALANCE_DEFS, edits.balance);
            tracker.require(balance.setId, "balance " + edits.balance);
            builder.balance(balance.lib, balance.asset);
        }
        if (edits.manufacturer != null) {
            if (edits.manufacturer.equalsIgnoreCase(NONE)) {
                AssetLibrary.Config config = library.getConfig(LibraryType.MANUFACTURERS);
                builder.manufacturer(config.maxLib(), config.maxAsset());
            } else {
                EncodedAsset manufacturer = library.encode(LibraryType.MANUFACTURERS, edits.manufacturer);
                tracker.require(manufacturer.setId, "manufacturer " + edits.manufacturer);
                builder.manufacturer(manufacturer.lib, manufacturer.asset);
            }
        }
        for (Map.Entry<Integer, String> part : edits.parts.entrySet()) {
            if (part.getValue().equalsIgnoreCase(NONE)) {
                builder.noPart(part.getKey());
            } else {
                EncodedAsset encoded = library.encode(partLibrary, part.getValue());
                tracker.require(encoded.setId, "part " + part.getValue());
                builder.part(part.getKey(), encoded.lib, encoded.asset);
            }
        }

        if (edits.grade != null) builder.grade(edits.grade);
        if (edits.gameStage != null) builder.gameStage(edits.gameStage);
        if (edits.seed != null) builder.seed(edits.seed);

        return builder.set(tracker.setId()).build();
    }

    private void pinIfSetReferenced(SetTracker tracker, LibraryType type,
                                    int lib, int asset, int originalSet, String what) {
        if (library.isNone(type, lib, asset)) return;
        if ((lib & library.getConfig(type).useSetBit()) != 0) {
            tracker.require(originalSet, what);
        }
    }

    /**
     * Collects the asset-library set a serial must declare. Base-game assets
     * (set 0) impose nothing; all DLC assets must come from one single set
     * because the serial has only one set field.
     */
    static final class SetTracker {
        private int setId = 0;
        private String reason;

        void require(int set, String what) {
            if (set == 0 || set == setId) return;
            if (setId == 0) {
                setId = set;
                reason = what;
                return;
            }
            throw new IllegalArgumentException(
                    "Cannot combine assets from different DLC sets in one item: "
                            + reason + " needs set " + setId + " but " + what + " needs set " + set);
        }

        int setId() {
            return setId;
        }
    }
}
