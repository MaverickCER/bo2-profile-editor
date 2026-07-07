package at.swimmesberger.bo2.profile.cli;

import at.swimmesberger.bo2.profile.ProfileEntries;
import at.swimmesberger.bo2.profile.entity.ProfileDataHandler;
import at.swimmesberger.bo2.profile.stash.DecodedSerial;
import at.swimmesberger.bo2.profile.stash.GibbedCodec;
import at.swimmesberger.bo2.profile.stash.SerialDecoder;
import at.swimmesberger.bo2.profile.stash.StashConverter;
import at.swimmesberger.bo2.profile.stash.StashSlot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Tests for the item-level stash subcommands: inspect, create, edit, assets. */
public class StashItemCommandsTest {

    // Real lootlemon codes
    private static final String SHAM_CODE    = "BL2(BwAAAADw4wATEVSgoxBarQGEBMQHRFXE/////////z9VxP9/WcQ=)";
    private static final String TATTLER_CODE = "BL2(hwAAAABpwgFA6AAAA6HVxmIhwVIBEAELC5YHLBJY/v+7AYTBMgHw)";

    // A level-72 Good Touch SMG whose generator wrote a wrong checksum — sane data, invalid code
    private static final String BROKEN_CODE  = "BL2(hwAAAAABYQBDaANBEIFErmIxweKMRQHLCpYGLBVY/v8fYynCco3l)";

    // ── helpers ───────────────────────────────────────────────────────────────

    private Path copyProfile1(Path dir) throws Exception {
        Path dest = dir.resolve("profile.bin");
        try (InputStream in = getClass().getResourceAsStream(
                "/at/swimmesberger/bo2/profile/profile1.bin")) {
            assertNotNull(in, "profile1.bin not found in test resources");
            Files.copy(in, dest);
        }
        return dest;
    }

    private String captureOut(Runnable action) {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        PrintStream prev = System.out;
        System.setOut(new PrintStream(buf));
        try {
            action.run();
        } finally {
            System.setOut(prev);
        }
        return buf.toString();
    }

    private int runInspect(String... args) {
        StashInspectCommand cmd = new StashInspectCommand();
        new CommandLine(cmd).parseArgs(args);
        return cmd.call();
    }

    private int runCreate(String... args) {
        StashCreateCommand cmd = new StashCreateCommand();
        new CommandLine(cmd).parseArgs(args);
        return cmd.call();
    }

    private int runEdit(String... args) {
        StashEditCommand cmd = new StashEditCommand();
        new CommandLine(cmd).parseArgs(args);
        return cmd.call();
    }

    private int runAssets(String... args) {
        StashAssetsCommand cmd = new StashAssetsCommand();
        new CommandLine(cmd).parseArgs(args);
        return cmd.call();
    }

    private int runAdd(String... args) throws Exception {
        StashCommand.AddCommand cmd = new StashCommand.AddCommand();
        new CommandLine(cmd).parseArgs(args);
        return cmd.call();
    }

    private int runSet(String... args) throws Exception {
        StashCommand.SetItemCommand cmd = new StashCommand.SetItemCommand();
        new CommandLine(cmd).parseArgs(args);
        return cmd.call();
    }

    private String firstCodeLine(String out) {
        return out.lines().filter(l -> l.startsWith("BL2(") || l.contains("BL2("))
                .findFirst().orElseThrow(() -> new AssertionError("no BL2 code in output: " + out));
    }

    private DecodedSerial decodeCodeLine(String line) {
        String code = line.substring(line.indexOf("BL2("));
        return new SerialDecoder().decode(new GibbedCodec().decode(code.trim()));
    }

    // ── inspect ───────────────────────────────────────────────────────────────

    @Test
    public void inspect_code_showsResolvedNames() {
        String[] result = {null};
        String out = captureOut(() -> result[0] = String.valueOf(runInspect(SHAM_CODE)));
        assertEquals("0", result[0]);
        assertTrue(out.contains("GD_Shields.A_Item.Shield_Absorption_05_LegendaryNormal"), out);
        assertTrue(out.contains("GD_Manufacturers.Manufacturers.Vladof"), out);
        assertTrue(out.contains("Level:         90"), out);
        assertTrue(out.contains("Kind:          Item"), out);
    }

