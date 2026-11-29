package dev.lushbit.hytems.ui;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.Direction;
import com.hypixel.hytale.protocol.packets.buildertools.BuilderToolPrefabPreview;
import com.hypixel.hytale.protocol.packets.buildertools.ClipboardEntityChange;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.CustomUIPage;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.lushbit.hytems.HytemsPlugin;
import dev.lushbit.hytems.asset.MobCatalog;
import dev.lushbit.hytems.asset.NpcRoles;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class MobModelPreview {
    private static final long SEND_DELAY_MS = 150L;
    private static final int SPIN_SPEED = 10;
    private static final int PREVIEW_SCALE = 100;

    private static final float MAX_HEIGHT = 3.7f;
    private static final float MAX_WIDTH = 5f;
    private static final float FACING_YAW = (float) Math.PI;

    private static final float MARKER_SCALE = 0.001f;

    private static final Map<String, Optional<ModelGeometry>> GEOMETRY = new ConcurrentHashMap<>();

    private MobModelPreview() {
    }

    public static void show(@Nonnull UICommandBuilder cmd, @Nonnull String selector, @Nonnull CustomUIPage page,
                            @Nonnull PlayerRef playerRef, @Nonnull Ref<EntityStore> ref,
                            @Nonnull Store<EntityStore> store, @Nonnull String mobId) {
        try {
            ModelAsset asset = modelAsset(mobId);
            if (asset == null) return;
            send(asset, page, playerRef, ref, store);
            cmd.append(selector + "Hover", HytemsUiTemplates.MOB_MODEL);
            cmd.set(selector + ".Visible", false);
            cmd.set(selector + "Icon.Visible", false);
            cmd.set(selector + "Hover.Visible", true);
        } catch (Exception | LinkageError e) {
            System.err.println("[Hytems] No model preview for " + mobId + ": " + e);
        }
    }

    private static void send(@Nonnull ModelAsset asset, @Nonnull CustomUIPage page, @Nonnull PlayerRef playerRef,
                             @Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        World world = store.getExternalData().getWorld();
        HytemsPlugin.get().getTaskRegistry().schedule(() -> {
            BuilderToolPrefabPreview packet = packet(asset);
            world.execute(() -> {
                if (isOpen(page, ref, store)) playerRef.getPacketHandler().write(packet);
            });
        }, SEND_DELAY_MS, TimeUnit.MILLISECONDS);
    }

    private static boolean isOpen(@Nonnull CustomUIPage page, @Nonnull Ref<EntityStore> ref, @Nonnull Store<EntityStore> store) {
        if (!ref.isValid()) return false;
        Player player = store.getComponent(ref, Player.getComponentType());
        return player != null && player.getPageManager().getCustomPage() == page;
    }

    public static void clear(@Nonnull PlayerRef playerRef) {
        try {
            playerRef.getPacketHandler().write(new BuilderToolPrefabPreview());
        } catch (Exception | LinkageError ignored) {
        }
    }

    public static void invalidate() {
        GEOMETRY.clear();
    }

    static ModelAsset modelAsset(String mobId) {
        for (String member : MobCatalog.members(mobId)) {
            String modelId = NpcRoles.get(member).modelId();
            ModelAsset asset = modelId == null ? null : ModelAsset.getAssetMap().getAsset(modelId);
            if (asset != null) return asset;
        }
        return null;
    }

    static BuilderToolPrefabPreview packet(ModelAsset asset) {
        ModelGeometry geometry = asset.getModel() == null ? null
                : GEOMETRY.computeIfAbsent(asset.getModel(), path -> Optional.ofNullable(ModelGeometry.load(path))).orElse(null);
        float scale = 1f;
        float centerY = 1f;
        float centerZ = 0f;
        if (geometry != null) {
            scale = Math.min(MAX_HEIGHT / Math.max(0.01f, geometry.height()), MAX_WIDTH / Math.max(0.01f, geometry.diagonal()));
            centerY = (geometry.min().y + geometry.max().y) / 2 * scale;
            centerZ = (geometry.min().z + geometry.max().z) / 2 * scale;
        }

        float offsetX = -(float) Math.sin(FACING_YAW) * centerZ;
        float offsetZ = -(float) Math.cos(FACING_YAW) * centerZ;
        int sizeX = spanFor(offsetX);
        int sizeY = spanFor(centerY);
        int sizeZ = spanFor(offsetZ);
        ClipboardEntityChange mob = entity(asset, scale,
                (sizeX + 1) / 2f - offsetX, (sizeY + 1) / 2f - centerY, (sizeZ + 1) / 2f - offsetZ);

        BuilderToolPrefabPreview packet = new BuilderToolPrefabPreview();
        packet.entityChanges = new ClipboardEntityChange[]{
                mob, entity(asset, MARKER_SCALE, 0, 0, 0), entity(asset, MARKER_SCALE, sizeX, sizeY, sizeZ)
        };
        packet.spinSpeed = SPIN_SPEED;
        packet.previewScale = PREVIEW_SCALE;
        return packet;
    }

    private static int spanFor(float offset) {
        int span = 1;
        while ((span + 1) / 2f - offset < 0 || (span + 1) / 2f - offset > span) span++;
        return span;
    }

    private static ClipboardEntityChange entity(ModelAsset asset, float scale, float x, float y, float z) {
        ClipboardEntityChange entity = new ClipboardEntityChange();
        entity.x = x;
        entity.y = y;
        entity.z = z;
        entity.model = Model.createStaticScaledModel(asset, scale).toPacket();
        entity.bodyOrientation = new Direction(FACING_YAW, 0f, 0f);
        entity.lookOrientation = new Direction(FACING_YAW, 0f, 0f);
        return entity;
    }

    public static final class Control {
        private final String selector;
        private boolean draggable;

        public Control(@Nonnull String selector) {
            this.selector = selector;
        }

        public void bind(@Nonnull UIEventBuilder events) {
            events.addEventBinding(CustomUIEventBindingType.MouseEntered, selector + "Hover", EventData.of("Action", "modelEnter"), false);
        }

        public boolean handle(String action, @Nonnull Consumer<UICommandBuilder> update) {
            if (!"modelEnter".equals(action)) return false;
            if (draggable) return true;
            draggable = true;
            UICommandBuilder cmd = new UICommandBuilder();
            for (String property : new String[]{"AllowDragYaw", "AllowDragPitch", "AllowZoom"}) {
                cmd.set(selector + "Hover #MobModel." + property, true);
            }
            update.accept(cmd);
            return true;
        }
    }
}
