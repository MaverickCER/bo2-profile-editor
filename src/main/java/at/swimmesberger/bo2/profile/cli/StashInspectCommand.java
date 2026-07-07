package at.swimmesberger.bo2.profile.cli;

import at.swimmesberger.bo2.profile.stash.DecodedSerial;
import at.swimmesberger.bo2.profile.stash.GibbedCodec;
import at.swimmesberger.bo2.profile.stash.ItemResolver;
import at.swimmesberger.bo2.profile.stash.ResolvedItem;
import at.swimmesberger.bo2.profile.stash.SerialDecoder;
import picocli.CommandLine;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.Callable;

@CommandLine.Command(name = "inspect", mixinStandardHelpOptions = true,
        description = "Decode an item from a stash slot or Gibbed code and show its parts.")
public class StashInspectCommand implements Callable<Integer> {

    @CommandLine.Option(names = {"-f", "--file"},
            description = "Path to profile.bin. If omitted, auto-detected.")
    private Path inputFile;

    @CommandLine.Parameters(index = "0",
            description = "Slot number (1-based) or Gibbed code, e.g. BL2(...).")
    private String slotOrCode;

    @Override
    public Integer call() {
        try {
            StashCommand.ItemSource source = StashCommand.resolveItemSource(slotOrCode, inputFile);
            if (source == null) return -1;

            byte[] serialData = StashCommand.repairIfNeeded(source.serial);
            DecodedSerial serial = new SerialDecoder().decode(serialData);
            ResolvedItem item = new ItemResolver().resolve(serial);
            printItem(item, new GibbedCodec().encode(serialData));
            return 0;
        } catch (IOException e) {
            e.printStackTrace();
            return -1;
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            return -1;
        }
    }

    static void printItem(ResolvedItem item, String code) {
        DecodedSerial serial = item.serial;
        System.out.printf("Kind:          %s%n", serial.isWeapon ? "Weapon" : "Item");
        System.out.printf("Level:         %d  (game stage %d)%n", serial.grade, serial.gameStage);
        System.out.printf("Type:          %s%n", displayName(item.typeName));
        System.out.printf("Balance:       %s%n", displayName(item.balanceName));
        System.out.printf("Manufacturer:  %s%n", displayName(item.manufacturerName));
        System.out.printf("Set:           %d%n", serial.set);
        System.out.printf("Seed:          0x%08X%n", serial.seed);
        System.out.println("Parts:");
        String[] slots = ItemResolver.partSlots(serial.isWeapon);
        for (int i = 0; i < slots.length; i++) {
            System.out.printf("  %-12s %s%n", slots[i], displayName(item.partNames[i]));
        }
        System.out.printf("Code:          %s%n", code);
    }

    private static String displayName(String name) {
        return name != null ? name : "(none)";
    }
}
