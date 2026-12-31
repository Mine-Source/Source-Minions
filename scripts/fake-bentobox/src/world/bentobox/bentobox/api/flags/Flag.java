package world.bentobox.bentobox.api.flags;

import org.bukkit.World;
import world.bentobox.bentobox.BentoBox;

public final class Flag {
    private final String name;
    public Flag(String name) { this.name = name; }
    public String getName() { return name; }
    public boolean isSetForWorld(World world) { return !BentoBox.denyWilderness; }
}
