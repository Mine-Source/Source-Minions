package world.bentobox.bentobox.managers;

import java.util.Optional;
import org.bukkit.Location;
import world.bentobox.bentobox.database.objects.Island;

public final class IslandsManager {
    public Optional<Island> getIslandAt(Location location) { return Optional.of(new Island()); }
}
