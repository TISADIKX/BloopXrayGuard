package com.bloopmc.xrayguard;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;
import java.util.Set;
public class MineListener implements Listener {
  private static final Set<Material> STONE = Set.of(Material.STONE, Material.DEEPSLATE, Material.TUFF, Material.GRANITE, Material.DIORITE, Material.ANDESITE, Material.NETHERRACK, Material.BASALT, Material.BLACKSTONE);
  private static final Set<Material> ORES = Set.of(Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Material.ANCIENT_DEBRIS, Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE);
  private static final BlockFace[] FACES = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN};
  private final XrayGuardPlugin plugin;
  private final MiningStats stats;
  public MineListener(XrayGuardPlugin plugin, MiningStats stats) { this.plugin = plugin; this.stats = stats; }
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onExplode(EntityExplodeEvent e) { long now = System.currentTimeMillis(); e.getLocation().getNearbyPlayers(16).forEach(p -> stats.get(p.getUniqueId()).lastExplosionTime = now); }
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onQuit(PlayerQuitEvent e) { stats.remove(e.getPlayer().getUniqueId()); }
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onBlockBreak(BlockBreakEvent e) {
    Player p = e.getPlayer();
    if (p.hasPermission("xrayguard.exempt") || p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
    Block b = e.getBlock(); Material t = b.getType();
    var s = stats.get(p.getUniqueId());
    s.pruneOld(plugin.getConfig().getLong("detection.window-minutes", 25) * 60_000L);
    if (STONE.contains(t)) { s.stoneBrokenSinceLastVein++; s.totalStoneBroken++; return; }
    if (!ORES.contains(t)) return;
    s.totalOreBlocksBroken++;
    boolean exposed = isExposed(b);
    if (exposed) s.exposedOreBlocksBroken++; else s.hiddenOreBlocksBroken++;
    if (stats.isSameVein(s, b.getLocation(), t, plugin.getConfig().getDouble("detection.vein-cluster-radius", 3.5), 45_000L)) { s.lastVeinTime = System.currentTimeMillis(); return; }
    if (System.currentTimeMillis() - s.lastExplosionTime < 15_000L && t == Material.ANCIENT_DEBRIS) exposed = true;
    double dist = (s.lastVeinLocation != null && b.getWorld().equals(s.lastVeinLocation.getWorld())) ? s.lastVeinLocation.distance(b.getLocation()) : 0.0;
    ItemStack tool = p.getInventory().getItemInMainHand();
    int eff = getEnchantLevel(tool, "efficiency");
    int fortune = getEnchantLevel(tool, "fortune");
    s.veins.addLast(new MiningStats.VeinFinding(System.currentTimeMillis(), b.getWorld().getName(), t.name(), b.getX(), b.getY(), b.getZ(), exposed, s.stoneBrokenSinceLastVein, Math.round(dist * 10.0) / 10.0, p.hasPotionEffect(PotionEffectType.NIGHT_VISION), p.hasPotionEffect(PotionEffectType.HASTE), "Eff:" + eff + ",Fortune:" + fortune));
    s.lastVeinLocation = b.getLocation(); s.lastVeinOre = t.name(); s.lastVeinTime = System.currentTimeMillis(); s.stoneBrokenSinceLastVein = 0;
    long now = System.currentTimeMillis();
    if (s.countHiddenVeins() >= plugin.getConfig().getInt("detection.min-hidden-veins-to-check", 6) && now - s.lastApiCallTime >= plugin.getConfig().getLong("xkiro.cooldown-seconds", 240) * 1000L) {
      s.lastApiCallTime = now; plugin.runAnalysis(p, s);
    }
  }
  private int getEnchantLevel(ItemStack item, String keyName) {
    if (item == null || item.getType().isAir()) return 0;
    var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
    Enchantment ench = registry.get(NamespacedKey.minecraft(keyName));
    return ench == null ? 0 : item.getEnchantmentLevel(ench);
  }
  private boolean isExposed(Block b) { for (BlockFace f : FACES) { Material a = b.getRelative(f).getType(); if (a.isAir() || a == Material.WATER || a == Material.LAVA || a == Material.CAVE_AIR) return true; } return false; }
}
