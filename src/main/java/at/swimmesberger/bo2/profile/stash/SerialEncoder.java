package at.swimmesberger.bo2.profile.stash;

/**
 * Packs a DecodedSerial back into raw BL2 serial bytes — the exact inverse of
 * {@link SerialDecoder}: pack LSB-first bit fields, prepend the folded-CRC32
 * checksum, BogoEncrypt the body, and prepend the version byte + big-endian seed.
 *
 * Re-encoding an unmodified DecodedSerial with the same seed reproduces the
 * original serial byte-for-byte.
 */
public class SerialEncoder {

    public byte[] encode(DecodedSerial item) {
        int[] fieldBits = item.isWeapon ? SerialDecoder.WEAPON_FIELD_BITS : SerialDecoder.ITEM_FIELD_BITS;
        int typeAssetBits = item.isWeapon ? DecodedSerial.TYPE_WEAPON_ASSET_BITS : DecodedSerial.TYPE_ITEM_ASSET_BITS;
        int partAssetBits = item.isWeapon ? DecodedSerial.PART_WEAPON_ASSET_BITS : DecodedSerial.PART_ITEM_ASSET_BITS;

        int[] fields = new int[fieldBits.length];
        fields[0] = item.set;
        fields[1] = (item.typeLib << typeAssetBits) | item.typeAsset;
        fields[2] = (item.balanceLib << DecodedSerial.BALANCE_ASSET_BITS) | item.balanceAsset;
        fields[3] = (item.manufacturerLib << DecodedSerial.MANUFACTURER_ASSET_BITS) | item.manufacturerAsset;
        fields[4] = item.grade;
        fields[5] = item.gameStage;
        for (int i = 0; i < DecodedSerial.PART_COUNT; i++) {
            fields[6 + i] = (item.partLib[i] << partAssetBits) | item.partAsset[i];
        }
        for (int f = 0; f < fields.length; f++) {
            if (fields[f] < 0 || fields[f] >= (1 << fieldBits[f])) {
                throw new IllegalArgumentException(
                        "Serial field " + f + " value " + fields[f] + " does not fit in " + fieldBits[f] + " bits");
            }
        }

        byte[] data = packBits(fields, fieldBits);

        byte[] serial = new byte[5 + 2 + data.length];
        serial[0] = (byte) ((item.isWeapon ? 0x80 : 0x00) | 0x07);
        writeBigEndianInt32(serial, 1, item.seed);

        int checksum = SerialDecoder.computeChecksum(serial, data);
        byte[] body = new byte[2 + data.length];
        body[0] = (byte) (checksum >> 8);
        body[1] = (byte) checksum;
        System.arraycopy(data, 0, body, 2, data.length);

        byte[] encrypted = bogoEncrypt(body, item.seed);
        System.arraycopy(encrypted, 0, serial, 5, encrypted.length);
        return serial;
    }

    // ── BogoEncrypt ───────────────────────────────────────────────────────────

    /** Inverse of {@link SerialDecoder#bogoDecrypt}: rotate right by (seed & 31), then XOR. */
    static byte[] bogoEncrypt(byte[] body, int seed) {
        if (seed == 0) return body.clone();
        byte[] result = body.clone();

        // Rotate body right by (seed & 31): last (rotate) bytes move to the front
        int rotateBy = result.length > 0 ? (seed & 0x1F) % result.length : 0;
        if (rotateBy > 0) {
            int n = result.length - rotateBy;
            byte[] rotated = new byte[result.length];
            System.arraycopy(result, n, rotated, 0, rotateBy);
            System.arraycopy(result, 0, rotated, rotateBy, n);
            result = rotated;
        }

        // Same LCG key stream as the decoder; XOR is its own inverse
        long xorKey = (seed >> 5) & 0xFFFFFFFFL;
        for (int i = 0; i < result.length; i++) {
            xorKey = (xorKey * 0x10A860C1L) % 0xFFFFFFFBL;
            result[i] ^= (byte) (xorKey & 0xFF);
        }
        return result;
    }

    // ── LSB-first bit packing ─────────────────────────────────────────────────

    static byte[] packBits(int[] fields, int[] fieldBits) {
        int totalBits = 0;
        for (int bits : fieldBits) totalBits += bits;
        byte[] data = new byte[(totalBits + 7) / 8];

        int bitPos = 0;
        for (int f = 0; f < fields.length; f++) {
            for (int b = 0; b < fieldBits[f]; b++) {
                if (((fields[f] >> b) & 1) != 0) {
                    data[bitPos / 8] |= (byte) (1 << (bitPos % 8));
                }
                bitPos++;
            }
        }
        // The game sets the unused trailing bits of the last byte to 1
        if (totalBits % 8 != 0) {
            data[data.length - 1] |= (byte) (0xFF << (totalBits % 8));
        }
        return data;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static void writeBigEndianInt32(byte[] data, int offset, int value) {
        data[offset]     = (byte) (value >> 24);
        data[offset + 1] = (byte) (value >> 16);
        data[offset + 2] = (byte) (value >> 8);
        data[offset + 3] = (byte) value;
    }
}
