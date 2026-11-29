package dev.lushbit.hytems.ui.hud;

import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.MaterialQuantity;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.protocol.ItemResourceType;
import com.hypixel.hytale.server.core.event.events.ecs.InventoryChangeEvent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import dev.lushbit.hytems.HytemsPlugin;

import javax.annotation.Nonnull;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class PinnedItemsInventoryTracker {
    
    private static final long UPDATE_THROTTLE = 250L;
    private static final Map<UUID, Long> updateTimestamps = new ConcurrentHashMap<>();
    private static final Map<UUID, Map<String, Integer>> cachedInventories = new ConcurrentHashMap<>();
    private static final Set<UUID> pendingRefreshes = ConcurrentHashMap.newKeySet();
    
    public static void onInventoryChange(int entityId, ArchetypeChunk<EntityStore> chunk, Store<EntityStore> store, CommandBuffer<EntityStore> buffer, InventoryChangeEvent event) {
        Ref<EntityStore> ref = chunk.getReferenceTo(entityId);
        if (ref == null || !ref.isValid()) return;
        
        Player player = store.getComponent(ref, Player.getComponentType());
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        
        if (player == null || playerRef == null) return;
        if (HytemsPlugin.playerDataManager.getPinnedCount(playerRef) == 0) return;
        
        UUID playerId = playerRef.getUuid();
        long waitMs = remainingThrottle(playerId);
        if (waitMs > 0) {
            scheduleTrailingRefresh(playerRef, store, ref, waitMs);
            return;
        }

        refreshIfChanged(playerRef, store, ref);
    }

    private static void refreshIfChanged(PlayerRef playerRef, Store<EntityStore> store, Ref<EntityStore> ref) {
        UUID playerId = playerRef.getUuid();
        Map<String, Integer> current = scanPlayerInventory(store, ref);
        Map<String, Integer> cached = cachedInventories.get(playerId);

        if (cached == null || !current.equals(cached)) {
            updateTimestamps.put(playerId, System.currentTimeMillis());
            cachedInventories.put(playerId, current);
            refreshHud(playerRef, store, ref);
        }
    }

    private static void scheduleTrailingRefresh(PlayerRef playerRef, Store<EntityStore> store,
                                                Ref<EntityStore> ref, long delayMs) {
        UUID playerId = playerRef.getUuid();
        if (!pendingRefreshes.add(playerId)) return;
        try {
            World world = store.getExternalData().getWorld();
            HytemsPlugin.get().getTaskRegistry().schedule(() -> {
                pendingRefreshes.remove(playerId);
                world.execute(() -> {
                    if (!ref.isValid() || HytemsPlugin.playerDataManager.getPinnedCount(playerRef) == 0) return;
                    refreshIfChanged(playerRef, store, ref);
                });
            }, delayMs, TimeUnit.MILLISECONDS);
        } catch (RuntimeException e) {
            pendingRefreshes.remove(playerId);
        }
    }

    private static long remainingThrottle(UUID playerId) {
        Long lastUpdate = updateTimestamps.get(playerId);
        if (lastUpdate == null) return 0L;
        return Math.max(0L, UPDATE_THROTTLE - (System.currentTimeMillis() - lastUpdate));
    }
    
    public static Map<String, Integer> scanPlayerInventory(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref) {
        Map<String, Integer> items = new HashMap<>();
        
        InventoryComponent.getCombined(store, ref, InventoryComponent.EVERYTHING).forEach((slot, stack) -> {
            if (stack != null && stack.getItemId() != null) {
                items.merge(stack.getItemId(), stack.getQuantity(), Integer::sum);
            }
        });
        
        return items;
    }
    
    public static void refreshHud(PlayerRef playerRef, Store<EntityStore> store, Ref<EntityStore> ref) {
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player != null) {
            PinnedItemsHud hud = new PinnedItemsHud(playerRef, HytemsPlugin.playerDataManager, store, ref);
            player.getHudManager().addCustomHud(playerRef, hud);
        }
    }

    public static int countIngredient(@Nonnull MaterialQuantity ingredient,
                                      @Nonnull Map<String, Integer> inventory) {
        if (ingredient.getItemId() != null) {
            return inventory.getOrDefault(ingredient.getItemId(), 0);
        }
        String resourceTypeId = ingredient.getResourceTypeId();
        if (resourceTypeId == null) return 0;

        int total = 0;
        for (Map.Entry<String, Integer> entry : inventory.entrySet()) {
            if (ingredient.isItemExcluded(entry.getKey())) continue;
            Item item = HytemsPlugin.ITEMS.get(entry.getKey());
            if (item == null || item.getResourceTypes() == null) continue;
            for (ItemResourceType resourceType : item.getResourceTypes()) {
                if (resourceType != null && resourceType.id != null
                        && resourceType.id.equalsIgnoreCase(resourceTypeId)) {
                    total += entry.getValue() * Math.max(1, resourceType.quantity);
                    break;
                }
            }
        }
        return total;
    }
    
    public static void clearCache(UUID playerId) {
        updateTimestamps.remove(playerId);
        cachedInventories.remove(playerId);
        pendingRefreshes.remove(playerId);
    }
}

