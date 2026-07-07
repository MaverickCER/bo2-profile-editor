package at.swimmesberger.bo2.profile.stash;

import java.util.Arrays;
import java.util.zip.CRC32;

/**
 * Decrypts a raw BL2 item serial and unpacks its bit-packed fields.
 *
 * Algorithm (matches loot-midget/borderlands2 reference implementation):
 *   1. Read seed as big-endian signed int32 from serial[1:5].
 *   2. BogoDecrypt body (serial[5:]): XOR with LCG(seed>>5), then rotate-left by (seed&31).
 *   3. Verify folded-CRC32 checksum stored in body[0:2].
 *   4. Unpack body[2:] as LSB-first bit fields.
 */
public class SerialDecoder {

    // Bit widths: [set, type, balance, manufacturer, grade, gameStage, part×11]
    static final int[] ITEM_FIELD_BITS   = {8, 17, 20, 11, 7, 7,
            16, 16, 16, 16, 16, 16, 16, 16, 16, 16, 16};
    static final int[] WEAPON_FIELD_BITS = {8, 13, 20, 11, 7, 7,
            17, 17, 17, 17, 17, 17, 17, 17, 17, 17, 17};

    private static final int BALANCE_ASSET_BITS      = DecodedSerial.BALANCE_ASSET_BITS;
    private static final int MANUFACTURER_ASSET_BITS = DecodedSerial.MANUFACTURER_ASSET_BITS;
    private static final int ITEM_TYPE_ASSET_BITS    = DecodedSerial.TYPE_ITEM_ASSET_BITS;
    private static final int WEAPON_TYPE_ASSET_BITS  = DecodedSerial.TYPE_WEAPON_ASSET_BITS;
    private static final int ITEM_PART_ASSET_BITS    = DecodedSerial.PART_ITEM_ASSET_BITS;
    private static final int WEAPON_PART_ASSET_BITS  = DecodedSerial.PART_WEAPON_ASSET_BITS;
    private static final int PART_COUNT              = DecodedSerial.PART_COUNT;

    public DecodedSerial decode(byte[] serial) {
        return decode(serial, true);
    }

    /**
     * @param verifyChecksum pass false to decode serials with a broken checksum,
     *                       e.g. codes produced by buggy third-party generators
     */
    public DecodedSerial decode(byte[] serial, boolean verifyChecksum) {
        if (serial == null || serial.length < 5) {
            throw new IllegalArgumentException("Serial too short to decode (need ≥5 bytes)");
        }

        boolean isWeapon = (serial[0] & 0x80) != 0;
        int seed = readBigEndianInt32(serial, 1);

        byte[] body = bogoDecrypt(Arrays.copyOfRange(serial, 5, serial.length), seed);

        if (body.length < 2) {
            throw new IllegalArgumentException("Decrypted body too short to contain checksum");
        }
        if (verifyChecksum && !verifyChecksum(serial, body)) {
            int stored = storedChecksum(body);
            int computed = computeChecksum(serial, Arrays.copyOfRange(body, 2, body.length));
            throw new IllegalArgumentException(String.format(
                    "BL2 serial checksum mismatch (stored 0x%04X, expected 0x%04X) — the code was "
                            + "mangled in transit or made by a buggy generator.",
                    stored, computed));
        }

        byte[] data = Arrays.copyOfRange(body, 2, body.length);
        int[] fieldBits = isWeapon ? WEAPON_FIELD_BITS : ITEM_FIELD_BITS;
        int[] fields = unpackBits(data, fieldBits);

        int set = fields[0];

        int typeAssetBits = isWeapon ? WEAPON_TYPE_ASSET_BITS : ITEM_TYPE_ASSET_BITS;
        int typeRaw   = fields[1];
        int typeLib   = typeRaw >> typeAssetBits;
        int typeAsset = typeRaw & ((1 << typeAssetBits) - 1);

        int balanceRaw   = fields[2];
        int balanceLib   = balanceRaw >> BALANCE_ASSET_BITS;
        int balanceAsset = balanceRaw & ((1 << BALANCE_ASSET_BITS) - 1);

        int mfrRaw   = fields[3];
        int mfrLib   = mfrRaw >> MANUFACTURER_ASSET_BITS;
        int mfrAsset = mfrRaw & ((1 << MANUFACTURER_ASSET_BITS) - 1);

        int grade     = fields[4];
        int gameStage = fields[5];

        int partAssetBits = isWeapon ? WEAPON_PART_ASSET_BITS : ITEM_PART_ASSET_BITS;
        int[] partLib   = new int[PART_COUNT];
        int[] partAsset = new int[PART_COUNT];
        for (int i = 0; i < PART_COUNT; i++) {
            int raw = fields[6 + i];
            partLib[i]   = raw >> partAssetBits;
            partAsset[i] = raw & ((1 << partAssetBits) - 1);
        }

        return new DecodedSerial(
                isWeapon, seed, set,
                typeLib, typeAsset,
                balanceLib, balanceAsset,
                mfrLib, mfrAsset,
                grade, gameStage,
                partLib, partAsset,
                serial);
    }

