package com.villagerarmy.network;

import com.villagerarmy.VillagerArmy;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

/**
 * The mod's network channel. Bump {@link #VERSION} whenever a packet's layout changes, so clients
 * and servers running different versions refuse to connect instead of misreading each other.
 */
public final class ModNetwork {
    private static final String VERSION = "8";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(VillagerArmy.MODID, "main"), () -> VERSION, VERSION::equals, VERSION::equals);

    private ModNetwork() {}

    /** Registers every packet. Called once during common setup. */
    public static void register() {
        int id = 0;
        // Client to server
        CHANNEL.registerMessage(id++, IssueOrderPacket.class, IssueOrderPacket::encode, IssueOrderPacket::decode,
                IssueOrderPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, RecruitManagePacket.class, RecruitManagePacket::encode, RecruitManagePacket::decode,
                RecruitManagePacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, HireRequestPacket.class, HireRequestPacket::encode, HireRequestPacket::decode,
                HireRequestPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, RequestArmySummaryPacket.class, RequestArmySummaryPacket::encode, RequestArmySummaryPacket::decode,
                RequestArmySummaryPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        // Server to client
        CHANNEL.registerMessage(id++, OpenHireScreenPacket.class, OpenHireScreenPacket::encode, OpenHireScreenPacket::decode,
                OpenHireScreenPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, ArmySummaryPacket.class, ArmySummaryPacket::encode, ArmySummaryPacket::decode,
                ArmySummaryPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, RecruitSpeechPacket.class, RecruitSpeechPacket::encode, RecruitSpeechPacket::decode,
                RecruitSpeechPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, GroupManagePacket.class, GroupManagePacket::encode, GroupManagePacket::decode,
                GroupManagePacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, PatrolOrdersPacket.class, PatrolOrdersPacket::encode, PatrolOrdersPacket::decode,
                PatrolOrdersPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, DepotsPacket.class, DepotsPacket::encode, DepotsPacket::decode,
                DepotsPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, UnitPickPacket.class, UnitPickPacket::encode, UnitPickPacket::decode,
                UnitPickPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, UnitListPacket.class, UnitListPacket::encode, UnitListPacket::decode,
                UnitListPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, RequestBuffsPacket.class, RequestBuffsPacket::encode, RequestBuffsPacket::decode,
                RequestBuffsPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, BuffsPacket.class, BuffsPacket::encode, BuffsPacket::decode,
                BuffsPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, ArmyListActionPacket.class, ArmyListActionPacket::encode, ArmyListActionPacket::decode,
                ArmyListActionPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, ArmyListPacket.class, ArmyListPacket::encode, ArmyListPacket::decode,
                ArmyListPacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
}
