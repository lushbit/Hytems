package dev.lushbit.hytems.ui;

import com.hypixel.hytale.server.core.asset.common.CommonAssetRegistry;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import dev.lushbit.hytems.asset.MobCatalog;
import dev.lushbit.hytems.asset.MobMetadataRegistry;
import dev.lushbit.hytems.asset.NpcRoles;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class MobPortraitResolver {
    private static final String FALLBACK_PORTRAIT_PATH = "hytems/textures/mob_missing.png";
    private static final String ICON_BASE_PATH = "Icons/ModelsGenerated/";
    private static final Map<String, String> PORTRAIT_ALIASES = Map.of(
            "Spectre_Void", "Void_Spectre",
            "Spawn_Void", "Void_Spawn_Entombed"
    );
    private static final String INSTANCE_PREFIX = "(?i)^(Cinematic|Coffer|Dungeon|Temple|Tamed)_";

    private MobPortraitResolver() {
    }

    public static void show(UICommandBuilder cmd, String selector, String mobType) {
        String icon = iconPath(mobType);
        cmd.set(selector + "Icon.Visible", icon != null);
        cmd.set(selector + ".Visible", icon == null);
        if (icon != null) {
            cmd.set(selector + "Icon.AssetPath", icon);
        } else {
            cmd.set(selector + ".Background", FALLBACK_PORTRAIT_PATH);
        }
    }

    public static String iconPath(String mobType) {
        if (mobType == null || mobType.isEmpty()) return null;
        for (String member : MobCatalog.members(mobType)) {
            String icon = NpcRoles.get(member).iconPath();
            if (icon != null) return icon;
        }
        if (NpcRoles.builderInfo(mobType) != null && !NpcRoles.isBaseGame(mobType)) return null;

        String stripped = stripNamespace(mobType);
        String icon = firstExistingIcon(directCandidates(mobType, stripped));
        return icon != null ? icon : firstExistingIcon(fallbackCandidates(stripped));
    }

    private static String firstExistingIcon(List<String> candidates) {
        for (String candidate : candidates) {
            String path = ICON_BASE_PATH + candidate + ".png";
            if (CommonAssetRegistry.hasCommonAsset(path)) return path;
        }
        return null;
    }

    private static List<String> directCandidates(String mobType, String stripped) {
        List<String> candidates = new ArrayList<>();
        addCandidate(candidates, mobType);
        addCandidate(candidates, stripped);
        addCandidate(candidates, PORTRAIT_ALIASES.get(stripped));
        PORTRAIT_ALIASES.forEach((oldId, newId) -> {
            if (newId.equalsIgnoreCase(stripped)) addCandidate(candidates, oldId);
        });
        addCandidate(candidates, stripped.replaceFirst(INSTANCE_PREFIX, ""));
        return candidates;
    }

    private static List<String> fallbackCandidates(String stripped) {
        List<String> candidates = new ArrayList<>();
        for (String hint : MobMetadataRegistry.portraitHints(stripped)) {
            addCandidate(candidates, hint);
        }
        addCandidate(candidates, stripped.replaceFirst("(?i)^drop_", ""));
        addCandidate(candidates, stripped.replaceFirst("(?i)^drops_", ""));

        String simplified = stripped;
        simplified = simplified.replaceFirst("(?i)_temp_.*$", "");
        simplified = simplified.replaceFirst("(?i)_random_.*$", "");
        simplified = simplified.replaceFirst("(?i)_(harvest|produce|poop|drop|drops)$", "");
        addCandidate(candidates, simplified);

        int underscore = simplified.lastIndexOf('_');
        while (underscore > 0) {
            simplified = simplified.substring(0, underscore);
            addCandidate(candidates, simplified);
            underscore = simplified.lastIndexOf('_');
        }

        return candidates;
    }

    private static void addCandidate(List<String> candidates, String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        String normalized = normalizeCandidate(value);
        if (!normalized.isEmpty() && !candidates.contains(normalized)) {
            candidates.add(normalized);
        }
    }

    private static String normalizeCandidate(String value) {
        String raw = stripNamespace(value).replace('\\', '/').trim();
        if (raw.isEmpty()) {
            return "";
        }

        if (raw.contains("/")) {
            String[] parts = raw.split("/");
            raw = parts[parts.length - 1];
        }

        return raw.replaceAll("[^A-Za-z0-9_]", "");
    }

    private static String stripNamespace(String value) {
        return value != null && value.contains(":")
                ? value.substring(value.indexOf(':') + 1)
                : value;
    }
}