    @Test
    public void inspect_weaponCode_showsWeaponSlotNames() {
        String out = captureOut(() -> runInspect(TATTLER_CODE));
        assertTrue(out.contains("barrel"), out);
        assertTrue(out.contains("GD_Orchid_RaidWeapons.SMG.Tattler.Orchid_Seraph_Tattler_Barrel"), out);
    }

    @Test
    public void inspect_slot_showsItem(@TempDir Path dir) throws Exception {
        Path profile = copyProfile1(dir);
        runAdd(SHAM_CODE, "-f", profile.toString());
        ProfileDataCache.invalidate(profile);

        String out = captureOut(() -> runInspect("1", "-f", profile.toString()));
        assertTrue(out.contains("GD_Manufacturers.Manufacturers.Vladof"), out);
        assertTrue(out.contains("Code:          " + SHAM_CODE), out);
    }

    @Test
    public void inspect_emptySlot_fails(@TempDir Path dir) throws Exception {
        Path profile = copyProfile1(dir);
        assertTrue(runInspect("1", "-f", profile.toString()) < 0);
    }

    @Test
    public void inspect_garbageArgument_fails() {
        assertTrue(runInspect("not-a-slot-or-code") < 0);
    }

    // ── create ────────────────────────────────────────────────────────────────

    @Test
    public void create_weapon_printsDecodableCode() {
        String out = captureOut(() -> runCreate(
                "--type", "GD_Weap_SMG.A_Weapons.WT_SMG_Dahl",
                "--balance", "GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor",
                "--manufacturer", "GD_Manufacturers.Manufacturers.Dahl",
                "--level", "80",
                "--part", "body=GD_Weap_SMG.Body.SMG_Body_Dahl",
                "--seed", "4242"));
        DecodedSerial serial = decodeCodeLine(firstCodeLine(out));
        assertTrue(serial.isWeapon);
        assertEquals(80, serial.grade);
        assertEquals(80, serial.gameStage);
        assertEquals(4242, serial.seed);
    }

    @Test
    public void create_shield_isItemSerial() {
        String out = captureOut(() -> runCreate(
                "--type", "GD_Shields.A_Item.Shield_Absorption_05_LegendaryNormal",
                "--balance", "GD_ItemGrades.Shields.ItemGrade_Gear_Shield_Absorption_05_LegendaryNormal",
                "--manufacturer", "GD_Manufacturers.Manufacturers.Vladof",
                "--level", "50", "--seed", "99"));
        DecodedSerial serial = decodeCodeLine(firstCodeLine(out));
        assertFalse(serial.isWeapon);
        assertEquals(50, serial.grade);
    }

    @Test
    public void create_deterministicWithSeed_sameCodeTwice() {
        String[] args = {
                "--type", "GD_Weap_SMG.A_Weapons.WT_SMG_Dahl",
                "--balance", "GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor",
                "--level", "50", "--seed", "1234"};
        String first = captureOut(() -> runCreate(args));
        String second = captureOut(() -> runCreate(args));
        assertEquals(first, second);
    }

    @Test
    public void create_withSlot_writesItemIntoStash(@TempDir Path dir) throws Exception {
        Path profile = copyProfile1(dir);
        int result = runCreate(
                "--type", "GD_Weap_SMG.A_Weapons.WT_SMG_Dahl",
                "--balance", "GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor",
                "--level", "80", "--seed", "77",
                "--slot", "2", "-f", profile.toString());
        assertEquals(0, result);

        ProfileDataCache.invalidate(profile);
        List<StashSlot> slots = new StashConverter().readStash(
                new ProfileDataHandler().readEntries(profile));
        assertTrue(slots.get(0).isEmpty());
        assertFalse(slots.get(1).isEmpty());
        DecodedSerial stored = new SerialDecoder().decode(slots.get(1).getData());
        assertEquals(80, stored.grade);
    }

    @Test
    public void create_withAdd_usesFirstEmptySlot(@TempDir Path dir) throws Exception {
        Path profile = copyProfile1(dir);
        int result = runCreate(
                "--type", "GD_Shields.A_Item.Shield_Absorption_05_LegendaryNormal",
                "--balance", "GD_ItemGrades.Shields.ItemGrade_Gear_Shield_Absorption_05_LegendaryNormal",
                "--level", "50", "--seed", "5",
                "--add", "-f", profile.toString());
        assertEquals(0, result);

        ProfileDataCache.invalidate(profile);
        List<StashSlot> slots = new StashConverter().readStash(
                new ProfileDataHandler().readEntries(profile));
        assertFalse(slots.get(0).isEmpty());
    }

