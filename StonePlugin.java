package dev.stone;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class StonePlugin extends JavaPlugin {

    private static final int RADIUS = 20;          // blocks around the player that get disguised
    private static final int RESET_TICKS = 100;    // re-send everything every 5s (fixes blocks the server refreshed)

    private final Map<UUID, Set<Long>> affected = new HashMap<>();
    private BlockData stone;
    private int tickCounter = 0;

    @Override
    public void onEnable() {
        stone = Material.STONE.createBlockData();
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 5L, 5L);
    }

    @Override
    public void onDisable() {
        for (UUID id : new ArrayList<>(affected.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) reveal(p);
        }
        affected.clear();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length != 1) {
            sender.sendMessage("§cUsage: /stone <player>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage("§cPlayer not found.");
            return true;
        }
        if (affected.containsKey(target.getUniqueId())) {
            reveal(target);
            affected.remove(target.getUniqueId());
            sender.sendMessage("§a" + target.getName() + " can see normally again.");
        } else {
            affected.put(target.getUniqueId(), new HashSet<>());
            sender.sendMessage("§a" + target.getName() + " now only sees stone.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String a, String[] args) {
        if (args.length != 1) return Collections.emptyList();
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers())
            if (p.getName().toLowerCase().startsWith(args[0].toLowerCase())) names.add(p.getName());
        return names;
    }

    private void tick() {
        tickCounter += 5;
        boolean reset = tickCounter >= RESET_TICKS;
        if (reset) tickCounter = 0;

        Iterator<Map.Entry<UUID, Set<Long>>> it = affected.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Set<Long>> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) { it.remove(); continue; }
            if (reset) e.getValue().clear();
            disguise(p, e.getValue());
        }
    }

    private void disguise(Player p, Set<Long> sent) {
        World w = p.getWorld();
        Location l = p.getLocation();
        int px = l.getBlockX(), py = l.getBlockY(), pz = l.getBlockZ();
        int minY = Math.max(w.getMinHeight(), py - RADIUS);
        int maxY = Math.min(w.getMaxHeight() - 1, py + RADIUS);

        for (int x = px - RADIUS; x <= px + RADIUS; x++) {
            for (int z = pz - RADIUS; z <= pz + RADIUS; z++) {
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = minY; y <= maxY; y++) {
                    Block b = w.getBlockAt(x, y, z);
                    Material m = b.getType();
                    if (m.isAir() || m == Material.STONE) continue;
                    if (sent.add(pack(x, y, z))) {
                        p.sendBlockChange(b.getLocation(), stone);
                    }
                }
            }
        }
    }

    private void reveal(Player p) {
        Set<Long> sent = affected.get(p.getUniqueId());
        if (sent == null) return;
        World w = p.getWorld();
        for (long key : sent) {
            int x = (int) (key >> 38);
            int z = (int) (key << 26 >> 38);
            int y = (int) (key << 52 >> 52);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block b = w.getBlockAt(x, y, z);
            p.sendBlockChange(b.getLocation(), b.getBlockData());
        }
        sent.clear();
    }

    private static long pack(int x, int y, int z) {
        return ((x & 0x3FFFFFFL) << 38) | ((z & 0x3FFFFFFL) << 12) | (y & 0xFFFL);
    }
}
