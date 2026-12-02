package Util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.Map;

public final class JsonUtil {
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private JsonUtil() {}

    public static String ok(String mensaje) {
        return toJson(Map.of("ok", true, "mensaje", mensaje));
    }

    public static String error(String mensaje) {
        return toJson(Map.of("ok", false, "mensaje", mensaje));
    }

    public static String toJson(Object obj) {
        return GSON.toJson(obj);
    }
}
