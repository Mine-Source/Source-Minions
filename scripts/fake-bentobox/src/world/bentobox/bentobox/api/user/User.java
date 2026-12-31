package world.bentobox.bentobox.api.user;

import java.util.UUID;
import org.bukkit.entity.Player;

public final class User {
    private final UUID uuid;
    private User(UUID uuid) { this.uuid = uuid; }
    public static User getInstance(UUID uuid) { return new User(uuid); }
    public static User getInstance(Player player) { return new User(player.getUniqueId()); }
    public UUID getUniqueId() { return uuid; }
}
