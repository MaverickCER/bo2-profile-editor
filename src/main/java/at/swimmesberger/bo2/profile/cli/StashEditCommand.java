package at.swimmesberger.bo2.profile.cli;

import at.swimmesberger.bo2.profile.ProfileEntries;
import at.swimmesberger.bo2.profile.stash.DecodedSerial;
import at.swimmesberger.bo2.profile.stash.GibbedCodec;
import at.swimmesberger.bo2.profile.stash.ItemResolver;
import at.swimmesberger.bo2.profile.stash.SerialDecoder;
import at.swimmesberger.bo2.profile.stash.SerialEncoder;
import at.swimmesberger.bo2.profile.stash.StashConverter;
import picocli.CommandLine;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;

@CommandLine.Command(name = "edit", mixinStandardHelpOptions = true,
        description = "Edit an item in a stash slot or from a Gibbed code. Editing a slot writes the "
                + "change back to it; editing a code prints the new code.")
public class StashEditCommand implements Callable<Integer> {

    @CommandLine.Option(names = {"-f", "--file"},
            description = "Path to profile.bin. If omitted, auto-detected.")
    private Path inputFile;

    @CommandLine.Option(names = {"-o", "--out"},
            description = "Output file (default: overwrite input file).")
    private Path outputFile;

    @CommandLine.Parameters(index = "0",
            description = "Slot number (1-based) or Gibbed code, e.g. BL2(...).")
    private String slotOrCode;

    @CommandLine.Option(names = "--type",
            description = "New type asset.")
    private String type;

    @CommandLine.Option(names = "--balance",
            description = "New balance asset.")
    private String balance;

    @CommandLine.Option(names = "--manufacturer",
            description = "New manufacturer asset, or 'none' to remove it.")
    private String manufacturer;

    @CommandLine.Option(names = "--level",
            description = "New item level 0-127. Also sets the game stage unless --game-stage is given.")
    private Integer level;

    @CommandLine.Option(names = "--game-stage",
            description = "New game stage 0-127.")
    private Integer gameStage;

    @CommandLine.Option(names = "--part",
            description = "New part for a slot, repeatable: --part <slot>=<asset|none>. Weapon slots: body, "
                    + "grip, barrel, sight, stock, element, accessory1, accessory2, material, prefix, title. "
                    + "Item slots: alpha-theta, material, prefix, title.")
    private Map<String, String> parts = new LinkedHashMap<>();

    @CommandLine.Option(names = "--seed",
            description = "New serial seed. Only affects the code's byte representation.")
    private Integer seed;

    @CommandLine.Option(names = "--print",
            description = "Print the new code instead of writing it back to the slot.")
    private boolean printOnly;

    @Override
    public Integer call() {
        try {
            if ((level != null && !StashCreateCommand.checkLevel("--level", level))
                    || (gameStage != null && !StashCreateCommand.checkLevel("--game-stage", gameStage))) {
                return -1;
            }

            StashCommand.ItemSource source = StashCommand.resolveItemSource(slotOrCode, inputFile);
            if (source == null) return -1;

            DecodedSerial original = new SerialDecoder().decode(source.serial);

            ItemResolver.Edits edits = new ItemResolver.Edits();
            edits.type = type;
            edits.balance = balance;
            edits.manufacturer = manufacturer;
            edits.seed = seed;
            if (level != null) {
                edits.grade = level;
                edits.gameStage = gameStage != null ? gameStage : level;
            } else {
                edits.gameStage = gameStage;
            }
            if (!StashCreateCommand.collectParts(original.isWeapon, parts, edits.parts)) return -1;

            if (edits.isEmpty()) {
                System.err.println("Error: Nothing to change. Pass at least one of --type, --balance, "
                        + "--manufacturer, --level, --game-stage, --part or --seed.");
                return -1;
            }

            DecodedSerial edited = new ItemResolver().applyEdits(original, edits);
            byte[] newSerial = new SerialEncoder().encode(edited);
            String newCode = new GibbedCodec().encode(newSerial);

            if (source.slot == -1 || printOnly) {
                System.out.println(newCode);
                return 0;
            }

            Path out = outputFile != null ? outputFile : source.file;
            ProfileEntries entries = ProfileDataCache.getOrLoadEntries(source.file);
            ProfileEntries modified = new StashConverter().writeSlot(entries, source.slot - 1, newSerial);
            StashCommand.writeEntries(modified, out);
            ProfileDataCache.invalidate(out);

            System.out.printf("Slot %d  set to  %s%n", source.slot, newCode);
            return 0;
        } catch (IOException e) {
            e.printStackTrace();
            return -1;
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            return -1;
        }
    }
}
