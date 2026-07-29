package ru.adminabuse;

import org.bukkit.*;
import org.bukkit.boss.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.stream.Collectors;

public class AdminAbuse extends JavaPlugin implements Listener {

    /* ===== НАСТРОЙКИ ===== */
    private static final String WORLD_NAME   = "spawn";
    private static final int    SHEEP_COUNT  = 30;
    private static final int    DURATION_SEC = 240;      // 4 минуты
    private static final int    RADIUS       = 30;
    private static final int    SPAWN_Y      = 200;
    private static final int    SPAWN_WINDOW = 20 * 60;  // овцы падают хаотично в течение 60 сек
    private static final boolean BOSS_TOWER  = true;     // "3x" боссовая овца = башня из 3 овец

    /* ===== СОСТОЯНИЕ ===== */
    private final Random rnd = new Random();
    private NamespacedKey key;

    private boolean active = false;
    private int secondsLeft, collected;
    private UUID bossId;
    private final Set<UUID> bossParts = new HashSet<>();
    private final Set<UUID> claimed   = new HashSet<>();
    private final Map<UUID, Integer> scores = new HashMap<>();
    private final Map<UUID, BossBar> bars   = new HashMap<>();
    private final List<BukkitTask> tasks    = new ArrayList<>();
    private BukkitTask ticker;

    @Override
    public void onEnable() {
        key = new NamespacedKey(this, "adminabuse_sheep");
        getServer().getPluginManager().registerEvents(this, this);
        purgeSheep(); // на случай рестарта посреди ивента
        getLogger().info("AdminAbuse включён.");
    }

    @Override
    public void onDisable() {
        if (active) stopEvent(false);
        purgeSheep();
    }

