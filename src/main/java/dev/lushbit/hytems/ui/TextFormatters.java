package dev.lushbit.hytems.ui;

import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.modules.i18n.I18nModule;
import dev.lushbit.hytems.HytemsPlugin;
import dev.lushbit.hytems.asset.BossRegistry;
import dev.lushbit.hytems.asset.MobCatalog;
import dev.lushbit.hytems.asset.PrefabDropMetadataRegistry;

import java.util.Locale;

public final class TextFormatters {
    private TextFormatters() {
    }

    public static String resourceTypeName(String resourceTypeId) {
        if (resourceTypeId == null) return "Unknown";
        return humanize(stripNamespace(resourceTypeId));
    }

    public static String itemName(String itemId) {
        if (itemId == null) return "Unknown Item";
        String name = stripNamespace(itemId);
        if (name.startsWith("Bench_")) {
            return benchName(name.substring("Bench_".length()));
        }
        return humanize(trimGeneratedSuffix(name));
    }

    public static String benchName(String benchCore) {
        if (benchCore == null || benchCore.isEmpty()) return "Unknown Bench";
        if (benchCore.equalsIgnoreCase("Workbench") || benchCore.equalsIgnoreCase("WorkBench")) {
            return "Workbench";
        }
        return humanize(benchCore) + " Bench";
    }

    public static String mobName(String mobType) {
        return mobName(mobType, I18nModule.DEFAULT_LANGUAGE);
    }

    public static String mobName(String mobType, String language) {
        if (mobType == null) return "Unknown";
        BossRegistry.BossInfo boss = BossRegistry.forMob(mobType);
        if (boss != null && boss.representativeMobId().equalsIgnoreCase(mobType)) return BossText.name(language, boss);
        String name = MobCatalog.displayName(mobType, language);
        return name != null ? name : humanize(trimGeneratedSuffix(mobType));
    }

    public static String itemDisplayName(String itemId) {
        String name = translatedItemName(itemId);
        return name != null ? name : itemName(itemId);
    }

    private static String translatedItemName(String itemId) {
        Item item = itemId == null || HytemsPlugin.ITEMS == null ? null : HytemsPlugin.ITEMS.get(itemId);
        return item == null ? null : message(item.getTranslationKey());
    }

