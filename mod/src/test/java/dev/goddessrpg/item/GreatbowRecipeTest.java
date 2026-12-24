package dev.goddessrpg.item;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Each bow has one recipe; a recipe that needs a boss mod's item only loads with that mod. */
class GreatbowRecipeTest {
    private static final Path DIR = Path.of("src/main/resources/data/goddessrpg/recipe");
    private static final List<String> BOWS = List.of("ash", "iron", "reed", "ember", "tide", "frost", "thorn", "volt",
            "moth", "sun", "reef", "eclipse", "aurora");

    private static JsonObject recipe(String bow) throws Exception {
        return JsonParser.parseString(Files.readString(DIR.resolve(bow + "_bow.json"))).getAsJsonObject();
    }

    @Test
    void foreignIngredientsAreGuardedByTheirMod() throws Exception {
        for (String bow : BOWS) {
            var json = recipe(bow);
            assertEquals("goddessrpg:" + bow + "_bow", json.getAsJsonObject("result").get("id").getAsString());
            Set<String> needed = new HashSet<>(), guarded = new HashSet<>(), used = new HashSet<>();
            for (var e : json.getAsJsonObject("key").entrySet()) {
                var item = e.getValue().getAsJsonObject().get("item");
                if (item != null) needed.add(item.getAsString().split(":")[0]);
                used.add(e.getKey());
            }
            needed.removeAll(Set.of("minecraft", "goddessrpg"));
            if (json.has("neoforge:conditions")) {
                json.getAsJsonArray("neoforge:conditions").forEach(c -> guarded.add(c.getAsJsonObject().get("modid").getAsString()));
            }
            assertEquals(needed, guarded, bow);
            Set<String> pattern = new HashSet<>();
            json.getAsJsonArray("pattern").forEach(row -> row.getAsString().chars().filter(c -> c != ' ')
                    .forEach(c -> pattern.add(String.valueOf((char) c))));
            assertEquals(used, pattern, bow);
        }
    }

    @Test
    void everyUpgradeLeadsBackToAPlainBow() throws Exception {
        for (String bow : BOWS) {
            String at = bow;
            for (int steps = 0; !at.equals("ash") && !at.equals("iron"); steps++) {
                assertTrue(steps < 5, "loop at " + bow);
                String base = null;
                for (var e : recipe(at).getAsJsonObject("key").entrySet()) {
                    var item = e.getValue().getAsJsonObject().get("item");
                    if (item != null && item.getAsString().startsWith("goddessrpg:")) base = item.getAsString();
                }
                assertNotNull(base, at + " has no base bow");
                at = base.substring("goddessrpg:".length(), base.length() - "_bow".length());
            }
        }
    }
}
