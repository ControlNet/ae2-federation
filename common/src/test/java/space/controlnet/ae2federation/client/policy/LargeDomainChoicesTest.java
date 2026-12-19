package space.controlnet.ae2federation.client.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The Provider screen and the workspace of a domain of a thousand networks still fit and name the right networks. */
final class LargeDomainChoicesTest {
    private static final int NETWORKS = 1000;

    @Test
    void providerScreenOfAThousandNetworkDomainKeepsItsStateAndItsNetwork() {
        var root = root();
        root.getAsJsonArray("processingProviders").add(card("provider", NETWORKS - 1));
        FederationDomainPolicySession.keepIndexedNetworks(root);
        var sent = JsonParser.parseString(FederationDomainPolicySession.fitProviderChoices(root)).getAsJsonObject();

        assertTrue(sent.has("selected"), "the screen's state is sent, not an empty object");
        assertEquals(1, sent.getAsJsonArray("networks").size(), "only the network a card names is sent");
        assertNamesItsNetwork(sent, "provider", NETWORKS - 1);
    }

    @Test
    void workspaceKeepsTheNetworkOfEachProviderCardWhenItShortensTheList() {
        var root = root();
        root.getAsJsonArray("processingProviders").add(card("provider", NETWORKS - 1));
        var sent = JsonParser.parseString(FederationDomainPolicySession.fitChoices(root)).getAsJsonObject();

        assertTrue(sent.getAsJsonArray("networks").size() < NETWORKS, "the list was shortened");
        assertNamesItsNetwork(sent, "provider", NETWORKS - 1);
    }

    private static void assertNamesItsNetwork(JsonObject sent, String card, int network) {
        var networks = sent.getAsJsonArray("networks");
        for (var value : sent.getAsJsonArray("processingProviders")) {
            var json = value.getAsJsonObject();
            if (!json.get("id").getAsString().equals(card)) continue;
            int index = json.get("networkIndex").getAsInt();
            assertTrue(index >= 0 && index < networks.size(), "the card still names a network that is sent");
            assertEquals(id(network), networks.get(index).getAsJsonObject().get("id").getAsString());
            return;
        }
        throw new AssertionError("the card " + card + " is not sent");
    }

    private static JsonObject root() {
        var root = new JsonObject();
        root.add("selected", new JsonObject());
        for (var group : new String[] {"slot", "target", "lanes", "networks", "processingProviders"}) {
            root.add(group, new JsonArray());
        }
        for (int index = 0; index < NETWORKS; index++) {
            var network = new JsonObject();
            network.addProperty("id", id(index));
            root.getAsJsonArray("networks").add(network);
        }
        return root;
    }

    private static JsonObject card(String id, int network) {
        var card = new JsonObject();
        card.addProperty("id", id);
        card.addProperty("networkIndex", network);
        return card;
    }

    private static String id(int index) {
        return new UUID(0, index + 1L).toString();
    }
}
