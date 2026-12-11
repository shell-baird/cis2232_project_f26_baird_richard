
package ca.hccis.controller;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
@RestController
@RequestMapping("/api/osrs")

public class OsrsPriceController {

    private static final String API_URL =
            "https://prices.runescape.wiki/api/v2/osrs";

    // Cache duration: 5 Minutes
    private static final long CACHE_DURATION = 300_000;

    private final RestClient restClient = RestClient.builder()
            .baseUrl(API_URL)
            .defaultHeader(
                    "User-Agent",
                    "OSRSGoldManagement/1.0 (Student Project)"
            )
            .build();

    // Cached API data
    private volatile CachedPriceData cachedData;

    /**
     * Downloads data from the OSRS Wiki API.
     */
    private String getApiData(String endpoint) {
        try {
            return restClient.get()
                    .uri(endpoint)
                    .retrieve()
                    .body(String.class);

        } catch (Exception e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to connect to the OSRS Wiki."
            );
        }
    }

    /**
     * Returns cached data if it is still valid.
     * Otherwise, downloads fresh data from the Wiki.
     */
    private synchronized CachedPriceData getCachedData() {

        long currentTime = System.currentTimeMillis();

        // Check whether cached data exists and is still valid
        if (cachedData != null
                && currentTime - cachedData.timestamp < CACHE_DURATION) {

            return cachedData;
        }

        // Download fresh data
        String mappingResponse = getApiData("/mapping");
        String priceResponse = getApiData("/latest");

        try {
            JsonArray mapping =
                    JsonParser.parseString(mappingResponse)
                            .getAsJsonArray();

            JsonObject latest =
                    JsonParser.parseString(priceResponse)
                            .getAsJsonObject()
                            .getAsJsonObject("data");

            if (latest == null) {
                throw new IllegalStateException(
                        "Price information was missing."
                );
            }

            // Store the fresh data in memory
            cachedData = new CachedPriceData(
                    mapping,
                    latest,
                    currentTime
            );

            return cachedData;

        } catch (Exception e) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "The OSRS Wiki returned invalid price data."
            );
        }
    }

    /**
     * Search for OSRS items by name.
     */
    @QueryMapping
    public List<ItemPrice> searchItems(
            @Argument String search) {

        if (search == null || search.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Please enter an item name."
            );
        }

        CachedPriceData data = getCachedData();

        JsonArray mapping = data.mapping;
        JsonObject latest = data.latest;

        List<ItemPrice> results = new ArrayList<>();

        String searchText = search.trim().toLowerCase();

        for (JsonElement element : mapping) {

            JsonObject item = element.getAsJsonObject();

            String itemName = item.get("name").getAsString();

            if (itemName.toLowerCase().contains(searchText)) {

                int itemId = item.get("id").getAsInt();

                JsonObject price = latest.getAsJsonObject(
                        String.valueOf(itemId)
                );

                ItemPrice result = new ItemPrice();

                result.id = itemId;
                result.name = itemName;

                result.icon = item.has("icon")
                        ? item.get("icon").getAsString()
                        : "";

                result.members = item.has("members")
                        && item.get("members").getAsBoolean();

                if (price != null) {
                    result.high = getPrice(price, "high");
                    result.low = getPrice(price, "low");
                    result.highTime = getPrice(price, "highTime");
                    result.lowTime = getPrice(price, "lowTime");
                }

                results.add(result);
            }
        }

        // Sort results alphabetically
        results.sort(
                Comparator.comparing(
                        item -> item.name.toLowerCase()
                )
        );

        // Limit results to 50 items
        if (results.size() > 50) {
            return results.subList(0, 50);
        }

        return results;
    }

    /**
     * Safely retrieves a price or timestamp.
     */
    private Long getPrice(JsonObject object, String field) {

        if (object == null
                || !object.has(field)
                || object.get(field).isJsonNull()) {

            return null;
        }

        return object.get(field).getAsLong();
    }

    /**
     * Holds the cached API responses.
     */
    private static class CachedPriceData {

        private final JsonArray mapping;
        private final JsonObject latest;
        private final long timestamp;

        private CachedPriceData(
                JsonArray mapping,
                JsonObject latest,
                long timestamp) {

            this.mapping = mapping;
            this.latest = latest;
            this.timestamp = timestamp;
        }
    }

    /**
     * Item information returned to the HTML page.
     */
    public static class ItemPrice {

        public int id;
        public String name;
        public String icon;
        public boolean members;

        public Long high;
        public Long low;

        public Long highTime;
        public Long lowTime;
    }
    @GetMapping("/test")
    public String test() {
        return "OSRS API is working!";
    }
    @GetMapping("/search")
    public List<ItemPrice> searchItemsRest(
            @RequestParam(name = "search") String search) {

        return searchItems(search);
    }
}