    @Test
    public void create_unknownType_fails() {
        assertTrue(runCreate("--type", "No.Such.Type", "--balance", "Also.Not.Real") < 0);
    }

    @Test
    public void create_unknownPartSlot_fails() {
        assertTrue(runCreate(
                "--type", "GD_Weap_SMG.A_Weapons.WT_SMG_Dahl",
                "--balance", "GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor",
                "--part", "alpha=GD_Weap_SMG.Body.SMG_Body_Dahl") < 0,
                "alpha is an item slot, not a weapon slot");
    }

    @Test
    public void create_levelOutOfRange_fails() {
        assertTrue(runCreate(
                "--type", "GD_Weap_SMG.A_Weapons.WT_SMG_Dahl",
                "--balance", "GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor",
                "--level", "300") < 0);
    }

    @Test
    public void create_slotAndAddTogether_fails() {
        assertTrue(runCreate(
                "--type", "GD_Weap_SMG.A_Weapons.WT_SMG_Dahl",
                "--balance", "GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor",
                "--slot", "1", "--add") < 0);
    }

    // ── edit ──────────────────────────────────────────────────────────────────

    @Test
    public void edit_code_printsNewCodeWithChangedLevel() {
        String out = captureOut(() -> runEdit(SHAM_CODE, "--level", "80"));
        DecodedSerial serial = decodeCodeLine(firstCodeLine(out));
        assertEquals(80, serial.grade);
        assertEquals(80, serial.gameStage);
        assertFalse(serial.isWeapon);
    }

    @Test
    public void edit_code_gameStageIndependently() {
        String out = captureOut(() -> runEdit(SHAM_CODE, "--level", "80", "--game-stage", "90"));
        DecodedSerial serial = decodeCodeLine(firstCodeLine(out));
        assertEquals(80, serial.grade);
        assertEquals(90, serial.gameStage);
    }

    @Test
    public void edit_slot_writesChangeBack(@TempDir Path dir) throws Exception {
        Path profile = copyProfile1(dir);
        runAdd(TATTLER_CODE, "-f", profile.toString());
        ProfileDataCache.invalidate(profile);

        assertEquals(0, runEdit("1", "--level", "61", "-f", profile.toString()));

        ProfileDataCache.invalidate(profile);
        List<StashSlot> slots = new StashConverter().readStash(
                new ProfileDataHandler().readEntries(profile));
        DecodedSerial stored = new SerialDecoder().decode(slots.get(0).getData());
        assertEquals(61, stored.grade);
        assertEquals(1, stored.set, "DLC set must survive the edit");
    }

    @Test
    public void edit_slotWithPrintFlag_doesNotModifyProfile(@TempDir Path dir) throws Exception {
        Path profile = copyProfile1(dir);
        runAdd(SHAM_CODE, "-f", profile.toString());
        ProfileDataCache.invalidate(profile);
        byte[] before = Files.readAllBytes(profile);

        captureOut(() -> assertEquals(0, runEdit("1", "--level", "80", "--print", "-f", profile.toString())));

        assertArrayEquals(before, Files.readAllBytes(profile));
    }

    @Test
    public void edit_partReplacement_appearsInInspect() {
        String edited = captureOut(() -> runEdit(TATTLER_CODE, "--part", "accessory1=none"));
        String code = firstCodeLine(edited);
        String out = captureOut(() -> runInspect(code.substring(code.indexOf("BL2("))));
        assertTrue(out.lines().anyMatch(l -> l.contains("accessory1") && l.contains("(none)")), out);
    }

    @Test
    public void edit_noOptions_fails() {
        assertTrue(runEdit(SHAM_CODE) < 0);
    }

    @Test
    public void edit_unknownAsset_fails() {
        assertTrue(runEdit(SHAM_CODE, "--balance", "No.Such.Balance") < 0);
    }

    // ── automatic checksum repair ────────────────────────────────────────────

    @Test
    public void inspect_brokenCode_showsRepairedItem() {
        String out = captureOut(() -> assertEquals(0, runInspect(BROKEN_CODE)));
        assertTrue(out.contains("GD_Weap_SMG.A_Weapons_Unique.SMG_Maliwan_3_GoodTouch"), out);
        assertTrue(out.contains("Level:         72"), out);
        assertTrue(out.toLowerCase().contains("checksum"), out);
    }

