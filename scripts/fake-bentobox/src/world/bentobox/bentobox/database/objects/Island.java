package world.bentobox.bentobox.database.objects;

import java.util.UUID;
import world.bentobox.bentobox.BentoBox;
import world.bentobox.bentobox.api.flags.Flag;
import world.bentobox.bentobox.api.user.User;

public final class Island {
    public UUID getUniqueId() { return UUID.fromString("11111111-1111-4111-8111-111111111111"); }
    public boolean isAllowed(User user, Flag flag) {
        return switch (flag.getName()) {
            case "BREAK_BLOCKS" -> !BentoBox.denyBreak;
            case "PLACE_BLOCKS" -> !BentoBox.denyPlace;
            case "CONTAINER" -> !BentoBox.denyContainer;
            default -> true;
        };
    }
}
