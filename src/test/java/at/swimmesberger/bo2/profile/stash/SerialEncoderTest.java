package at.swimmesberger.bo2.profile.stash;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SerialEncoderTest {

    // ── byte-identical round-trips on real serials ────────────────────────────

    @Test
    public void encode_decodedSham_reproducesOriginalBytes() {
        DecodedSerial decoded = new SerialDecoder().decode(SerialDecoderTest.SHAM_BYTES);
        assertArrayEquals(SerialDecoderTest.SHAM_BYTES, new SerialEncoder().encode(decoded));
    }

    @Test
    public void encode_decodedTattler_reproducesOriginalBytes() {
        DecodedSerial decoded = new SerialDecoder().decode(SerialDecoderTest.TATTLER_BYTES);
        assertArrayEquals(SerialDecoderTest.TATTLER_BYTES, new SerialEncoder().encode(decoded));
    }

    // ── seed changes ──────────────────────────────────────────────────────────

    @Test
    public void encode_negativeSeed_decodesToSameFields() {
        DecodedSerial original = new SerialDecoder().decode(SerialDecoderTest.SHAM_BYTES);
        DecodedSerial reseeded = original.toBuilder().seed(-2023406815).build();

        byte[] serial = new SerialEncoder().encode(reseeded);
        DecodedSerial decoded = new SerialDecoder().decode(serial);

        assertEquals(-2023406815, decoded.seed);
        assertEquals(original.isWeapon, decoded.isWeapon);
        assertEquals(original.set, decoded.set);
        assertEquals(original.typeLib, decoded.typeLib);
        assertEquals(original.typeAsset, decoded.typeAsset);
        assertEquals(original.balanceLib, decoded.balanceLib);
        assertEquals(original.balanceAsset, decoded.balanceAsset);
        assertEquals(original.manufacturerLib, decoded.manufacturerLib);
        assertEquals(original.manufacturerAsset, decoded.manufacturerAsset);
        assertEquals(original.grade, decoded.grade);
        assertEquals(original.gameStage, decoded.gameStage);
        assertArrayEquals(original.partLib, decoded.partLib);
        assertArrayEquals(original.partAsset, decoded.partAsset);
    }

    @Test
    public void encode_variousSeeds_alwaysDecodable() {
        DecodedSerial original = new SerialDecoder().decode(SerialDecoderTest.TATTLER_BYTES);
        int[] seeds = {1, -1, 31, 32, Integer.MAX_VALUE, Integer.MIN_VALUE, 0x12345678};
        for (int seed : seeds) {
            byte[] serial = new SerialEncoder().encode(original.toBuilder().seed(seed).build());
            DecodedSerial decoded = new SerialDecoder().decode(serial);
            assertEquals(seed, decoded.seed, "seed " + seed);
            assertEquals(original.balanceAsset, decoded.balanceAsset, "seed " + seed);
        }
    }

    // ── BogoEncrypt ───────────────────────────────────────────────────────────

    @Test
    public void bogoEncrypt_negativeSeed_matchesReferenceImplementation() {
        byte[] plain = new byte[33];
        for (int i = 0; i < plain.length; i++) plain[i] = (byte) (i + 1);
        byte[] encrypted = SerialEncoder.bogoEncrypt(plain, -2023406815);
        // Same reference vector as SerialDecoderTest
        assertArrayEquals(SerialDecoder.bogoDecrypt(encrypted, -2023406815), plain);
        assertArrayEquals(new byte[]{(byte) 0xE7, (byte) 0xCB, (byte) 0x8E},
                new byte[]{encrypted[0], encrypted[1], encrypted[2]});
    }

    @Test
    public void bogoEncrypt_roundTripsWithBogoDecrypt() {
        byte[] body = new byte[34];
        for (int i = 0; i < body.length; i++) body[i] = (byte) (i * 7 + 3);
        int[] seeds = {0, 1, -1, 12345, -987654321, Integer.MIN_VALUE};
        for (int seed : seeds) {
            byte[] encrypted = SerialEncoder.bogoEncrypt(body, seed);
            assertArrayEquals(body, SerialDecoder.bogoDecrypt(encrypted, seed), "seed " + seed);
        }
    }

    // ── bit packing ───────────────────────────────────────────────────────────

    @Test
    public void packBits_isInverseOfUnpackBits() {
        int[] fieldBits = SerialDecoder.WEAPON_FIELD_BITS;
        int[] fields = new int[fieldBits.length];
        for (int i = 0; i < fields.length; i++) {
            fields[i] = (i * 31 + 7) & ((1 << fieldBits[i]) - 1);
        }
        byte[] packed = SerialEncoder.packBits(fields, fieldBits);
        assertArrayEquals(fields, SerialDecoder.unpackBits(packed, fieldBits));
    }

    @Test
    public void packBits_padsTrailingBitsWithOnes() {
        // Weapon fields use 253 of 256 bits — the top 3 bits of the last byte are padding
        int[] fields = new int[SerialDecoder.WEAPON_FIELD_BITS.length];
        byte[] packed = SerialEncoder.packBits(fields, SerialDecoder.WEAPON_FIELD_BITS);
        assertEquals((byte) 0xE0, packed[packed.length - 1]);
    }

    // ── validation ────────────────────────────────────────────────────────────

    @Test
    public void encode_gradeOverflowing7Bits_throws() {
        DecodedSerial original = new SerialDecoder().decode(SerialDecoderTest.SHAM_BYTES);
        DecodedSerial broken = original.toBuilder().grade(200).build();
        assertThrows(IllegalArgumentException.class, () -> new SerialEncoder().encode(broken));
    }
}
