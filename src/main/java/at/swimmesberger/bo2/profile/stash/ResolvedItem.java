package at.swimmesberger.bo2.profile.stash;

/**
 * A decoded serial with its index fields resolved to asset names.
 *
 * Name fields are null when the underlying field holds the "none" sentinel
 * (empty part slot, no manufacturer). Fields that hold indices the bundled
 * asset library cannot resolve get a synthesized "(unknown lib=X asset=Y)" name.
 */
public final class ResolvedItem {
    public final DecodedSerial serial;
    public final String typeName;
    public final String balanceName;
    public final String manufacturerName;
    public final String[] partNames; // length DecodedSerial.PART_COUNT

    ResolvedItem(DecodedSerial serial, String typeName, String balanceName,
                 String manufacturerName, String[] partNames) {
        this.serial = serial;
        this.typeName = typeName;
        this.balanceName = balanceName;
        this.manufacturerName = manufacturerName;
        this.partNames = partNames.clone();
    }
}
