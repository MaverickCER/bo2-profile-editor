package at.swimmesberger.bo2.profile.stash;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ItemResolverTest {

    private final ItemResolver resolver = new ItemResolver();
    private final SerialDecoder decoder = new SerialDecoder();
    private final SerialEncoder encoder = new SerialEncoder();

    private DecodedSerial sham() {
        return decoder.decode(SerialDecoderTest.SHAM_BYTES);
    }

    private DecodedSerial tattler() {
        return decoder.decode(SerialDecoderTest.TATTLER_BYTES);
    }

    // ── part slots ────────────────────────────────────────────────────────────

    @Test
    public void partSlotIndex_weaponSlots() {
        assertEquals(0, ItemResolver.partSlotIndex(true, "body"));
        assertEquals(2, ItemResolver.partSlotIndex(true, "barrel"));
        assertEquals(10, ItemResolver.partSlotIndex(true, "title"));
    }

    @Test
    public void partSlotIndex_itemSlots() {
        assertEquals(0, ItemResolver.partSlotIndex(false, "alpha"));
        assertEquals(8, ItemResolver.partSlotIndex(false, "material"));
    }

    @Test
    public void partSlotIndex_isCaseInsensitive() {
        assertEquals(1, ItemResolver.partSlotIndex(true, "GRIP"));
    }

    @Test
    public void partSlotIndex_unknownSlot_returnsMinusOne() {
        assertEquals(-1, ItemResolver.partSlotIndex(true, "alpha"));
        assertEquals(-1, ItemResolver.partSlotIndex(false, "barrel"));
        assertEquals(-1, ItemResolver.partSlotIndex(true, "bogus"));
    }

    // ── resolve ───────────────────────────────────────────────────────────────

    @Test
    public void resolve_sham_typeBalanceManufacturer() {
        ResolvedItem item = resolver.resolve(sham());
        assertEquals("GD_Shields.A_Item.Shield_Absorption_05_LegendaryNormal", item.typeName);
        assertEquals("GD_ItemGrades.Shields.ItemGrade_Gear_Shield_Absorption_05_LegendaryNormal", item.balanceName);
        assertEquals("GD_Manufacturers.Manufacturers.Vladof", item.manufacturerName);
    }

    @Test
    public void resolve_sham_parts() {
        ResolvedItem item = resolver.resolve(sham());
        assertEquals("GD_Shields.Body.Body5_Maliwan", item.partNames[0]);
        assertEquals("GD_Shields.Battery.Battery5_Maliwan", item.partNames[1]);
        assertEquals("GD_Shields.Capacitor.Capacitor7_Hyperion", item.partNames[2]);
        assertEquals("GD_Shields.Titles.Title_Absorption04_AbsorptionShieldLegendaryNormal", item.partNames[10]);
    }

    @Test
    public void resolve_sham_emptyPartSlotsAreNull() {
        ResolvedItem item = resolver.resolve(sham());
        assertNull(item.partNames[4]);
        assertNull(item.partNames[7]);
        assertNull(item.partNames[9]);
    }

    @Test
    public void resolve_tattler_resolvesDlcAssetsThroughSet1() {
        ResolvedItem item = resolver.resolve(tattler());
        assertEquals("GD_Orchid_RaidWeapons.SMG.Tattler.Orchid_Seraph_Tattler_Balance", item.balanceName);
        assertEquals("GD_Orchid_RaidWeapons.SMG.Tattler.Orchid_Seraph_Tattler_Barrel", item.partNames[2]);
        assertEquals("GD_Weap_SMG.Body.SMG_Body_Bandit_VarC", item.partNames[0]);
    }

    // ── isWeaponType ──────────────────────────────────────────────────────────

    @Test
    public void isWeaponType_weaponTypeAsset_true() {
        assertTrue(resolver.isWeaponType("GD_Weap_SMG.A_Weapons.WT_SMG_Dahl"));
    }

    @Test
    public void isWeaponType_shieldTypeAsset_false() {
        assertFalse(resolver.isWeaponType("GD_Shields.A_Item.Shield_Absorption_05_LegendaryNormal"));
    }

    @Test
    public void isWeaponType_unknownAsset_throws() {
        assertThrows(IllegalArgumentException.class, () -> resolver.isWeaponType("No.Such.Type"));
    }

    // ── buildSerial ───────────────────────────────────────────────────────────

    private ItemResolver.ItemSpec emperorSpec() {
        ItemResolver.ItemSpec spec = new ItemResolver.ItemSpec();
        spec.weapon = true;
        spec.type = "GD_Weap_SMG.A_Weapons.WT_SMG_Dahl";
        spec.balance = "GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor";
        spec.manufacturer = "GD_Manufacturers.Manufacturers.Dahl";
        spec.parts.put(0, "GD_Weap_SMG.Body.SMG_Body_Dahl");
        spec.grade = 80;
        spec.gameStage = 80;
        spec.seed = 4242;
        return spec;
    }

    @Test
    public void buildSerial_baseGameWeapon_roundTripsThroughEncodeAndResolve() {
        DecodedSerial serial = resolver.buildSerial(emperorSpec());
        DecodedSerial decoded = decoder.decode(encoder.encode(serial));
        ResolvedItem item = resolver.resolve(decoded);

        assertTrue(decoded.isWeapon);
        assertEquals(0, decoded.set);
        assertEquals(80, decoded.grade);
        assertEquals(80, decoded.gameStage);
        assertEquals(4242, decoded.seed);
        assertEquals("GD_Weap_SMG.A_Weapons.WT_SMG_Dahl", item.typeName);
        assertEquals("GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor", item.balanceName);
        assertEquals("GD_Manufacturers.Manufacturers.Dahl", item.manufacturerName);
        assertEquals("GD_Weap_SMG.Body.SMG_Body_Dahl", item.partNames[0]);
        for (int i = 1; i < DecodedSerial.PART_COUNT; i++) {
            assertNull(item.partNames[i], "part slot " + i + " should be empty");
        }
    }

    @Test
    public void buildSerial_withoutManufacturer_usesNoneSentinel() {
        ItemResolver.ItemSpec spec = emperorSpec();
        spec.manufacturer = null;
        ResolvedItem item = resolver.resolve(resolver.buildSerial(spec));
        assertNull(item.manufacturerName);
    }

    @Test
    public void buildSerial_dlcBalance_setsSerialSet() {
        ItemResolver.ItemSpec spec = emperorSpec();
        spec.balance = "GD_Orchid_RaidWeapons.SMG.Tattler.Orchid_Seraph_Tattler_Balance";
        DecodedSerial serial = resolver.buildSerial(spec);
        assertEquals(1, serial.set);
        assertEquals("GD_Orchid_RaidWeapons.SMG.Tattler.Orchid_Seraph_Tattler_Balance",
                resolver.resolve(serial).balanceName);
    }

    @Test
    public void buildSerial_conflictingDlcSets_throws() {
        ItemResolver.ItemSpec spec = emperorSpec();
        // A serial has a single set field — Captain Scarlett (set 1) + Hammerlock (set 4) assets can't mix
        spec.balance = "GD_Orchid_RaidWeapons.SMG.Tattler.Orchid_Seraph_Tattler_Balance";  // set 1
        spec.parts.put(2, "GD_Sage_HammerlockCombat.Weapon.Sage_HammerlockRifle_Body");    // set 4
        assertThrows(IllegalArgumentException.class, () -> resolver.buildSerial(spec));
    }

    @Test
    public void buildSerial_unknownBalance_throws() {
        ItemResolver.ItemSpec spec = emperorSpec();
        spec.balance = "No.Such.Balance";
        assertThrows(IllegalArgumentException.class, () -> resolver.buildSerial(spec));
    }

    // ── applyEdits ────────────────────────────────────────────────────────────

    @Test
    public void applyEdits_levelOnly_changesOnlyGradeAndGameStage() {
        ItemResolver.Edits edits = new ItemResolver.Edits();
        edits.grade = 72;
        edits.gameStage = 72;

        DecodedSerial edited = resolver.applyEdits(tattler(), edits);

        assertEquals(72, edited.grade);
        assertEquals(72, edited.gameStage);
        assertEquals(1, edited.set, "DLC set must be preserved");
        assertArrayEquals(tattler().partLib, edited.partLib);
        assertArrayEquals(tattler().partAsset, edited.partAsset);
        assertEquals(tattler().balanceLib, edited.balanceLib);
        assertEquals(tattler().balanceAsset, edited.balanceAsset);
    }

    @Test
    public void applyEdits_noChanges_reencodesByteIdentical() {
        DecodedSerial edited = resolver.applyEdits(sham(), new ItemResolver.Edits());
        assertArrayEquals(SerialDecoderTest.SHAM_BYTES, encoder.encode(edited));
    }

    @Test
    public void applyEdits_partToNone_emptiesSlot() {
        ItemResolver.Edits edits = new ItemResolver.Edits();
        edits.parts.put(6, ItemResolver.NONE); // accessory1 on the Tattler
        DecodedSerial edited = resolver.applyEdits(tattler(), edits);
        assertTrue(edited.isPartEmpty(6));
        assertNull(resolver.resolve(edited).partNames[6]);
    }

    @Test
    public void applyEdits_fillEmptySlot_resolvesNewPart() {
        ItemResolver.Edits edits = new ItemResolver.Edits();
        edits.parts.put(4, "GD_Shields.Body.Body5_Maliwan"); // epsilon on the Sham is empty
        DecodedSerial edited = resolver.applyEdits(sham(), edits);
        assertEquals("GD_Shields.Body.Body5_Maliwan", resolver.resolve(edited).partNames[4]);
    }

    @Test
    public void applyEdits_manufacturerToNone_clearsManufacturer() {
        ItemResolver.Edits edits = new ItemResolver.Edits();
        edits.manufacturer = ItemResolver.NONE;
        DecodedSerial edited = resolver.applyEdits(sham(), edits);
        assertNull(resolver.resolve(edited).manufacturerName);
    }

    @Test
    public void applyEdits_conflictingDlcSet_throws() {
        // The Tattler's unchanged barrel/material/title pin set 1; a set-4 balance must fail
        ItemResolver.Edits edits = new ItemResolver.Edits();
        edits.balance = "GD_Sage_RaidWeapons.AssaultRifle.Orchid_Seraph_Seraphim_Balance"; // set 4
        assertThrows(IllegalArgumentException.class, () -> resolver.applyEdits(tattler(), edits));
    }

    @Test
    public void applyEdits_editedSerialStillPassesDecoderChecks() {
        ItemResolver.Edits edits = new ItemResolver.Edits();
        edits.grade = 50;
        edits.gameStage = 50;
        edits.seed = -555666777;
        DecodedSerial edited = resolver.applyEdits(tattler(), edits);
        DecodedSerial decoded = decoder.decode(encoder.encode(edited));
        assertEquals(50, decoded.grade);
        assertEquals(-555666777, decoded.seed);
    }
}
