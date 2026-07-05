package at.swimmesberger.bo2.profile.stash;

/**
 * All fields extracted from a decrypted BL2 item serial.
 *
 * Every "lib" value is a sublibrary index into the Asset Library Manager;
 * every "asset" value is an index within that sublibrary's assets array.
 *
 * parts* arrays always have length 11 (the game's fixed part-slot count).
 * A (lib=63, asset=max) pair conventionally means "no part" (empty slot).
 */
public final class DecodedSerial {

    // Field widths in bits from the Asset Library Manager configs
    public static final int BALANCE_ASSET_BITS      = 10;
    public static final int TYPE_ITEM_ASSET_BITS    = 8;
    public static final int TYPE_WEAPON_ASSET_BITS  = 6;
    public static final int MANUFACTURER_ASSET_BITS = 7;
    public static final int PART_ITEM_ASSET_BITS    = 10;
    public static final int PART_WEAPON_ASSET_BITS  = 11;

    public static final int PART_COUNT = 11;

    public final boolean isWeapon;
    public final int     seed;
    public final int     set;

    public final int typeLib;
    public final int typeAsset;

    public final int balanceLib;
    public final int balanceAsset;

    public final int manufacturerLib;
    public final int manufacturerAsset;

    public final int grade;
    public final int gameStage;

    public final int[] partLib;   // length 11
    public final int[] partAsset; // length 11

    // The original raw serial bytes (for re-encoding after edits)
    public final byte[] rawSerial;

    public DecodedSerial(
            boolean isWeapon, int seed, int set,
            int typeLib, int typeAsset,
            int balanceLib, int balanceAsset,
            int manufacturerLib, int manufacturerAsset,
            int grade, int gameStage,
            int[] partLib, int[] partAsset,
            byte[] rawSerial) {
        this.isWeapon        = isWeapon;
        this.seed            = seed;
        this.set             = set;
        this.typeLib         = typeLib;
        this.typeAsset       = typeAsset;
        this.balanceLib      = balanceLib;
        this.balanceAsset    = balanceAsset;
        this.manufacturerLib = manufacturerLib;
        this.manufacturerAsset = manufacturerAsset;
        this.grade           = grade;
        this.gameStage       = gameStage;
        this.partLib         = partLib.clone();
        this.partAsset       = partAsset.clone();
        this.rawSerial       = rawSerial.clone();
    }

    /** Bit width of the sublibrary ("lib") portion of a part field — 6 bits for both weapons and items. */
    public static final int PART_LIB_BITS = 6;

    /** The lib value of the "no part" sentinel (all 6 lib bits set). */
    public static final int NO_PART_LIB = (1 << PART_LIB_BITS) - 1;

    /** The asset value of the "no part" sentinel for the given serial kind (all asset bits set). */
    public static int noPartAsset(boolean isWeapon) {
        return (1 << (isWeapon ? PART_WEAPON_ASSET_BITS : PART_ITEM_ASSET_BITS)) - 1;
    }

    /** True when part slot {@code index} holds the "no part" sentinel. */
    public boolean isPartEmpty(int index) {
        return partLib[index] == NO_PART_LIB && partAsset[index] == noPartAsset(isWeapon);
    }

    public Builder toBuilder() {
        Builder builder = new Builder(isWeapon);
        builder.seed = seed;
        builder.set = set;
        builder.typeLib = typeLib;
        builder.typeAsset = typeAsset;
        builder.balanceLib = balanceLib;
        builder.balanceAsset = balanceAsset;
        builder.manufacturerLib = manufacturerLib;
        builder.manufacturerAsset = manufacturerAsset;
        builder.grade = grade;
        builder.gameStage = gameStage;
        builder.partLib = partLib.clone();
        builder.partAsset = partAsset.clone();
        return builder;
    }

    /** New builder with all part slots empty; type/balance/manufacturer must be set before build(). */
    public static Builder builder(boolean isWeapon) {
        return new Builder(isWeapon);
    }

    public static final class Builder {
        private final boolean isWeapon;
        private int seed;
        private int set;
        private int typeLib = -1;
        private int typeAsset = -1;
        private int balanceLib = -1;
        private int balanceAsset = -1;
        private int manufacturerLib;
        private int manufacturerAsset;
        private int grade;
        private int gameStage;
        private int[] partLib;
        private int[] partAsset;

        private Builder(boolean isWeapon) {
            this.isWeapon = isWeapon;
            this.partLib = new int[PART_COUNT];
            this.partAsset = new int[PART_COUNT];
            // manufacturer defaults to the "none" sentinel (all 4 lib bits + all 7 asset bits set)
            this.manufacturerLib = (1 << 4) - 1;
            this.manufacturerAsset = (1 << MANUFACTURER_ASSET_BITS) - 1;
            for (int i = 0; i < PART_COUNT; i++) {
                this.partLib[i] = NO_PART_LIB;
                this.partAsset[i] = noPartAsset(isWeapon);
            }
        }

        public Builder seed(int seed) { this.seed = seed; return this; }
        public Builder set(int set) { this.set = set; return this; }
        public Builder type(int lib, int asset) { this.typeLib = lib; this.typeAsset = asset; return this; }
        public Builder balance(int lib, int asset) { this.balanceLib = lib; this.balanceAsset = asset; return this; }
        public Builder manufacturer(int lib, int asset) { this.manufacturerLib = lib; this.manufacturerAsset = asset; return this; }
        public Builder grade(int grade) { this.grade = grade; return this; }
        public Builder gameStage(int gameStage) { this.gameStage = gameStage; return this; }

        public Builder part(int index, int lib, int asset) {
            this.partLib[index] = lib;
            this.partAsset[index] = asset;
            return this;
        }

        public Builder noPart(int index) {
            return part(index, NO_PART_LIB, noPartAsset(isWeapon));
        }

        public DecodedSerial build() {
            if (typeLib < 0 || balanceLib < 0) {
                throw new IllegalStateException("type and balance must be set before build()");
            }
            return new DecodedSerial(isWeapon, seed, set,
                    typeLib, typeAsset, balanceLib, balanceAsset,
                    manufacturerLib, manufacturerAsset,
                    grade, gameStage, partLib, partAsset, new byte[0]);
        }
    }
}
