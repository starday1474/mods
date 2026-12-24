package dev.goddessrpg.compat;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import net.minecraft.server.level.ServerPlayer;

/** The only class that touches FTB Teams; loaded only when the mod is present ({@link Allies}). */
final class FtbTeamsBridge {
    private FtbTeamsBridge() {}

    static boolean sameTeam(ServerPlayer a, ServerPlayer b) {
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        return api.isManagerLoaded() && api.getManager().arePlayersInSameTeam(a.getUUID(), b.getUUID());
    }
}