    @Test
    public void inspect_brokenCode_printedCodeDecodesClean() {
        String out = captureOut(() -> runInspect(BROKEN_CODE));
        DecodedSerial fixed = decodeCodeLine(firstCodeLine(out)); // throws if checksum is still wrong
        DecodedSerial original = new SerialDecoder().decode(new GibbedCodec().decode(BROKEN_CODE), false);
        assertEquals(original.grade, fixed.grade);
        assertEquals(original.balanceLib, fixed.balanceLib);
        assertEquals(original.balanceAsset, fixed.balanceAsset);
        assertArrayEquals(original.partAsset, fixed.partAsset);
        assertEquals(original.seed, fixed.seed);
    }

    @Test
    public void set_brokenCode_isAutomaticallyRepaired(@TempDir Path dir) throws Exception {
        Path profile = copyProfile1(dir);
        assertEquals(0, runSet("1", BROKEN_CODE, "-f", profile.toString()));
        ProfileDataCache.invalidate(profile);
        List<StashSlot> slots = new StashConverter().readStash(
                new ProfileDataHandler().readEntries(profile));
        DecodedSerial stored = new SerialDecoder().decode(slots.get(0).getData()); // verifies checksum
        assertEquals(72, stored.grade);
    }

    @Test
    public void add_brokenCode_isAutomaticallyRepaired(@TempDir Path dir) throws Exception {
        Path profile = copyProfile1(dir);
        assertEquals(0, runAdd(BROKEN_CODE, "-f", profile.toString()));
        ProfileDataCache.invalidate(profile);
        List<StashSlot> slots = new StashConverter().readStash(
                new ProfileDataHandler().readEntries(profile));
        assertFalse(slots.get(0).isEmpty());
        DecodedSerial stored = new SerialDecoder().decode(slots.get(0).getData()); // verifies checksum
        assertEquals(72, stored.grade);
    }

    @Test
    public void edit_slotWithBrokenChecksum_fixesInPlace(@TempDir Path dir) throws Exception {
        Path profile = copyProfile1(dir);
        // Seed a slot with a genuinely broken checksum, bypassing the CLI's own auto-repair.
        ProfileEntries entries = new ProfileDataHandler().readEntries(profile);
        StashCommand.saveSlot(new StashConverter(), entries, 0, new GibbedCodec().decode(BROKEN_CODE), profile);
        ProfileDataCache.invalidate(profile);

        assertEquals(0, runEdit("1", "--level", "80", "-f", profile.toString()));

        ProfileDataCache.invalidate(profile);
        List<StashSlot> slots = new StashConverter().readStash(
                new ProfileDataHandler().readEntries(profile));
        DecodedSerial stored = new SerialDecoder().decode(slots.get(0).getData()); // verifies checksum
        assertEquals(80, stored.grade);
    }

    @Test
    public void set_validCode_stillWorks(@TempDir Path dir) throws Exception {
        Path profile = copyProfile1(dir);
        assertEquals(0, runSet("1", SHAM_CODE, "-f", profile.toString()));
    }

    // ── assets ────────────────────────────────────────────────────────────────

    @Test
    public void assets_manufacturers_listsKnownManufacturer() {
        String out = captureOut(() -> assertEquals(0, runAssets("manufacturers", "dahl")));
        assertTrue(out.contains("GD_Manufacturers.Manufacturers.Dahl"), out);
    }

    @Test
    public void assets_balancesFilter_findsEmperor() {
        String out = captureOut(() -> assertEquals(0, runAssets("balances", "Emperor")));
        assertTrue(out.contains("GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor"), out);
    }

    @Test
    public void assets_multipleFilterWords_findBaseGameShieldBodies() {
        String out = captureOut(() -> assertEquals(0, runAssets("item-parts", "shield", "body")));
        assertTrue(out.contains("GD_Shields.Body.Body5_Maliwan"), out);
    }

    @Test
    public void assets_underscoreFilter_matchesLikeSeparateWords() {
        String words = captureOut(() -> runAssets("item-parts", "shield", "body"));
        String underscore = captureOut(() -> runAssets("item-parts", "Shield_body"));
        assertEquals(words, underscore);
    }

    @Test
    public void assets_unknownLibrary_fails() {
        assertTrue(runAssets("no-such-library") < 0);
    }

    @Test
    public void assets_noMatches_stillSucceeds() {
        String out = captureOut(() -> assertEquals(0, runAssets("manufacturers", "zzz-nothing")));
        assertTrue(out.contains("No assets match"), out);
    }
}
