package com.bloopmc.xrayguard;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.IOException;
import java.nio.file.*;
import java.time.*;
import java.util.Date;
public class XrayGuardPlugin extends JavaPlugin {
  private MiningStats stats; private XkiroAnalyzer analyzer; private Path logFile;
  @Override public void onEnable() {
    saveDefaultConfig(); this.stats = new MiningStats();
    String key = System.getenv("XKIRO_API_KEY"); if (key == null || key.isBlank()) key = getConfig().getString("xkiro.api-key", "");
    this.analyzer = new XkiroAnalyzer(getConfig().getString("xkiro.base-url", "https://api.xkiro.com/v1/chat/completions"), key, getConfig().getString("xkiro.model", "qwen/qwen3.7-max:free"));
    this.logFile = getDataFolder().toPath().resolve("xray_bans.log");
    getServer().getPluginManager().registerEvents(new MineListener(this, stats), this);
    getLogger().info("BloopXrayGuard v3 enabled.");
  }
  public void runAnalysis(Player player, MiningStats.PlayerSession s) {
    String name = player.getName(); long veins = s.countHiddenVeins(); double ratio = s.hiddenVeinsPer100Stone();
    analyzer.analyze(name, s).whenComplete((v, err) -> {
      if (err != null) { getLogger().warning("xKiro error for " + name + ": " + err.getMessage()); return; }
      if (getConfig().getBoolean("punishment.log-to-file", true)) writeLog(name, v, veins, ratio);
      Bukkit.getScheduler().runTask(this, () -> {
        if (getConfig().getBoolean("punishment.auto-ban-enabled", true) && "HIGH".equals(v.riskLevel()) && v.recommendManualReview() && v.confidence() >= getConfig().getDouble("punishment.min-confidence-to-ban", 0.90) && ratio >= getConfig().getDouble("detection.min-hidden-veins-per-100-stone", 2.5)) { applyBan(player, v.keyEvidence()); return; }
        if (!"LOW".equals(v.riskLevel()) && v.confidence() >= getConfig().getDouble("xkiro.min-confidence-to-alert", 0.78)) Bukkit.getOnlinePlayers().stream().filter(p -> p.hasPermission("xrayguard.staff")).forEach(p -> p.sendMessage("§6[BloopXrayGuard] §e" + name + " §7| §c" + v.riskLevel() + " §7(" + Math.round(v.confidence() * 100) + "%) §7| " + v.keyEvidence()));
      });
    });
  }
  private void applyBan(Player player, String evidence) {
    long h = getConfig().getLong("punishment.ban-duration-hours", 24);
    String reason = getConfig().getString("punishment.ban-reason", "X-Ray detected") + " (" + evidence + ")";
    String cmd = getConfig().getString("punishment.ban-command", "").trim();
    if (!cmd.isEmpty()) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("{player}", player.getName()).replace("{reason}", reason));
    else { Bukkit.getBanList(BanList.Type.NAME).addBan(player.getName(), reason, Date.from(Instant.now().plusSeconds(h * 3600)), "BloopXrayGuard"); player.kickPlayer("§cBanned for " + h + "h:\n§7" + reason); }
  }
  private void writeLog(String name, XkiroAnalyzer.Verdict v, long veins, double ratio) {
    try { Files.createDirectories(logFile.getParent()); Files.writeString(logFile, "[%s] %s risk=%s conf=%.2f veins=%d ratio=%.2f ev=\"%s\"%n".formatted(LocalDateTime.now(), name, v.riskLevel(), v.confidence(), veins, ratio, v.keyEvidence()), StandardOpenOption.CREATE, StandardOpenOption.APPEND); } catch (IOException ignored) {}
  }
  @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
    if (!command.getName().equalsIgnoreCase("xraycheck") || args.length != 1) { sender.sendMessage("Usage: /xraycheck <player>"); return true; }
    Player t = Bukkit.getPlayerExact(args[0]); if (t == null) { sender.sendMessage("Player not online."); return true; }
    sender.sendMessage("§7Checking §e" + t.getName() + "...");
    analyzer.analyze(t.getName(), stats.get(t.getUniqueId())).whenComplete((v, err) -> Bukkit.getScheduler().runTask(this, () -> sender.sendMessage(err != null ? "§cError: " + err.getMessage() : "§6Risk: §c" + v.riskLevel() + " §7| " + v.keyEvidence())));
    return true;
  }
}
