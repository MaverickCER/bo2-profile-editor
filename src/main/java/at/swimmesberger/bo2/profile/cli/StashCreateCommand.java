package at.swimmesberger.bo2.profile.cli;

import at.swimmesberger.bo2.profile.ProfileEntries;
import at.swimmesberger.bo2.profile.stash.DecodedSerial;
import at.swimmesberger.bo2.profile.stash.GibbedCodec;
import at.swimmesberger.bo2.profile.stash.ItemResolver;
import at.swimmesberger.bo2.profile.stash.SerialEncoder;
import at.swimmesberger.bo2.profile.stash.StashConverter;
import at.swimmesberger.bo2.profile.stash.StashSlot;
import picocli.CommandLine;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;

@CommandLine.Command(name = "create", mixinStandardHelpOptions = true,
        description = "Create a new item (weapon, shield, COM, relic, grenade, ...) from asset names. "
                + "Prints its Gibbed code; use --slot or --add to also put it in the stash.")
public class StashCreateCommand implements Callable<Integer> {

    @CommandLine.Option(names = {"-f", "--file"},
            description = "Path to profile.bin. If omitted, auto-detected.")
    private Path inputFile;

    @CommandLine.Option(names = {"-o", "--out"},
            description = "Output file (default: overwrite input file).")
    private Path outputFile;

    @CommandLine.Option(names = "--type", required = true,
            description = "Type asset, e.g. GD_Weap_SMG.A_Weapons.WT_SMG_Dahl. "
                    + "Determines whether the item is a weapon or a shield/COM/relic/grenade.")
    private String type;

    @CommandLine.Option(names = "--balance", required = true,
            description = "Balance asset, e.g. GD_Weap_SMG.A_Weapons_Legendary.SMG_Dahl_5_Emperor.")
    private String balance;

    @CommandLine.Option(names = "--manufacturer",
            description = "Manufacturer asset, e.g. GD_Manufacturers.Manufacturers.Dahl (default: none).")
    private String manufacturer;

    @CommandLine.Option(names = "--level", defaultValue = "50",
            description = "Item level 0-127 (default: ${DEFAULT-VALUE}). Also used as game stage.")
    private int level;

    @CommandLine.Option(names = "--game-stage",
            description = "Game stage 0-127 (default: same as --level).")
    private Integer gameStage;

    @CommandLine.Option(names = "--part",
            description = "Part for a slot, repeatable: --part <slot>=<asset>. Weapon slots: body, grip, "
                    + "barrel, sight, stock, element, accessory1, accessory2, material, prefix, title. "
                    + "Item slots: alpha-theta, material, prefix, title. Unset slots stay empty.")
    private Map<String, String> parts = new LinkedHashMap<>();

    @CommandLine.Option(names = "--seed",
            description = "Serial seed (default: random). Only affects the code's byte representation.")
    private Integer seed;

    @CommandLine.Option(names = "--slot",
            description = "Write the item into this stash slot (1-based).")
    private Integer slot;

    @CommandLine.Option(names = "--add",
            description = "Write the item into the first empty stash slot.")
    private boolean add;

    @Override
    public Integer call() {
        try {
            if (slot != null && add) {
                System.err.println("Error: Use either --slot or --add, not both.");
                return -1;
            }
            if (!checkLevel("--level", level) || (gameStage != null && !checkLevel("--game-stage", gameStage))) {
                return -1;
            }

            ItemResolver resolver = new ItemResolver();
            ItemResolver.ItemSpec spec = new ItemResolver.ItemSpec();
            spec.weapon = resolver.isWeaponType(type);
            spec.type = type;
            spec.balance = balance;
            spec.manufacturer = manufacturer;
            spec.grade = level;
            spec.gameStage = gameStage != null ? gameStage : level;
            spec.seed = seed != null ? seed : randomSeed();
            if (!collectParts(spec.weapon, parts, spec.parts)) return -1;

            DecodedSerial serial = resolver.buildSerial(spec);
            byte[] serialBytes = new SerialEncoder().encode(serial);
            String code = new GibbedCodec().encode(serialBytes);

            if (slot == null && !add) {
                System.out.println(code);
                return 0;
            }

            Path file = StashCommand.resolveFile(inputFile);
            if (file == null) return -1;
            Path out = outputFile != null ? outputFile : file;

            ProfileEntries entries = ProfileDataCache.getOrLoadEntries(file);
            StashConverter converter = new StashConverter();
            List<StashSlot> slots = converter.readStash(entries);

            int targetIndex;
            if (add) {
                targetIndex = converter.findFirstEmptySlot(slots);
                if (targetIndex == -1) {
                    System.err.println("Error: Stash is full (" + slots.size() + " slot(s), none empty).");
                    return -1;
                }
            } else {
                if (!StashCommand.checkSlot(slot, slots.size())) return -1;
                targetIndex = slot - 1;
            }

            ProfileEntries modified = converter.writeSlot(entries, targetIndex, serialBytes);
            StashCommand.writeEntries(modified, out);
            ProfileDataCache.invalidate(out);

            System.out.printf("Slot %d  set to  %s%n", targetIndex + 1, code);
            return 0;
        } catch (IOException e) {
            e.printStackTrace();
            return -1;
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            return -1;
        }
    }

    static boolean checkLevel(String option, int value) {
        if (value < 0 || value > 127) {
            System.err.println("Error: " + option + " must be between 0 and 127, got " + value + ".");
            return false;
        }
        return true;
    }

    /** Maps slot-name keyed parts to slot-index keyed parts; false + message on unknown slot names. */
    static boolean collectParts(boolean weapon, Map<String, String> bySlotName, Map<Integer, String> byIndex) {
        for (Map.Entry<String, String> part : bySlotName.entrySet()) {
            int index = ItemResolver.partSlotIndex(weapon, part.getKey());
            if (index == -1) {
                System.err.println("Error: Unknown part slot '" + part.getKey() + "' for a "
                        + (weapon ? "weapon" : "non-weapon item") + ". Valid slots: "
                        + String.join(", ", ItemResolver.partSlots(weapon)) + ".");
                return false;
            }
            byIndex.put(index, part.getValue());
        }
        return true;
    }

    private static int randomSeed() {
        Random random = new Random();
        int seed;
        do {
            seed = random.nextInt();
        } while (seed == 0);
        return seed;
    }
}
