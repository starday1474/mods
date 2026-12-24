package dev.goddessrpg;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import dev.ftb.mods.ftbteams.api.TeamRank;
import net.minecraft.server.level.ServerPlayer;

/** Puts two players in one FTB Teams party by id. Loaded only when FTB Teams is installed (-PpackMods). */
final class FtbTeamsTestSetup {
    private FtbTeamsTestSetup() {}

    static void party(ServerPlayer owner, ServerPlayer member) throws CommandSyntaxException {
        TeamManagerImpl m = TeamManagerImpl.INSTANCE;
        for (ServerPlayer p : new ServerPlayer[] {owner, member}) {
            m.playerLoggedIn(null, p.getUUID(), p.getScoreboardName());
        }
        PartyTeam party = m.createParty(owner.getUUID(), null, "test-party", "", Color4I.WHITE);
        party.addMember(member.getUUID(), TeamRank.MEMBER);
        m.getPersonalTeamForPlayerID(member.getUUID()).setEffectiveTeam(party);
    }
}
