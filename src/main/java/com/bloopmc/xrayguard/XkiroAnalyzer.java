package com.bloopmc.xrayguard;
import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
public class XkiroAnalyzer {
  public record Verdict(String riskLevel, double confidence, boolean recommendManualReview, String reasoning, String keyEvidence) {}
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
  private final Gson gson = new Gson();
  private final String endpoint, apiKey, model;
  public XkiroAnalyzer(String endpoint, String apiKey, String model) { this.endpoint = endpoint; this.apiKey = apiKey; this.model = model; }
  public CompletableFuture<Verdict> analyze(String playerName, MiningStats.PlayerSession session) {
    JsonObject summary = new JsonObject();
    summary.addProperty("player", playerName);
    summary.addProperty("totalStoneBroken", session.totalStoneBroken);
    summary.addProperty("totalOreBlocksBroken", session.totalOreBlocksBroken);
    summary.addProperty("hiddenOreBlocksBroken", session.hiddenOreBlocksBroken);
    summary.addProperty("exposedOreBlocksBroken", session.exposedOreBlocksBroken);
    summary.addProperty("distinctHiddenVeins", session.countHiddenVeins());
    summary.addProperty("hiddenVeinsPer100Stone", session.hiddenVeinsPer100Stone());
    summary.add("veinFindings", gson.toJsonTree(session.veins));
    String prompt = "Conservative Minecraft anti-cheat analyst for BloopMc (Paper 1.21.11). ZERO false positives. Exposed ores, Night Vision caves, and TNT/bed blast mining are normal. Cluster veins. Return ONLY JSON with keys: risk_level (LOW|MEDIUM|HIGH), confidence (0.0-1.0), recommend_manual_review (boolean), reasoning (string), key_evidence (string).\nData: " + gson.toJson(summary);
    JsonObject payload = new JsonObject();
    payload.addProperty("model", model);
    JsonArray messages = new JsonArray();
    JsonObject msg = new JsonObject();
    msg.addProperty("role", "user");
    msg.addProperty("content", prompt);
    messages.add(msg);
    payload.add("messages", messages);
    payload.addProperty("temperature", 0.1);
    HttpRequest req = HttpRequest.newBuilder().uri(URI.create(endpoint)).header("Content-Type", "application/json").header("Authorization", "Bearer " + apiKey).timeout(Duration.ofSeconds(30)).POST(HttpRequest.BodyPublishers.ofString(gson.toJson(payload))).build();
    return http.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(resp -> {
      if (resp.statusCode() < 200 || resp.statusCode() >= 300) throw new RuntimeException("xKiro HTTP " + resp.statusCode());
      JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
      String content = root.getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message").get("content").getAsString().trim();
      if (content.startsWith("```")) { int i = content.indexOf('\n'); if (i != -1) content = content.substring(i + 1); if (content.endsWith("```")) content = content.substring(0, content.length() - 3); }
      JsonObject out = JsonParser.parseString(content.trim()).getAsJsonObject();
      return new Verdict(out.get("risk_level").getAsString().toUpperCase(), out.get("confidence").getAsDouble(), out.get("recommend_manual_review").getAsBoolean(), out.get("reasoning").getAsString(), out.get("key_evidence").getAsString());
    });
  }
}
