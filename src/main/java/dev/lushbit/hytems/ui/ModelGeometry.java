package dev.lushbit.hytems.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.hypixel.hytale.server.core.asset.common.CommonAsset;
import com.hypixel.hytale.server.core.asset.common.CommonAssetRegistry;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.nio.charset.StandardCharsets;

record ModelGeometry(Vector3f min, Vector3f max) {
    private static final float UNITS_PER_BLOCK = 64f;

    float height() {
        return max.y - min.y;
    }

    float diagonal() {
        return (float) Math.hypot(max.x - min.x, max.z - min.z);
    }

    static ModelGeometry load(String modelPath) {
        CommonAsset asset = modelPath == null ? null : CommonAssetRegistry.getByName(modelPath);
        if (asset == null) return null;
        try {
            JsonObject root = JsonParser.parseString(new String(asset.getBlob().join(), StandardCharsets.UTF_8)).getAsJsonObject();
            Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
            Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
            addNodes(root.getAsJsonArray("nodes"), new Matrix4f(), min, max);
            if (min.x > max.x) return null;
            return new ModelGeometry(min.div(UNITS_PER_BLOCK), max.div(UNITS_PER_BLOCK));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void addNodes(JsonArray nodes, Matrix4f parent, Vector3f min, Vector3f max) {
        if (nodes == null) return;
        for (JsonElement element : nodes) {
            JsonObject node = element.getAsJsonObject();
            JsonObject shape = node.getAsJsonObject("shape");
            Matrix4f transform = new Matrix4f(parent)
                    .translate(vector(node.getAsJsonObject("position"), 0f))
                    .rotate(quaternion(node.getAsJsonObject("orientation")));
            if (shape != null) transform.translate(vector(shape.getAsJsonObject("offset"), 0f));
            addShape(shape, transform, min, max);
            addNodes(node.getAsJsonArray("children"), transform, min, max);
        }
    }

    private static void addShape(JsonObject shape, Matrix4f transform, Vector3f min, Vector3f max) {
        if (shape == null || (shape.has("visible") && !shape.get("visible").getAsBoolean())) return;
        JsonObject settings = shape.getAsJsonObject("settings");
        if (settings == null || !settings.has("size")) return;
        Vector3f size = vector(settings.getAsJsonObject("size"), 0f);
        String normal = settings.has("normal") ? settings.get("normal").getAsString() : "+Z";
        if (normal.endsWith("X")) size.set(0f, size.y, size.x);
        else if (normal.endsWith("Y") && size.z == 0f) size.set(size.x, 0f, size.y);
        size.mul(vector(shape.getAsJsonObject("stretch"), 1f)).mul(0.5f);
        for (int corner = 0; corner < 8; corner++) {
            Vector3f point = transform.transformPosition(new Vector3f(
                    (corner & 1) == 0 ? -size.x : size.x,
                    (corner & 2) == 0 ? -size.y : size.y,
                    (corner & 4) == 0 ? -size.z : size.z));
            min.min(point);
            max.max(point);
        }
    }

    private static Vector3f vector(JsonObject json, float fallback) {
        return new Vector3f(number(json, "x", fallback), number(json, "y", fallback), number(json, "z", fallback));
    }

    private static Quaternionf quaternion(JsonObject json) {
        return new Quaternionf(number(json, "x", 0f), number(json, "y", 0f), number(json, "z", 0f), number(json, "w", 1f));
    }

    private static float number(JsonObject json, String key, float fallback) {
        return json != null && json.has(key) ? json.get(key).getAsFloat() : fallback;
    }
}
