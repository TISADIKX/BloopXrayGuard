package com.bloopmc.xrayguard;
import org.bukkit.Location;
import org.bukkit.Material;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
public class MiningStats {
  public record VeinFinding(long timestamp, String world, String oreType, int x, int y, int z, boolean exposedToAir, int stoneBrokenSinceLastVein, double distanceFromLastVein, boolean hasNightVision, boolean hasHaste, String toolEnchantSummary) {}
  public static class PlayerSession {
    public final Deque<VeinFinding> veins = new ArrayDeque<>();
    public int stoneBrokenSinceLastVein = 0, totalStoneBroken = 0, totalOreBlocksBroken = 0, hiddenOreBlocksBroken = 0, exposedOreBlocksBroken = 0;
    public long lastExplosionTime = 0, lastApiCallTime = 0, lastVeinTime = 0;
    public Location lastVeinLocation = null;
    public String lastVeinOre = null;
    public void pruneOld(long maxAgeMs) { long cutoff = System.currentTimeMillis() - maxAgeMs; while (!veins.isEmpty() && veins.peekFirst().timestamp() < cutoff) veins.pollFirst(); }
    public long countHiddenVeins() { return veins.stream().filter(v -> !v.exposedToAir()).count(); }
    public double hiddenVeinsPer100Stone() { return totalStoneBroken <= 0 ? countHiddenVeins() : (countHiddenVeins() * 100.0) / totalStoneBroken; }
  }
  private final Map<UUID, PlayerSession> sessions = new ConcurrentHashMap<>();
  public PlayerSession get(UUID uuid) { return sessions.computeIfAbsent(uuid, k -> new PlayerSession()); }
  public boolean isSameVein(PlayerSession s, Location loc, Material mat, double radius, long maxGapMs) {
    if (s.lastVeinLocation == null || s.lastVeinOre == null) return false;
    if (!s.lastVeinOre.equals(mat.name()) || System.currentTimeMillis() - s.lastVeinTime > maxGapMs) return false;
    if (!Objects.equals(s.lastVeinLocation.getWorld(), loc.getWorld())) return false;
    return s.lastVeinLocation.distance(loc) <= radius;
  }
  public void remove(UUID uuid) { sessions.remove(uuid); }
}