    private static String message(String key) {
        try {
            String name = key == null || key.isEmpty() ? null : I18nModule.get().getMessage(I18nModule.DEFAULT_LANGUAGE, key);
            return name == null || name.isBlank() || name.equals(key) ? null : name;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String cropSourceName(String cropType, String cropVariant) {
        if (cropType == null) return "Unknown Crop";
        String normalizedType = trimGeneratedSuffix(stripNamespace(cropType));
        String base = message("server.items.Plant_Crop_" + normalizedType + ".name");
        if (base == null) base = message("server.items.Plant_Crop_" + normalizedType + "_Block.name");
        if (base == null) base = humanize(normalizedType);
        if (cropVariant == null || cropVariant.isEmpty()) {
            return base;
        }
        return humanize(cropVariant) + " " + base;
    }

    public static String structureName(String sourceName) {
        if (sourceName == null || sourceName.isEmpty()) return "Unknown Structure";

        String value = trimGeneratedSuffix(stripNamespace(sourceName));
        if (value.toLowerCase(Locale.ENGLISH).startsWith("portals_")) {
            return humanize(value.substring("Portals_".length())) + " Portal";
        }
        String container = PrefabDropMetadataRegistry.containerNameForSource(value);
        if (container != null) {
            String compact = compactStructureLootName(container);
            return "Structure Loot".equalsIgnoreCase(compact) ? compact : compact + " Loot";
        }
        return humanize(value) + " Chest";
    }

    public static String containerName(String sourceName) {
        if (sourceName == null || sourceName.isEmpty()) return "Unknown Container";

        String value = trimGeneratedSuffix(stripNamespace(sourceName));
        value = value.replaceFirst("(?i)^container_", "");
        value = value.replaceFirst("(?i)^furniture_", "");
        if (value.equalsIgnoreCase("Empty")) {
            return "Empty Container";
        }
        if (value.startsWith("Pot_")) {
            return sizeAwareLabel(value.substring("Pot_".length()), "Pot");
        }
        if (value.startsWith("Jar_")) {
            return sizeAwareLabel(value.substring("Jar_".length()), "Jar");
        }
        return humanize(value);
    }

    public static String objectiveName(String sourceName) {
        if (sourceName == null || sourceName.isEmpty()) return "Unknown Objective";
        return humanize(trimGeneratedSuffix(stripNamespace(sourceName)));
    }

    public static String resourceSourceName(String sourceName) {
        if (sourceName == null || sourceName.isEmpty()) return "Unknown Resource";

        String value = trimGeneratedSuffix(stripNamespace(sourceName));
        if (value.startsWith("Rubble_")) {
            return sizeAwareLabel(value.substring("Rubble_".length()), "Rubble");
        }
        if (value.startsWith("Rock_Crystal_")) {
            return sizeAwareLabel(value.substring("Rock_Crystal_".length()), "Crystal");
        }
        if (value.startsWith("Rock_")) {
            return sizeAwareLabel(value.substring("Rock_".length()), "Rock");
        }
        if (value.startsWith("Soil_")) {
            return sizeAwareLabel(value.substring("Soil_".length()), "Soil");
        }
        return humanize(value);
    }

    public static String plantSourceName(String sourceName) {
        if (sourceName == null || sourceName.isEmpty()) return "Unknown Plant";

        String value = trimGeneratedSuffix(stripNamespace(sourceName)).replaceFirst("(?i)^plant_", "");
        value = value.replaceAll("(?i)_harvest$", "");
        if (value.startsWith("Bush_Berry_")) {
            return humanize(value.substring("Bush_Berry_".length())) + " Berry Bush";
        }
        return humanize(value);
    }

    public static String materialSourceName(String sourceName) {
        if (sourceName == null || sourceName.isEmpty()) return "Unknown Material";

        String value = trimGeneratedSuffix(stripNamespace(sourceName));
        value = value.replaceAll("(?i)_harvest$", "");
        value = value.replaceAll("_[0-9]+$", "");
        return humanize(value);
    }

    public static String woodSourceName(String sourceName) {
        if (sourceName == null || sourceName.isEmpty()) return "Unknown Wood Source";

        String value = trimGeneratedSuffix(stripNamespace(sourceName));
        if (value.equalsIgnoreCase("Bark")) {
            return "Tree Bark";
        }
        if (value.startsWith("Wood_")) {
            value = value.substring("Wood_".length());
        }
        if (value.startsWith("Tree_")) {
            value = value.substring("Tree_".length());
        }
        if (value.equalsIgnoreCase("Leaves_Physics")) {
            return "Leaves";
        }
        return humanize(value);
    }

    public static String trapSourceName(String sourceName) {
        if (sourceName == null || sourceName.isEmpty()) return "Unknown Trap";

        String value = trimGeneratedSuffix(stripNamespace(sourceName));
        if (value.toLowerCase(Locale.ENGLISH).startsWith("drops_fishing_trap_")) {
            String suffix = value.substring("Drops_Fishing_Trap_".length());
            return suffix.isEmpty() ? "Fishing Trap" : humanize(suffix) + " Fishing Trap";
        }
        return humanize(value);
    }

    public static String specialSourceName(String sourceName) {
        if (sourceName == null || sourceName.isEmpty()) return "Unknown Source";

        String value = trimGeneratedSuffix(stripNamespace(sourceName));
        if (value.toLowerCase(Locale.ENGLISH).contains("inventory")) {
            return "NPC Inventory";
        }
        return humanize(value);
    }

    public static String compactStructureLootName(String containerDisplayName) {
        if (containerDisplayName == null || containerDisplayName.isEmpty()) {
            return "Structure Loot";
        }

        String value = containerDisplayName.trim();
        value = value.replaceAll("(?i)\\s+loot$", "");
        value = value.replaceAll("(?i)^(small|medium|large|epic|rare|common|uncommon|legendary)\\s+", "");
        value = value.replaceAll("(?i)\\s+(small|medium|large|epic|rare|common|uncommon|legendary)$", "");

        return value.isEmpty() ? "Structure Loot" : value;
    }

    public static String dropSourceName(String dropSourceId) {
        if (dropSourceId == null) return "Unknown";

        String name = trimGeneratedSuffix(stripNamespace(dropSourceId));
        if (name.toLowerCase(Locale.ENGLISH).startsWith("drop_")) {
            name = name.substring(5);
        }
        if (name.toLowerCase(Locale.ENGLISH).startsWith("drops_")) {
            name = name.substring(6);
        }

        return humanize(name);
    }

    private static String stripNamespace(String value) {
        return value.contains(":") ? value.substring(value.indexOf(":") + 1) : value;
    }

    private static String trimGeneratedSuffix(String value) {
        String trimmed = value;
        String[] markers = new String[] {
                "_State_Definitions",
                "_Gathering_Breaking_DropList",
                "_Breaking_DropList",
                "_DropList_Container",
                "_DropList"
        };

        for (String marker : markers) {
            int index = trimmed.indexOf(marker);
            if (index > 0) {
                trimmed = trimmed.substring(0, index);
                break;
            }
        }

        return trimmed;
    }

    private static String sizeAwareLabel(String value, String suffix) {
        String[] tokens = value.split("_");
        if (tokens.length == 0) {
            return suffix;
        }

        String lastToken = tokens[tokens.length - 1];
        boolean hasSizeSuffix = lastToken.equalsIgnoreCase("Small")
                || lastToken.equalsIgnoreCase("Medium")
                || lastToken.equalsIgnoreCase("Large")
                || lastToken.equalsIgnoreCase("Tall");

        if (!hasSizeSuffix) {
            return humanize(value) + " " + suffix;
        }

        StringBuilder base = new StringBuilder();
        for (int i = 0; i < tokens.length - 1; i++) {
            if (i > 0) {
                base.append('_');
            }
            base.append(tokens[i]);
        }

        return humanize(lastToken + "_" + base) + " " + suffix;
    }

    public static String humanize(String value) {
        StringBuilder result = new StringBuilder();
        boolean capitalizeNext = true;

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '_' || c == '-') {
                result.append(' ');
                capitalizeNext = true;
            } else if (capitalizeNext) {
                result.append(Character.toUpperCase(c));
                capitalizeNext = false;
            } else if (Character.isUpperCase(c) && i > 0 && !Character.isUpperCase(value.charAt(i - 1))) {
                result.append(' ').append(c);
            } else {
                result.append(c);
            }
        }

        return result.toString().trim();
    }
}
