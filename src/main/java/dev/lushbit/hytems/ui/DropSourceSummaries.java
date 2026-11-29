package dev.lushbit.hytems.ui;
import dev.lushbit.hytems.asset.DropSourceParser;
import dev.lushbit.hytems.asset.PrefabDropMetadataRegistry;
import dev.lushbit.hytems.asset.MobMetadataRegistry;
import dev.lushbit.hytems.asset.NpcRoles;

import javax.annotation.Nonnull;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class DropSourceSummaries {
    private static final Set<String> EXCLUDED_DROP_SOURCE_NAMES = Set.of(
            "wildlife",
            "flying wildlife",
            "swimming wildlife"
    );

    private DropSourceSummaries() {
    }

    public static boolean shouldDisplayInMobCarousel(@Nonnull DisplayDropSource summary) {
        return summary.kind == DropSourceParser.DropSourceKind.MOB
                && !isExcludedDropSource(summary);
    }

    public static boolean shouldDisplayInOtherDrops(@Nonnull DisplayDropSource summary) {
        return summary.kind != DropSourceParser.DropSourceKind.MOB
                && !isExcludedDropSource(summary);
    }

    public static List<DisplayDropSource> summarize(List<String> dropSources, String language) {
        Map<String, DisplayDropSource> summaries = new LinkedHashMap<>();
        if (dropSources == null) {
            return new ArrayList<>();
        }

        for (String dropSourceId : dropSources) {
            for (DropSourceParser.ParsedDropSource parsed : expandDropSource(dropSourceId)) {
                String displayName = displayName(parsed, language);
                String groupingKey = groupingKey(parsed, displayName);

                DisplayDropSource summary = summaries.computeIfAbsent(
                        groupingKey,
                        ignored -> new DisplayDropSource(parsed.kind, displayName, parsed)
                );

                if (parsed.kind == DropSourceParser.DropSourceKind.STRUCTURE) {
                    PrefabDropMetadataRegistry.PrefabDropMetadata metadata = PrefabDropMetadataRegistry.lookup(parsed.rawName);
                    if (metadata.hasStructureLabels()) {
                        summary.structureLabels.addAll(metadata.structureLabels());
                    }
                }

                if (parsed.hasZoneContext()) {
                    summary.zoneData.computeIfAbsent(parsed.zone, ignored -> new ArrayList<>());
                    if (parsed.tier != null) {
                        summary.zoneData.get(parsed.zone).add(parsed.tier);
                    }
                }
            }
        }

        List<DisplayDropSource> ordered = suppressGenericMobEntries(new ArrayList<>(summaries.values()));
        ordered.sort((a, b) -> {
            int kindCompare = Integer.compare(kindOrder(a.kind), kindOrder(b.kind));
            if (kindCompare != 0) {
                return kindCompare;
            }
            return String.CASE_INSENSITIVE_ORDER.compare(a.displayName, b.displayName);
        });
        return ordered;
    }

    private static List<DropSourceParser.ParsedDropSource> expandDropSource(String dropSourceId) {
        DropSourceParser.ParsedDropSource parsed = DropSourceParser.parse(dropSourceId);
        List<String> actualMobs = MobMetadataRegistry.mobIdsForDropList(dropSourceId);
        if (actualMobs.isEmpty()) return List.of(parsed);

        List<DropSourceParser.ParsedDropSource> expanded = new ArrayList<>();
        for (String mobId : actualMobs) {
            DropSourceParser.ParsedDropSource mob = new DropSourceParser.ParsedDropSource();
            mob.kind = DropSourceParser.DropSourceKind.MOB;
            mob.rawId = parsed.rawId;
            mob.normalizedId = parsed.normalizedId;
            mob.rawName = parsed.rawName;
            mob.topLevelCategory = parsed.topLevelCategory;
            mob.subCategory = parsed.subCategory;
            mob.sourceName = mobId;
            mob.mobType = mobId;
            mob.zone = parsed.zone;
            mob.tier = parsed.tier;
            expanded.add(mob);
        }
        return expanded;
    }

    private static int kindOrder(DropSourceParser.DropSourceKind kind) {
        switch (kind) {
            case MOB:
                return 0;
            case CROP:
                return 1;
            case STRUCTURE:
                return 2;
            case CONTAINER:
                return 3;
            case RESOURCE:
                return 4;
            case PLANT:
                return 5;
            case MATERIAL:
                return 6;
            case WOOD:
                return 7;
            case OBJECTIVE:
                return 8;
            case TRAP:
                return 9;
            case SPECIAL:
                return 10;
            default:
                return 11;
        }
    }

    private static String groupingKey(DropSourceParser.ParsedDropSource parsed, String displayName) {
        if (parsed.kind == DropSourceParser.DropSourceKind.CROP
                || parsed.kind == DropSourceParser.DropSourceKind.MOB
                || parsed.kind == DropSourceParser.DropSourceKind.STRUCTURE
                || parsed.kind == DropSourceParser.DropSourceKind.RESOURCE) {
            return parsed.kind.name() + ":" + displayName;
        }

        return parsed.kind.name() + ":" + displayName + ":" + (parsed.normalizedId != null ? parsed.normalizedId : "");
    }

    private static String displayName(DropSourceParser.ParsedDropSource parsed, String language) {
        switch (parsed.kind) {
            case CROP:
                return TextFormatters.cropSourceName(parsed.cropType, parsed.cropZone);
            case MOB:
                return TextFormatters.mobName(parsed.mobType != null ? parsed.mobType : parsed.sourceName, language);
            case STRUCTURE:
                PrefabDropMetadataRegistry.PrefabDropMetadata metadata = PrefabDropMetadataRegistry.lookup(parsed.rawName);
                if (metadata.hasContainerDisplayName()) {
                    String compact = TextFormatters.compactStructureLootName(metadata.containerDisplayName());
                    if ("Structure Loot".equalsIgnoreCase(compact)) {
                        return compact;
                    }
                    return compact + " Loot";
                }
                return TextFormatters.structureName(parsed.sourceName);
            case CONTAINER:
                return TextFormatters.containerName(parsed.sourceName);
            case OBJECTIVE:
                return TextFormatters.objectiveName(parsed.sourceName);
            case RESOURCE:
                return TextFormatters.resourceSourceName(parsed.sourceName);
            case PLANT:
                return TextFormatters.plantSourceName(parsed.sourceName);
            case MATERIAL:
                return TextFormatters.materialSourceName(parsed.sourceName);
            case WOOD:
                return TextFormatters.woodSourceName(parsed.sourceName);
            case TRAP:
                return TextFormatters.trapSourceName(parsed.sourceName);
            case SPECIAL:
                return TextFormatters.specialSourceName(parsed.sourceName);
            default:
                return TextFormatters.dropSourceName(parsed.rawName != null ? parsed.rawName : parsed.sourceName);
        }
    }

    private static List<DisplayDropSource> suppressGenericMobEntries(List<DisplayDropSource> summaries) {
        List<DisplayDropSource> filtered = new ArrayList<>(summaries);
        filtered.removeIf(candidate -> {
            if (candidate.kind != DropSourceParser.DropSourceKind.MOB || isRole(candidate)) return false;
            String name = " " + candidate.displayName.toLowerCase(Locale.ENGLISH) + " ";
            return summaries.stream().anyMatch(other -> other != candidate
                    && other.kind == DropSourceParser.DropSourceKind.MOB && isRole(other)
                    && (" " + other.displayName.toLowerCase(Locale.ENGLISH) + " ").contains(name));
        });
        return filtered;
    }

    private static boolean isRole(DisplayDropSource summary) {
        return summary.previewSource != null && NpcRoles.builderInfo(summary.previewSource.mobType) != null;
    }

    private static boolean isExcludedDropSource(@Nonnull DisplayDropSource summary) {
        String normalizedDisplayName = summary.displayName.toLowerCase(Locale.ENGLISH).trim();
        if (EXCLUDED_DROP_SOURCE_NAMES.contains(normalizedDisplayName)) {
            return true;
        }

        String mobType = summary.previewSource != null ? summary.previewSource.mobType : null;
        if (mobType != null && EXCLUDED_DROP_SOURCE_NAMES.contains(
                TextFormatters.mobName(mobType).toLowerCase(Locale.ENGLISH).trim())) {
            return true;
        }

        String rawName = summary.previewSource != null ? summary.previewSource.rawName : null;
        if (rawName == null || rawName.isEmpty()) {
            return false;
        }

        String normalizedRawName = rawName
                .replaceFirst("(?i)^drops?_", "")
                .replace('_', ' ')
                .toLowerCase(Locale.ENGLISH)
                .trim();
        return EXCLUDED_DROP_SOURCE_NAMES.contains(normalizedRawName);
    }

    public static final class DisplayDropSource {
        public final DropSourceParser.DropSourceKind kind;
        public final String displayName;
        public final DropSourceParser.ParsedDropSource previewSource;
        public final Map<String, List<Integer>> zoneData = new LinkedHashMap<>();
        public final Set<String> structureLabels = new LinkedHashSet<>();

        private DisplayDropSource(DropSourceParser.DropSourceKind kind, String displayName,
                                  DropSourceParser.ParsedDropSource previewSource) {
            this.kind = kind;
            this.displayName = displayName;
            this.previewSource = previewSource;
        }

        public String fullLabel() {
            if (this.structureLabels.isEmpty()) {
                return this.displayName;
            }

            List<String> labels = new ArrayList<>(this.structureLabels);
            labels.sort(String.CASE_INSENSITIVE_ORDER);
            return this.displayName + " (" + String.join(", ", labels) + ")";
        }

        public String primaryLabel() {
            return this.displayName;
        }

        public String secondaryLabel() {
            if (this.structureLabels.isEmpty()) {
                return "";
            }

            List<String> labels = new ArrayList<>(this.structureLabels);
            labels.sort(String.CASE_INSENSITIVE_ORDER);
            return String.join(", ", labels);
        }

        public boolean hasZoneData() {
            return !this.zoneData.isEmpty();
        }
    }
}
