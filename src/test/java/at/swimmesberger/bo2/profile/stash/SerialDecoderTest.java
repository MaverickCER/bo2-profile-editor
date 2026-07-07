package at.swimmesberger.bo2.profile.stash;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

public class SerialDecoderTest {

    // Real lootlemon codes, decoded to raw serial bytes
    static final byte[] SHAM_BYTES    = Base64.getDecoder().decode("BwAAAADw4wATEVSgoxBarQGEBMQHRFXE/////////z9VxP9/WcQ=");
    static final byte[] TATTLER_BYTES = Base64.getDecoder().decode("hwAAAABpwgFA6AAAA6HVxmIhwVIBEAELC5YHLBJY/v+7AYTBMgHw");

    // A real-world broken code: perfectly sane item data (a level-72 Good Touch SMG)
    // but the generator wrote a wrong checksum (0x0161 stored, 0x6DFD required)
    static final byte[] BROKEN_GOODTOUCH_BYTES =
            Base64.getDecoder().decode("hwAAAAABYQBDaANBEIFErmIxweKMRQHLCpYGLBVY/v8fYynCco3l");

    // ── real serials ──────────────────────────────────────────────────────────

    @Test
    public void decode_sham_isItem() {
        DecodedSerial serial = new SerialDecoder().decode(SHAM_BYTES);
        assertFalse(serial.isWeapon);
    }

    @Test
    public void decode_sham_headerFields() {
        DecodedSerial serial = new SerialDecoder().decode(SHAM_BYTES);
        assertEquals(0, serial.seed);
        assertEquals(0, serial.set);
        assertEquals(90, serial.grade);
        assertEquals(90, serial.gameStage);
    }

    @Test
    public void decode_sham_emptyPartSlotsAreNoneSentinel() {
        DecodedSerial serial = new SerialDecoder().decode(SHAM_BYTES);
        // The Sham uses part slots alpha-delta, material and title; epsilon-theta and prefix are empty
        assertTrue(serial.isPartEmpty(4), "epsilon should be empty");
        assertTrue(serial.isPartEmpty(5), "zeta should be empty");
        assertTrue(serial.isPartEmpty(6), "eta should be empty");
        assertTrue(serial.isPartEmpty(7), "theta should be empty");
        assertTrue(serial.isPartEmpty(9), "prefix should be empty");
        assertFalse(serial.isPartEmpty(0), "alpha should hold a part");
        assertFalse(serial.isPartEmpty(10), "title should hold a part");
    }

    @Test
    public void decode_tattler_isWeapon() {
        DecodedSerial serial = new SerialDecoder().decode(TATTLER_BYTES);
        assertTrue(serial.isWeapon);
    }

    @Test
    public void decode_tattler_isDlcSet1() {
        DecodedSerial serial = new SerialDecoder().decode(TATTLER_BYTES);
        assertEquals(1, serial.set, "The Tattler is a Captain Scarlett DLC (set 1) item");
        assertEquals(90, serial.grade);
    }

    // ── validation ────────────────────────────────────────────────────────────

    @Test
    public void decode_tooShort_throws() {
        assertThrows(IllegalArgumentException.class,
                () -> new SerialDecoder().decode(new byte[]{0x07, 0, 0, 0}));
    }

    @Test
    public void decode_corruptedData_failsChecksum() {
        byte[] corrupted = SHAM_BYTES.clone();
        corrupted[20] ^= 0x55;
        assertThrows(IllegalArgumentException.class, () -> new SerialDecoder().decode(corrupted));
    }

    @Test
    public void decode_corruptedSeedBytes_failsChecksum() {
        byte[] corrupted = SHAM_BYTES.clone();
        corrupted[2] ^= 0x01; // seed participates in both decryption and checksum
        assertThrows(IllegalArgumentException.class, () -> new SerialDecoder().decode(corrupted));
    }

    // ── unverified decoding (broken third-party codes) ────────────────────────

    @Test
    public void decode_brokenChecksum_errorNamesBothChecksums() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new SerialDecoder().decode(BROKEN_GOODTOUCH_BYTES));
        assertTrue(e.getMessage().contains("0x0161"), e.getMessage());
        assertTrue(e.getMessage().contains("0x6DFD"), e.getMessage());
    }

    @Test
    public void decode_withoutVerification_readsBrokenSerial() {
        DecodedSerial serial = new SerialDecoder().decode(BROKEN_GOODTOUCH_BYTES, false);
        assertTrue(serial.isWeapon);
        assertEquals(72, serial.grade);
        assertEquals(72, serial.gameStage);
        assertEquals(0, serial.set);
    }

    @Test
    public void decode_withVerification_stillAcceptsValidSerial() {
        DecodedSerial strict = new SerialDecoder().decode(SHAM_BYTES, true);
        assertEquals(90, strict.grade);
    }

    // ── BogoDecrypt reference vector ──────────────────────────────────────────

    // Generated with the loot-midget/borderlands2 reference algorithm:
    // bogo_encrypt(bytes(range(1, 34)), seed) with seed = -2023406815 (0x87654321).
    // A negative seed exercises the unsigned initialization of the XOR key.
    private static final int SEED = -2023406815;
    private static final byte[] PLAIN = new byte[33];
    private static final byte[] ENCRYPTED = {
            (byte) 0xE7, (byte) 0xCB, (byte) 0x8E, (byte) 0x0F, (byte) 0x1D, (byte) 0x4D,
            (byte) 0x10, (byte) 0x6F, (byte) 0x6E, (byte) 0x61, (byte) 0xF4, (byte) 0x3E,
            (byte) 0x55, (byte) 0xEE, (byte) 0x3C, (byte) 0xC0, (byte) 0x05, (byte) 0xED,
            (byte) 0x97, (byte) 0x2F, (byte) 0x50, (byte) 0x89, (byte) 0xDB, (byte) 0xCF,
            (byte) 0x6E, (byte) 0xA4, (byte) 0x18, (byte) 0x3E, (byte) 0x85, (byte) 0x4F,
            (byte) 0xC9, (byte) 0xC0, (byte) 0xAF};

    static {
        for (int i = 0; i < PLAIN.length; i++) PLAIN[i] = (byte) (i + 1);
    }

    @Test
    public void bogoDecrypt_negativeSeed_matchesReferenceImplementation() {
        assertArrayEquals(PLAIN, SerialDecoder.bogoDecrypt(ENCRYPTED, SEED));
    }

    @Test
    public void bogoDecrypt_zeroSeed_isIdentity() {
        assertArrayEquals(PLAIN, SerialDecoder.bogoDecrypt(PLAIN, 0));
    }
}
