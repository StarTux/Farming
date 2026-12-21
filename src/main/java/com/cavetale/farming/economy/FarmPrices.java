package com.cavetale.farming.economy;

import com.cavetale.farming.PlantVariety;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Seed and crop prices, generated from simulated yields by the
 * PriceReport test into the farming_prices.json resource.
 */
public final class FarmPrices {
    public static final String RESOURCE = "farming_prices.json";
    /** Rubies per Emerald Coin. */
    public static final int EMERALD_COIN_RUBIES = 4;
    /** Neither currency may exceed one stack in a trade. */
    public static final int MAX_STACK = 99;
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static Map<PlantVariety, FarmPrice> prices;

    private FarmPrices() { }

    /** The price of a variety, or null if it has none. */
    public static FarmPrice of(final PlantVariety variety) {
        return all().get(variety);
    }

    public static synchronized Map<PlantVariety, FarmPrice> all() {
        if (prices == null) prices = load();
        return prices;
    }

    private static Map<PlantVariety, FarmPrice> load() {
        try (InputStream in = FarmPrices.class.getResourceAsStream("/" + RESOURCE)) {
            if (in == null) throw new IllegalStateException("Missing resource " + RESOURCE);
            return Collections.unmodifiableMap(parse(new InputStreamReader(in, StandardCharsets.UTF_8)));
        } catch (IOException ioe) {
            throw new UncheckedIOException(ioe);
        }
    }

    public static Map<PlantVariety, FarmPrice> parse(final Reader reader) {
        final Map<String, FarmPrice> raw = GSON.fromJson(reader, new TypeToken<LinkedHashMap<String, FarmPrice>>() { }.getType());
        final Map<PlantVariety, FarmPrice> result = new EnumMap<>(PlantVariety.class);
        for (Map.Entry<String, FarmPrice> entry : raw.entrySet()) {
            result.put(PlantVariety.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    public static String serialize(final Map<PlantVariety, FarmPrice> map) {
        final Map<String, FarmPrice> raw = new LinkedHashMap<>();
        for (Map.Entry<PlantVariety, FarmPrice> entry : map.entrySet()) raw.put(entry.getKey().name(), entry.getValue());
        return GSON.toJson(raw) + "\n";
    }
}