    // ── BogoDecrypt ───────────────────────────────────────────────────────────

    static byte[] bogoDecrypt(byte[] body, int seed) {
        if (seed == 0) return body.clone();
        byte[] result = body.clone();

        // XOR pass: key starts at seed>>5 treated as unsigned 32-bit, advanced by LCG before each byte
        long xorKey = (seed >> 5) & 0xFFFFFFFFL;
        for (int i = 0; i < result.length; i++) {
            xorKey = (xorKey * 0x10A860C1L) % 0xFFFFFFFBL;
            result[i] ^= (byte) (xorKey & 0xFF);
        }

        // Rotate body left by (seed & 31): first (rotate) bytes move to the end
        int rotateBy = result.length > 0 ? (seed & 0x1F) % result.length : 0;
        if (rotateBy > 0) {
            int n = result.length - rotateBy;
            byte[] rotated = new byte[result.length];
            System.arraycopy(result, rotateBy, rotated, 0, n);
            System.arraycopy(result, 0, rotated, n, rotateBy);
            result = rotated;
        }
        return result;
    }

    // ── Checksum ──────────────────────────────────────────────────────────────

    static boolean verifyChecksum(byte[] serial, byte[] body) {
        return storedChecksum(body) == computeChecksum(serial, Arrays.copyOfRange(body, 2, body.length));
    }

    static int storedChecksum(byte[] body) {
        return ((body[0] & 0xFF) << 8) | (body[1] & 0xFF);
    }

    /**
     * Folded CRC32 over: serial[0:5] + [0xFF, 0xFF] + itemData padded to 33
     * bytes with 0xFF (33 = the maximum item data length; 5 + 2 + 33 = the
     * 40-byte serial maximum). Returns ((crc >> 16) ^ crc) & 0xFFFF.
     */
    static int computeChecksum(byte[] serial, byte[] itemData) {
        int paddedLength = Math.max(itemData.length, 33);
        byte[] input = new byte[5 + 2 + paddedLength];
        System.arraycopy(serial, 0, input, 0, 5);
        Arrays.fill(input, 5, input.length, (byte) 0xFF);
        System.arraycopy(itemData, 0, input, 7, itemData.length);

        CRC32 crc32 = new CRC32();
        crc32.update(input);
        long crc = crc32.getValue();
        return (int) (((crc >> 16) ^ crc) & 0xFFFF);
    }

    // ── LSB-first bit unpacking ───────────────────────────────────────────────

    static int[] unpackBits(byte[] data, int[] fieldBits) {
        int[] result = new int[fieldBits.length];
        int bitPos = 0;
        for (int f = 0; f < fieldBits.length; f++) {
            int value = 0;
            for (int b = 0; b < fieldBits[f]; b++) {
                int byteIdx = bitPos / 8;
                int bitIdx  = bitPos % 8;
                if (byteIdx < data.length) {
                    int bit = (data[byteIdx] >> bitIdx) & 1;
                    value |= (bit << b);
                }
                bitPos++;
            }
            result[f] = value;
        }
        return result;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static int readBigEndianInt32(byte[] data, int offset) {
        return ((data[offset]     & 0xFF) << 24)
             | ((data[offset + 1] & 0xFF) << 16)
             | ((data[offset + 2] & 0xFF) << 8)
             |  (data[offset + 3] & 0xFF);
    }
}
