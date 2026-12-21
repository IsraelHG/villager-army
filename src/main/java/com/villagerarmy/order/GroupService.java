package com.villagerarmy.order;

import com.villagerarmy.army.ArmyData;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.registry.ModEntities;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * The commander's own groups: making, renaming and deleting them, and putting soldiers in them. A
 * soldier is in one group at a time. Used by the command wheel, the recruit screen and
 * {@code /recruits group}.
 */
public final class GroupService {
    private GroupService() {}

    /**
     * Makes a group. If {@code from} is a selector (not -1), the soldiers in command range it picks
     * out join the new group straight away, so "all my crossbowmen" becomes a group in one go.
     */
    public static Component create(ServerPlayer player, String rawName, int from) {
        String name = Selector.cleanName(rawName);
        if (name.isEmpty()) return Component.translatable("group.villagerarmy.result.bad_name");
        ArmyData army = ArmyData.get(player.server);
        if (army.groups(player.getUUID()).size() >= ArmyData.MAX_GROUPS) {
            return Component.translatable("group.villagerarmy.result.too_many", ArmyData.MAX_GROUPS);
        }
        int id = army.createGroup(player.getUUID(), name);
        if (id < 0) return Component.translatable("group.villagerarmy.result.taken", name);
        int joined = 0;
        if (from >= 0 && Selector.isValid(from)) {
            List<RecruitEntity> members = OrderService.recruitsInRange(player, from);
            members.forEach(r -> r.setCustomGroup(id));
            joined = members.size();
        }
        return Component.translatable("group.villagerarmy.result.created", name, joined);
    }

    /** Renames one of the player's groups and returns the message to show them. */
    public static Component rename(ServerPlayer player, int id, String rawName) {
        String name = Selector.cleanName(rawName);
        ArmyData army = ArmyData.get(player.server);
        String old = army.groups(player.getUUID()).get(id);
        if (old == null) return Component.translatable("group.villagerarmy.result.unknown");
        if (name.isEmpty()) return Component.translatable("group.villagerarmy.result.bad_name");
        if (!army.renameGroup(player.getUUID(), id, name)) return Component.translatable("group.villagerarmy.result.taken", name);
        return Component.translatable("group.villagerarmy.result.renamed", old, name);
    }

    /** Deletes a group. Its soldiers stay in the army, in no group. */
    public static Component delete(ServerPlayer player, int id) {
        ArmyData army = ArmyData.get(player.server);
        String name = army.groups(player.getUUID()).get(id);
        if (name == null || !army.deleteGroup(player.getUUID(), id)) return Component.translatable("group.villagerarmy.result.unknown");
        for (ServerLevel level : player.server.getAllLevels()) {
            for (RecruitEntity recruit : level.getEntities(ModEntities.RECRUIT.get(),
                    r -> r.getCustomGroup() == id && r.isOwnedBy(player))) {
                recruit.setCustomGroup(0);
            }
        }
        return Component.translatable("group.villagerarmy.result.deleted", name);
    }

    /** Puts a soldier in a group (0 takes it out of its group). */
    public static Component assign(ServerPlayer player, RecruitEntity recruit, int id) {
        ArmyData army = ArmyData.get(player.server);
        if (id == 0) {
            recruit.setCustomGroup(0);
            return Component.translatable("group.villagerarmy.result.left", recruit.getBaseName());
        }
        String name = army.groups(player.getUUID()).get(id);
        if (name == null) return Component.translatable("group.villagerarmy.result.unknown");
        recruit.setCustomGroup(id);
        return Component.translatable("group.villagerarmy.result.joined", recruit.getBaseName(), name);
    }
}
