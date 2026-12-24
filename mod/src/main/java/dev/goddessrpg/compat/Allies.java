package dev.goddessrpg.compat;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

/** Who fights on a player's side: their FTB Teams team when that mod is installed, else their vanilla team. */
public final class Allies {
    private Allies() {}

    private static final boolean FTB_TEAMS = ModList.get().isLoaded("ftbteams");

    public static boolean allied(ServerPlayer a, ServerPlayer b) {
        if (a.getUUID().equals(b.getUUID())) {
            return true;
        }
        return FTB_TEAMS ? FtbTeamsBridge.sameTeam(a, b) : a.isAlliedTo(b);
    }
}
