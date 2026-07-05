package at.swimmesberger.bo2.profile.cli;

import at.swimmesberger.bo2.profile.stash.AssetLibrary;
import picocli.CommandLine;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

@CommandLine.Command(name = "assets", mixinStandardHelpOptions = true,
        description = "Search the asset names usable with 'stash create' and 'stash edit'.")
public class StashAssetsCommand implements Callable<Integer> {

    @CommandLine.Parameters(index = "0",
            description = "Library: weapon-types, item-types, weapon-parts, item-parts, manufacturers, balances.")
    private String libraryName;

    @CommandLine.Parameters(index = "1..*", arity = "0..*",
            description = "Filter words (case-insensitive); every word must appear in the asset path. "
                    + "Underscores and dots also separate words, so 'shield body' and Shield_Body match the same assets.")
    private List<String> filter = new ArrayList<>();

    @Override
    public Integer call() {
        AssetLibrary.LibraryType type = libraryFromName(libraryName);
        if (type == null) {
            System.err.println("Error: Unknown library '" + libraryName
                    + "'. Use one of: weapon-types, item-types, weapon-parts, item-parts, manufacturers, balances.");
            return -1;
        }

        String joinedFilter = filter.isEmpty() ? null : String.join(" ", filter);
        List<String> matches = AssetLibrary.get().search(type, joinedFilter);
        if (matches.isEmpty()) {
            System.out.println("No assets match" + (joinedFilter != null ? " '" + joinedFilter + "'" : "") + ".");
            return 0;
        }
        for (String match : matches) {
            System.out.println(match);
        }
        return 0;
    }

    static AssetLibrary.LibraryType libraryFromName(String name) {
        switch (name.toLowerCase()) {
            case "weapon-types":
                return AssetLibrary.LibraryType.WEAPON_TYPES;
            case "item-types":
                return AssetLibrary.LibraryType.ITEM_TYPES;
            case "weapon-parts":
                return AssetLibrary.LibraryType.WEAPON_PARTS;
            case "item-parts":
                return AssetLibrary.LibraryType.ITEM_PARTS;
            case "manufacturers":
                return AssetLibrary.LibraryType.MANUFACTURERS;
            case "balances":
            case "balance-defs":
                return AssetLibrary.LibraryType.BALANCE_DEFS;
            default:
                return null;
        }
    }
}
