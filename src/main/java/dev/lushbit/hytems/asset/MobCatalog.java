package dev.lushbit.hytems.asset;

import com.hypixel.hytale.server.core.modules.i18n.I18nModule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class MobCatalog {
    private static final Data EMPTY = new Data(Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap());
    private static volatile Data data;
    private static volatile long generation;

    private MobCatalog() {
    }

    private record Entry(String id, Set<String> members, String qualifier) {
    }

    private record Data(List<String> ids, Map<String, Entry> byId, Map<String, String> representatives) {
    }

    public static void invalidate() {
        generation++;
        data = null;
    }

    public static List<String> ids() {
        return data().ids;
    }

    public static String representative(String roleId) {
        if (roleId == null) return "";
        return data().representatives.getOrDefault(key(roleId), roleId);
    }

    public static Set<String> members(String mobId) {
        Entry entry = data().byId.get(key(representative(mobId)));
        return entry != null ? entry.members : Set.of(mobId);
    }

    public static String displayName(String mobId, String language) {
        String id = representative(mobId);
        Entry entry = data().byId.get(key(id));
        String name = entry == null ? NpcRoles.name(id, language) : name(entry, language);
        if (name == null) return null;
        return entry == null || entry.qualifier == null ? name : name + " (" + entry.qualifier + ")";
    }

    private static String name(Entry entry, String language) {
        for (String member : entry.members) {
            String name = NpcRoles.name(member, language);
            if (name != null) return name;
        }
        return null;
    }

    private static Data data() {
        Data current = data;
        if (current != null) return current;
        synchronized (MobCatalog.class) {
            if (data == null) {
                long builtGeneration = generation;
                Data built = build();
                if (built.ids.isEmpty()) return EMPTY;
                if (builtGeneration != generation) return built;
                data = built;
            }
            Data built = data;
            return built != null ? built : EMPTY;
        }
    }

    private static Data build() {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        Map<String, Set<String>> groupsByModel = new LinkedHashMap<>();
        List<String> unnamed = new ArrayList<>();
        for (String roleId : MobMetadataRegistry.allRoleIds()) {
            if (!isMob(roleId)) continue;
            String name = NpcRoles.name(roleId, I18nModule.DEFAULT_LANGUAGE);
            String model = NpcRoles.get(roleId).modelId();
            boolean boss = BossRegistry.forMob(roleId) != null;
            if (!boss && name == null && model != null) {
                unnamed.add(roleId);
                continue;
            }
            String modelKey = NpcRoles.packName(roleId) + "|" + model;
            String group = boss || name == null ? "role|" + roleId : name + "|" + modelKey;
            groups.computeIfAbsent(group, ignored -> new ArrayList<>()).add(roleId);
            if (!boss && name != null) groupsByModel.computeIfAbsent(modelKey, ignored -> new LinkedHashSet<>()).add(group);
        }
        for (String roleId : unnamed) {
            Set<String> candidates = groupsByModel.getOrDefault(
                    NpcRoles.packName(roleId) + "|" + NpcRoles.get(roleId).modelId(), Set.of());
            String group = candidates.size() == 1 ? candidates.iterator().next() : "role|" + roleId;
            groups.computeIfAbsent(group, ignored -> new ArrayList<>()).add(roleId);
        }

        Map<String, Entry> byId = new LinkedHashMap<>();
        Map<String, String> representatives = new LinkedHashMap<>();
        for (List<String> group : groups.values()) {
            for (Set<String> members : splitByDrops(group)) {
                String id = members.iterator().next();
                byId.put(key(id), new Entry(id, members, null));
                for (String member : members) representatives.put(key(member), id);
            }
        }
        qualifyEqualNames(byId);

        Map<String, String> sortNames = new LinkedHashMap<>();
        for (Entry entry : byId.values()) {
            String name = name(entry, I18nModule.DEFAULT_LANGUAGE);
            sortNames.put(entry.id, (name == null ? entry.id.replace('_', ' ') : name)
                    + (entry.qualifier == null ? "" : " (" + entry.qualifier + ")"));
        }
        List<String> ids = new ArrayList<>(sortNames.keySet());
        ids.sort(Comparator.comparing((String id) -> sortNames.get(id), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(String.CASE_INSENSITIVE_ORDER));
        return new Data(Collections.unmodifiableList(ids), byId, representatives);
    }

    private static boolean isMob(String roleId) {
        NpcRoles.RoleInfo role = NpcRoles.get(roleId);
        if (!role.spawnable() || BossRegistry.isHiddenMember(roleId)) return false;
        if (BossRegistry.isRepresentative(roleId)) return true;
        String directory = MobMetadataRegistry.roleDirectory(roleId);
        for (String part : directory.split("/")) {
            if (part.startsWith("_")) return false;
        }
        if (!NpcRoles.isBaseGame(roleId)) return true;
        return !directory.isEmpty() && (NpcRoles.name(roleId, I18nModule.DEFAULT_LANGUAGE) != null || hasDrops(roleId));
    }

    private static List<Set<String>> splitByDrops(List<String> group) {
        List<String> sorted = new ArrayList<>(group);
        sorted.sort(Comparator.comparing((String id) -> !id.equalsIgnoreCase(NpcRoles.get(id).modelId()))
                .thenComparingInt(id -> id.split("_").length)
                .thenComparingInt(String::length)
                .thenComparing(String.CASE_INSENSITIVE_ORDER));
        Map<String, Set<String>> byDrops = new LinkedHashMap<>();
        for (String id : sorted) {
            if (hasDrops(id)) byDrops.computeIfAbsent(NpcRoles.get(id).dropList(), ignored -> new LinkedHashSet<>()).add(id);
        }
        Set<String> first = byDrops.isEmpty() ? new LinkedHashSet<>() : byDrops.values().iterator().next();
        if (byDrops.isEmpty()) byDrops.put("", first);
        for (String id : sorted) {
            if (!hasDrops(id)) first.add(id);
        }
        List<Set<String>> result = new ArrayList<>();
        for (Set<String> members : byDrops.values()) {
            Set<String> ordered = new LinkedHashSet<>(sorted);
            ordered.retainAll(members);
            result.add(Collections.unmodifiableSet(ordered));
        }
        return result;
    }

    static boolean hasDrops(String roleId) {
        String dropList = NpcRoles.get(roleId).dropList();
        return dropList != null && !dropList.equalsIgnoreCase("Empty");
    }

    private static void qualifyEqualNames(Map<String, Entry> byId) {
        Map<String, List<Entry>> byName = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Entry entry : byId.values()) {
            String name = name(entry, I18nModule.DEFAULT_LANGUAGE);
            if (name != null) byName.computeIfAbsent(name, ignored -> new ArrayList<>()).add(entry);
        }
        byName.forEach((name, entries) -> {
            if (entries.size() < 2) return;
            for (Entry entry : entries) {
                List<String> extra = new ArrayList<>();
                for (String token : entry.id.split("_")) {
                    if (!name.toLowerCase(Locale.ENGLISH).contains(token.toLowerCase(Locale.ENGLISH))) extra.add(token);
                }
                if (!extra.isEmpty()) byId.put(key(entry.id), new Entry(entry.id, entry.members, String.join(" ", extra)));
            }
        });
    }

    private static String key(String roleId) {
        return roleId.toLowerCase(Locale.ENGLISH);
    }
}
