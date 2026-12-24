package br.com.joaovt.nilo.fabric;

import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A permissão pertence ao bloco marcado e não sobrevive à sua substituição. */
public final class DepotMarker {
    private static final AttachmentType<UUID> OWNER =
            AttachmentRegistry.createPersistent(NiloMod.id("depot_owner"), UUIDUtil.CODEC);

    private DepotMarker() {}

    static void register() {}

    public static UUID owner(BlockEntity target) { return target.getAttached(OWNER); }

    public static void mark(BlockEntity target, UUID owner) {
        if (owner == null) target.removeAttached(OWNER);
        else target.setAttached(OWNER, owner);
        target.setChanged();
    }
}
