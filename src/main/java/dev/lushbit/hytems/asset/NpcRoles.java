package dev.lushbit.hytems.asset;

import com.hypixel.hytale.assetstore.AssetPack;
import com.hypixel.hytale.server.core.asset.AssetModule;
import com.hypixel.hytale.server.core.asset.common.CommonAssetRegistry;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.modules.i18n.I18nModule;
import com.hypixel.hytale.server.npc.NPCPlugin;
import com.hypixel.hytale.server.npc.asset.builder.Builder;
import com.hypixel.hytale.server.npc.asset.builder.BuilderInfo;
import com.hypixel.hytale.server.npc.asset.builder.BuilderManager;
import com.hypixel.hytale.server.npc.asset.builder.holder.ValueHolder;
import com.hypixel.hytale.server.npc.role.Role;
import com.hypixel.hytale.server.npc.role.builders.BuilderRole;
import com.hypixel.hytale.server.npc.role.builders.BuilderRoleVariant;
import com.hypixel.hytale.server.npc.util.expression.ExecutionContext;
import com.hypixel.hytale.server.npc.util.expression.Scope;
import com.hypixel.hytale.server.spawning.ISpawnableWithModel;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class NpcRoles {
    private static final RoleInfo UNRESOLVED = new RoleInfo(false, false, null, null, null, null, null, Collections.emptyList());
    private static final Map<String, RoleInfo> CACHE = new ConcurrentHashMap<>();
    private static final int MAX_VARIANT_DEPTH = 16;

    private NpcRoles() {
    }

    public record RoleInfo(boolean resolved, boolean spawnable, String modelId, String iconPath, String nameKey,
                           String dropList, Integer maxHealth, List<String> equipment) {
    }

    public static void invalidate() {
        CACHE.clear();
    }

    public static RoleInfo get(String roleId) {
        if (roleId == null || roleId.isEmpty()) return UNRESOLVED;
        RoleInfo cached = CACHE.get(roleId);
        if (cached != null) return cached;
        RoleInfo loaded = load(roleId);
        CACHE.put(roleId, loaded);
        return loaded;
    }

    public static String name(String roleId, String language) {
        String key = get(roleId).nameKey();
        if (key == null || key.isEmpty() || key.contains(".Template")) return null;
        String name = message(language, key);
        return name != null ? name : message(I18nModule.DEFAULT_LANGUAGE, key);
    }

    private static String message(String language, String key) {
        try {
            String value = language == null ? null : I18nModule.get().getMessage(language, key);
            return value == null || value.isBlank() || value.equals(key) ? null : value;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static boolean isBaseGame(String roleId) {
        try {
            AssetPack base = AssetModule.get().getBaseAssetPack();
            return base != null && base.getName().equals(packName(roleId));
        } catch (Exception | LinkageError e) {
            return false;
        }
    }

    public static String packName(String roleId) {
        try {
            BuilderInfo info = builderInfo(roleId);
            AssetPack pack = info == null || info.getPath() == null ? null : AssetModule.get().findAssetPackForPath(info.getPath());
            return pack == null ? "" : pack.getName();
        } catch (Exception | LinkageError e) {
            return "";
        }
    }

    public static BuilderInfo builderInfo(String roleId) {
        try {
            NPCPlugin plugin = NPCPlugin.get();
            BuilderManager manager = plugin == null ? null : plugin.getBuilderManager();
            if (manager == null || !manager.getNameToIndexMap().containsKey(roleId)) return null;
            return manager.tryGetBuilderInfo(manager.getNameToIndexMap().getInt(roleId));
        } catch (Exception | LinkageError e) {
            return null;
        }
    }

    private static RoleInfo load(String roleId) {
        try {
            BuilderInfo info = builderInfo(roleId);
            Builder<?> builder = info == null ? null : info.getBuilder();
            if (builder == null || builder.category() != Role.class) return UNRESOLVED;
            if (!builder.isSpawnable() || !(builder instanceof ISpawnableWithModel spawnable)) {
                return new RoleInfo(false, builder.isSpawnable(), null, null, null, null, null, Collections.emptyList());
            }

            ExecutionContext context = new ExecutionContext();
            context.setScope(spawnable.createExecutionScope());
            Scope modifierScope = spawnable.createModifierScope(context);
            String modelId = spawnable.getSpawnModelName(context, modifierScope);
            String nameKey = spawnable.getNameTranslationKey(context, modifierScope);
            String icon = iconPath(modelId);
            if (icon != null && isBorrowedIcon(icon, modelId)) {
                String memoryIcon = memoryIcon(roleId, spawnable.getMemoriesNameOverride(context, modifierScope));
                if (memoryIcon != null) icon = memoryIcon;
            }

            BuilderRole root = rootRole(builder);
            if (root == null) {
                return new RoleInfo(false, true, modelId, icon, nameKey, null, null, Collections.emptyList());
            }
            if (modifierScope != null) context.setScope(modifierScope);
            ExecutionContext defaults = new ExecutionContext();
            defaults.setScope(root.createExecutionScope());

            String dropList = value(root, "dropListId", context) instanceof String text && !text.isEmpty() ? text : null;
            Integer maxHealth = value(root, "maxHealth", context) instanceof Number number ? number.intValue() : null;
            List<String> equipment = new ArrayList<>();
            boolean isVariant = builder != root;
            for (String slot : List.of("hotbarItems", "offHandItems")) {
                addEquipment(equipment, root, slot, context, isVariant ? defaults : null);
            }
            if (readField(root, "armor") instanceof String[] armor) addItems(equipment, armor);
            return new RoleInfo(true, true, modelId, icon, nameKey, dropList, maxHealth,
                    Collections.unmodifiableList(equipment));
        } catch (Exception | LinkageError e) {
            return UNRESOLVED;
        }
    }

    private static BuilderRole rootRole(Builder<?> builder) {
        Builder<?> cursor = builder;
        BuilderManager manager = NPCPlugin.get().getBuilderManager();
        for (int depth = 0; depth < MAX_VARIANT_DEPTH && cursor instanceof BuilderRoleVariant variant; depth++) {
            cursor = manager.getCachedBuilder(variant.getReferenceIndex(), Role.class);
        }
        return cursor instanceof BuilderRole role ? role : null;
    }

    private static void addEquipment(List<String> out, BuilderRole root, String slot, ExecutionContext context,
                                     ExecutionContext defaults) throws ReflectiveOperationException {
        if (!(value(root, slot, context) instanceof String[] items)) return;
        if (defaults != null && readField(root, slot) instanceof ValueHolder holder && !holder.isStatic()
                && java.util.Arrays.equals(items, (Object[]) value(root, slot, defaults))) return;
        addItems(out, items);
    }

    private static void addItems(List<String> out, String[] items) {
        for (String item : items) {
            if (item != null && !item.isEmpty() && !out.contains(item)) out.add(item);
        }
    }

    private static Object value(BuilderRole role, String fieldName, ExecutionContext context) throws ReflectiveOperationException {
        Object holder = readField(role, fieldName);
        return holder == null ? null
                : holder.getClass().getMethod("get", ExecutionContext.class).invoke(holder, context);
    }

    private static Object readField(BuilderRole role, String fieldName) throws ReflectiveOperationException {
        Field field = BuilderRole.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(role);
    }

    private static String iconPath(String modelId) {
        ModelAsset model = modelId == null ? null : ModelAsset.getAssetMap().getAsset(modelId);
        String icon = model == null ? null : model.getIcon();
        return icon != null && !icon.isEmpty() && CommonAssetRegistry.hasCommonAsset(icon) ? icon : null;
    }

    private static boolean isBorrowedIcon(String icon, String modelId) {
        return !icon.substring(icon.lastIndexOf('/') + 1).equalsIgnoreCase(modelId + ".png");
    }

    private static String memoryIcon(String roleId, String memoryName) {
        if (memoryName == null || memoryName.isEmpty() || !isBaseGame(roleId)) return null;
        String icon = "Icons/ModelsGenerated/" + memoryName + ".png";
        return CommonAssetRegistry.hasCommonAsset(icon) ? icon : null;
    }
}