    /* ===================== КОМАНДА ===================== */
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage("§cЭта команда доступна только операторам.");
            return true;
        }
        if (args.length != 1) {
            sender.sendMessage("§e/adminabuse start §7— запустить ивент");
            sender.sendMessage("§e/adminabuse stop §7— завершить досрочно");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start":
                if (active) { sender.sendMessage("§cИвент уже идёт."); return true; }
                World w = Bukkit.getWorld(WORLD_NAME);
                if (w == null) { sender.sendMessage("§cМир \"" + WORLD_NAME + "\" не найден."); return true; }
                startEvent(w);
                sender.sendMessage("§aИвент АДМИН-АБЬЮЗ запущен.");
                return true;
            case "stop":
                if (!active) { sender.sendMessage("§cИвент не активен."); return true; }
                stopEvent(true);
                sender.sendMessage("§aИвент остановлен.");
                return true;
            default:
                sender.sendMessage("§cНеизвестный аргумент. start / stop");
                return true;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return a.length == 1 ? Arrays.asList("start", "stop") : Collections.emptyList();
    }

    /* ===================== СТАРТ ===================== */
    private void startEvent(World world) {
        active = true;
        secondsLeft = DURATION_SEC;
        collected = 0;
        bossId = null;
        bossParts.clear();
        claimed.clear();
        scores.clear();
        purgeSheep();

        for (Player p : Bukkit.getOnlinePlayers()) {
            addBar(p);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1f);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            p.sendTitle("§c§lИВЕНТ НАЧАЛСЯ!", "§eАДМИН-АБЬЮЗ", 10, 60, 20);
        }
        Bukkit.broadcastMessage("§c§lИвент АДМИН-АБЬЮЗ §fначался на спавне! §eБеги собирать овец!");

        // хаотичные моменты падения
        int bossIndex = rnd.nextInt(SHEEP_COUNT);
        for (int i = 0; i < SHEEP_COUNT; i++) {
            final boolean boss = (i == bossIndex);
            long delay = rnd.nextInt(SPAWN_WINDOW);
            tasks.add(Bukkit.getScheduler().runTaskLater(this, () -> {
                if (!active) return;
                if (boss) spawnBoss(world); else spawnSheep(world, 1);
            }, delay));
        }

        ticker = Bukkit.getScheduler().runTaskTimer(this, () -> {
            secondsLeft--;
            updateBars();
            if (secondsLeft <= 0) stopEvent(true);
        }, 20L, 20L);
        updateBars();
    }

    /* ===================== ОВЦЫ ===================== */
    private Sheep spawnSheep(World w, int tag) {
        double angle = rnd.nextDouble() * Math.PI * 2;
        double dist  = Math.sqrt(rnd.nextDouble()) * RADIUS;
        Location base = w.getSpawnLocation();
        Location loc = new Location(w,
                base.getX() + Math.cos(angle) * dist,
                SPAWN_Y,
                base.getZ() + Math.sin(angle) * dist,
                rnd.nextFloat() * 360f, 0f);
        loc.getChunk().load();

        return w.spawn(loc, Sheep.class, s -> {
            s.setColor(randomColor());
            s.setCustomName("Dinnerbone");        // переворот модели
            s.setCustomNameVisible(false);
            s.setRemoveWhenFarAway(false);
            s.setPersistent(true);
            s.setAdult();
            s.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, tag);
            if (tag != 1) {
                s.setGlowing(true);
                s.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, Integer.MAX_VALUE, 0, false, false));
            }
        });
    }

    private void spawnBoss(World w) {
        Sheep boss = spawnSheep(w, 2);
        bossId = boss.getUniqueId();
        bossParts.add(bossId);
        if (BOSS_TOWER) {
            Entity carrier = boss;
            for (int i = 0; i < 2; i++) {
                Sheep shell = spawnSheep(w, 3);
                shell.teleport(carrier.getLocation());
                shell.setColor(boss.getColor());
                carrier.addPassenger(shell);
                bossParts.add(shell.getUniqueId());
                carrier = shell;
            }
        }
        w.playSound(boss.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.8f, 1.4f);
        Bukkit.broadcastMessage("§6§lГЛАВНАЯ ОВЦА §eупала с неба! Ищи светящуюся!");
    }

    private DyeColor randomColor() {
        DyeColor[] all = DyeColor.values();
        return all[rnd.nextInt(all.length)];
    }

    private Integer tagOf(Entity e) {
        PersistentDataContainer c = e.getPersistentDataContainer();
        return c.get(key, PersistentDataType.INTEGER);
    }

    private void purgeSheep() {
        for (World w : Bukkit.getWorlds())
            for (Entity e : w.getEntities())
                if (e instanceof Sheep && tagOf(e) != null) e.remove();
    }

    /* ===================== СБОР ===================== */
    @EventHandler
    public void onInteract(PlayerInteractEntityEvent e) {
        Entity ent = e.getRightClicked();
        if (!(ent instanceof Sheep)) return;
        Integer tag = tagOf(ent);
        if (tag == null) return;

        e.setCancelled(true);                       // ни покраски, ни стрижки
        if (!active) return;
        if (e.getHand() != EquipmentSlot.HAND) return;

        boolean boss = tag != 1;
        UUID claimKey = boss ? (bossId != null ? bossId : ent.getUniqueId()) : ent.getUniqueId();
        if (!claimed.add(claimKey)) return;         // кто первый — того и овца

        Player p = e.getPlayer();
        Location loc = ent.getLocation();

        if (boss) {
            for (UUID id : bossParts) {
                Entity part = Bukkit.getEntity(id);
                if (part != null) part.remove();
            }
            bossParts.clear();
        } else {
            ent.remove();
        }

        loc.getWorld().spawnParticle(boss ? Particle.TOTEM : Particle.CLOUD, loc.add(0, 1, 0), boss ? 60 : 20, 0.4, 0.5, 0.4, 0.1);
        p.playSound(p.getLocation(), boss ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_PLAYER_LEVELUP, 1f, boss ? 1f : 1.6f);

        ItemStack reward = new ItemStack(boss ? Material.ENCHANTED_GOLDEN_APPLE : Material.GOLDEN_APPLE);
        for (ItemStack left : p.getInventory().addItem(reward).values())
            p.getWorld().dropItemNaturally(p.getLocation(), left);

        scores.merge(p.getUniqueId(), 1, Integer::sum);
        collected++;

        if (boss) Bukkit.broadcastMessage("§6§l" + p.getName() + " §eзабрал ГЛАВНУЮ ОВЦУ!");
        updateBars();

        if (collected >= SHEEP_COUNT) stopEvent(true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {          // никакого урона от падения (и вообще)
        if (e.getEntity() instanceof Sheep && tagOf(e.getEntity()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onShear(PlayerShearEntityEvent e) {
        if (e.getEntity() instanceof Sheep && tagOf(e.getEntity()) != null) e.setCancelled(true);
    }

    /* ===================== БОССБАР ===================== */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (active) { addBar(e.getPlayer()); updateBars(); }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        BossBar b = bars.remove(e.getPlayer().getUniqueId());
        if (b != null) b.removeAll();
    }

    private void addBar(Player p) {
        BossBar bar = Bukkit.createBossBar("АДМИН-АБЬЮЗ", BarColor.RED, BarStyle.SOLID);
        bar.addPlayer(p);
        bars.put(p.getUniqueId(), bar);
    }

    private void updateBars() {
        if (!active) return;
        Map.Entry<UUID, Integer> top = scores.entrySet().stream()
                .max(Map.Entry.comparingByValue()).orElse(null);
        String leader = top == null ? "§7нет §f(0)"
                : "§f" + nameOf(top.getKey()) + " §f(" + top.getValue() + ")";
        String time = String.format("%02d:%02d", Math.max(secondsLeft, 0) / 60, Math.max(secondsLeft, 0) % 60);
        double progress = Math.max(0d, Math.min(1d, secondsLeft / (double) DURATION_SEC));

        for (Map.Entry<UUID, BossBar> en : bars.entrySet()) {
            int mine = scores.getOrDefault(en.getKey(), 0);
            en.getValue().setTitle("§c§lАДМИН-АБЬЮЗ §8| §fВремя: §e" + time
                    + " §8| §fТы: §a" + mine + " §8| §fЛидер: " + leader);
            en.getValue().setProgress(progress);
        }
    }

    private String nameOf(UUID id) {
        OfflinePlayer op = Bukkit.getOfflinePlayer(id);
        return op.getName() == null ? "???" : op.getName();
    }

    /* ===================== ФИНИШ ===================== */
    private void stopEvent(boolean announce) {
        active = false;

        if (ticker != null) { ticker.cancel(); ticker = null; }
        tasks.forEach(BukkitTask::cancel);
        tasks.clear();
        purgeSheep();
        bossParts.clear();
        claimed.clear();

        List<Map.Entry<UUID, Integer>> top = scores.entrySet().stream()
                .sorted((a, b) -> b.getValue() - a.getValue())
                .limit(3).collect(Collectors.toList());

        if (announce) {
            String winner = top.isEmpty() ? "никто" : nameOf(top.get(0).getKey());
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_DEATH, 0.7f, 1.2f);
                p.sendTitle("§6§lПОБЕДИТЕЛЬ: " + winner, "§eИвент окончен", 10, 70, 20);
            }
            Bukkit.broadcastMessage("§8§m                                        ");
            Bukkit.broadcastMessage("§c§lАДМИН-АБЬЮЗ §7— топ-3:");
            if (top.isEmpty()) {
                Bukkit.broadcastMessage("§7Никто не собрал ни одной овцы. Позор.");
            } else {
                String[] medals = {"§6#1", "§7#2", "§c#3"};
                for (int i = 0; i < top.size(); i++)
                    Bukkit.broadcastMessage(medals[i] + " §f" + nameOf(top.get(i).getKey())
                            + " §8— §a" + top.get(i).getValue() + " овец");
            }
            Bukkit.broadcastMessage("§8§m                                        ");
        }

        bars.values().forEach(BossBar::removeAll);
        bars.clear();
        scores.clear();   // статистика сброшена, награды остаются
        collected = 0;
        bossId = null;
    }
}
