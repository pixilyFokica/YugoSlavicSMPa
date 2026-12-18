package com.primer;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class GodMacePlugin extends JavaPlugin implements Listener {

    private static final int GOD_MACE_MODEL_DATA = 1001;
    private static final int RAGE_COOLDOWN_SECONDS = 120;
    private static final int RAGE_DURATION_SECONDS = 15;
    private static final TextColor PURE_MAROON = TextColor.fromHexString("#800000");

    private NamespacedKey godMaceKey;
    private NamespacedKey recipeKey;
    private boolean godMaceCrafted = false;
    private final Map<UUID, Long> rageCooldowns = new HashMap<>();

    // Podaci o trenutno zapecacenom God Mace-u
    private Location sealedLocation = null;
    private UUID sealedGlassId = null;
    private UUID sealedMaceId = null;

    @Override
    public void onEnable() {
        godMaceKey = new NamespacedKey(this, "god_mace");
        recipeKey = new NamespacedKey(this, "god_mace_recipe");

        getConfig().addDefault("god_mace_crafted", false);
        getConfig().options().copyDefaults(true);
        saveConfig();

        godMaceCrafted = getConfig().getBoolean("god_mace_crafted", false);

        if (!godMaceCrafted) {
            registerGodMaceRecipe();
        } else {
            getLogger().info("GOD MACE je vec craftovan! Recept nije registrovan.");
        }

        getServer().getPluginManager().registerEvents(this, this);

        for (Player online : Bukkit.getOnlinePlayers()) {
            updateTabDeaths(online);
        }

        getLogger().info("GodMacePlugin je ukljucen!");
    }

    private Component createGoldGradientName(String text) {
        String[] hexColors = {"#FFF275", "#FFE14D", "#FFD000", "#FFB700", "#FFA200", "#FF8C00", "#FFA200", "#FFB700"};
        Component result = Component.empty();
        for (int i = 0; i < text.length(); i++) {
            String hex = hexColors[i % hexColors.length];
            result = result.append(
                    Component.text(String.valueOf(text.charAt(i)), TextColor.fromHexString(hex))
                            .decoration(TextDecoration.BOLD, true)
                            .decoration(TextDecoration.ITALIC, false)
            );
        }
        return result;
    }

    private int getDeaths(UUID playerId) {
        return getConfig().getInt("deaths." + playerId, 0);
    }

    private void addDeath(UUID playerId) {
        int nextDeaths = getDeaths(playerId) + 1;
        getConfig().set("deaths." + playerId, nextDeaths);
        saveConfig();
    }

    private void updateTabDeaths(Player player) {
        int deaths = getDeaths(player.getUniqueId());
        Component tabName = Component.text(player.getName(), NamedTextColor.WHITE)
                .append(Component.text("  " + deaths + "💀", PURE_MAROON));
        player.playerListName(tabName);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        updateTabDeaths(event.getPlayer());
    }

    private ItemStack createGodMace() {
        ItemStack mace = new ItemStack(Material.MACE);
        ItemMeta meta = mace.getItemMeta();
        if (meta != null) {
            meta.displayName(createGoldGradientName("GOD MACE"));
            meta.setLore(List.of(
                    ChatColor.GRAY + "CustomModelData: " + GOD_MACE_MODEL_DATA,
                    ChatColor.DARK_RED + "Udarac: " + ChatColor.WHITE + "+3 Lightning Damage",
                    ChatColor.DARK_RED + "Kill: " + ChatColor.WHITE + "Banuje zrtvu na 1h",
                    ChatColor.RED + "Desni Klik: " + ChatColor.BOLD + "RAGE MODE " + ChatColor.GRAY + "(Cooldown: 120s)",
                    ChatColor.GRAY + "  Daje Strength IV na " + RAGE_DURATION_SECONDS + "s i crvene particle"
            ));
            meta.setCustomModelData(GOD_MACE_MODEL_DATA);
            meta.getPersistentDataContainer().set(godMaceKey, PersistentDataType.BYTE, (byte) 1);

            meta.addEnchant(Enchantment.DENSITY, 8, true);
            meta.addEnchant(Enchantment.BREACH, 8, true);
            meta.addEnchant(Enchantment.WIND_BURST, 3, true);
            meta.addEnchant(Enchantment.UNBREAKING, 5, true);
            meta.setUnbreakable(true);
            mace.setItemMeta(meta);
        }
        return mace;
    }

    private boolean isGodMace(ItemStack item) {
        if (item == null || item.getType() != Material.MACE || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(godMaceKey, PersistentDataType.BYTE);
    }

    private void sealGodMaceAt(Location loc) {
        World world = loc.getWorld();
        if (world == null) return;

        // Ukloni prethodni seal ako postoji
        removeSealedDisplay();

        // Centriraj na blok gde je igrac umro
        Location center = new Location(world, loc.getBlockX() + 0.5, loc.getBlockY() + 0.5, loc.getBlockZ() + 0.5);
        sealedLocation = center;

        // Mini staklena kutija (0.75 x 0.75 x 0.75)
        Location glassSpawn = center.clone().subtract(0.375, 0.375, 0.375);
        BlockDisplay glass = world.spawn(glassSpawn, BlockDisplay.class, entity -> {
            entity.setBlock(Material.GLASS.createBlockData());
            entity.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new AxisAngle4f(0f, 0f, 0f, 1f),
                    new Vector3f(0.75f, 0.75f, 0.75f),
                    new AxisAngle4f(0f, 0f, 0f, 1f)
            ));
            entity.setGlowing(true);
            entity.setGlowColorOverride(Color.fromRGB(255, 200, 0));
            entity.setBillboard(Display.Billboard.FIXED);
        });

        // Mini God Mace unutar stakla
        ItemDisplay maceDisplay = world.spawn(center, ItemDisplay.class, entity -> {
            entity.setItemStack(createGodMace());
            entity.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new AxisAngle4f(0f, 0f, 0f, 1f),
                    new Vector3f(0.55f, 0.55f, 0.55f),
                    new AxisAngle4f(0f, 0f, 0f, 1f)
            ));
            entity.setBillboard(Display.Billboard.CENTER);
        });

        sealedGlassId = glass.getUniqueId();
        sealedMaceId = maceDisplay.getUniqueId();

        world.playSound(center, Sound.BLOCK_GLASS_PLACE, 1.2f, 0.8f);
        world.spawnParticle(Particle.END_ROD, center, 25, 0.3, 0.3, 0.3, 0.04);

        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();
        Bukkit.broadcastMessage(ChatColor.GOLD + "" + ChatColor.BOLD + "The GOD MACE has been sealed " + ChatColor.YELLOW + x + " " + y + " " + z);
    }

    private void removeSealedDisplay() {
        if (sealedGlassId != null) {
            Entity glass = Bukkit.getEntity(sealedGlassId);
            if (glass != null) glass.remove();
            sealedGlassId = null;
        }
        if (sealedMaceId != null) {
            Entity mace = Bukkit.getEntity(sealedMaceId);
            if (mace != null) mace.remove();
            sealedMaceId = null;
        }
        sealedLocation = null;
    }

    // Kad igrac baci obican Mace blizu zapecacenog God Mace-a, staklo puca i God Mace ispada
    @EventHandler
    public void onDropItem(PlayerDropItemEvent event) {
        if (sealedLocation == null) return;

        Item dropped = event.getItemDrop();
        ItemStack stack = dropped.getItemStack();
        if (stack.getType() != Material.MACE || isGodMace(stack)) return;

        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (sealedLocation == null || !dropped.isValid() || dropped.isDead() || ticks > 100) {
                    cancel();
                    return;
                }
                if (dropped.getWorld().equals(sealedLocation.getWorld())
                        && dropped.getLocation().distanceSquared(sealedLocation) <= 4.0) {
                    World world = sealedLocation.getWorld();
                    Location dropLoc = sealedLocation.clone();

                    // Obrisi ubaceni obican Mace i staklenu kutiju
                    dropped.remove();
                    removeSealedDisplay();

                    if (world != null) {
                        world.playSound(dropLoc, Sound.BLOCK_GLASS_BREAK, 1.5f, 1.0f);
                        world.playSound(dropLoc, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.0f, 1.2f);
                        world.spawnParticle(Particle.BLOCK, dropLoc, 35, 0.3, 0.3, 0.3, Material.GLASS.createBlockData());
                        world.dropItemNaturally(dropLoc, createGodMace());
                    }

                    Bukkit.broadcastMessage(ChatColor.GOLD + "" + ChatColor.BOLD + "The GOD MACE has been unsealed!");
                    cancel();
                    return;
                }
                ticks += 4;
            }
        }.runTaskTimer(this, 4L, 4L);
    }

    private void registerGodMaceRecipe() {
        ShapedRecipe recipe = new ShapedRecipe(recipeKey, createGodMace());
        recipe.shape(
                "HMH",
                "NDN",
                "HMH"
        );
        recipe.setIngredient('H', Material.PLAYER_HEAD);
        recipe.setIngredient('M', Material.MACE);
        recipe.setIngredient('N', Material.NETHERITE_INGOT);
        recipe.setIngredient('D', Material.DRAGON_EGG);

        getServer().addRecipe(recipe);
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        if (event.getRecipe() == null) return;
        ItemStack result = event.getRecipe().getResult();
        if (isGodMace(result) && godMaceCrafted) {
            event.getInventory().setResult(new ItemStack(Material.AIR));
        }
    }

    @EventHandler
    public void onCraft(CraftItemEvent event) {
        if (event.getRecipe() == null) return;
        ItemStack result = event.getRecipe().getResult();
        if (!isGodMace(result)) return;

        if (godMaceCrafted) {
            event.setCancelled(true);
            event.getWhoClicked().sendMessage(ChatColor.RED + "GOD MACE je vec craftovan! Samo jedan moze postojati.");
            return;
        }

        godMaceCrafted = true;
        getConfig().set("god_mace_crafted", true);
        saveConfig();
        getServer().removeRecipe(recipeKey);

        String crafterName = event.getWhoClicked().getName();
        Bukkit.broadcastMessage(ChatColor.GOLD + "" + ChatColor.BOLD + crafterName + ChatColor.YELLOW + " je upravo craftovao jedini " + ChatColor.GOLD + "" + ChatColor.BOLD + "GOD MACE" + ChatColor.YELLOW + " na serveru!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("godmace")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Samo igraci mogu koristiti ovu komandu.");
                return true;
            }
            player.getInventory().addItem(createGodMace());
            player.sendMessage(ChatColor.GREEN + "Dobio si " + ChatColor.GOLD + "" + ChatColor.BOLD + "GOD MACE" + ChatColor.GREEN + "!");
            return true;
        }
        return false;
    }

    @EventHandler
    public void onRightClick(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (!isGodMace(item)) return;

        long now = System.currentTimeMillis();
        long cooldownEnd = rageCooldowns.getOrDefault(player.getUniqueId(), 0L);

        if (now < cooldownEnd) {
            long secondsLeft = (cooldownEnd - now) / 1000L + 1;
            player.sendMessage(ChatColor.RED + "RAGE MODE je na cooldownu! Sacekaj jos " + ChatColor.WHITE + secondsLeft + "s" + ChatColor.RED + ".");
            return;
        }

        rageCooldowns.put(player.getUniqueId(), now + (RAGE_COOLDOWN_SECONDS * 1000L));

        player.addPotionEffect(new PotionEffect(
                PotionEffectType.STRENGTH,
                RAGE_DURATION_SECONDS * 20,
                3,
                false,
                true,
                true
        ));

        player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0f, 1.2f);
        player.sendMessage(ChatColor.DARK_RED + "" + ChatColor.BOLD + "RAGE MODE AKTIVIRAN! " + ChatColor.GRAY + "(Strength IV - " + RAGE_DURATION_SECONDS + "s)");

        Particle.DustOptions redDust = new Particle.DustOptions(Color.RED, 1.6f);
        new BukkitRunnable() {
            int ticksPassed = 0;
            final int maxTicks = RAGE_DURATION_SECONDS * 20;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || ticksPassed >= maxTicks) {
                    cancel();
                    return;
                }
                player.getWorld().spawnParticle(
                        Particle.DUST,
                        player.getLocation().add(0, 1.0, 0),
                        12,
                        0.45,
                        0.6,
                        0.45,
                        redDust
                );
                ticksPassed += 5;
            }
        }.runTaskTimer(this, 0L, 5L);
    }

    @EventHandler
    public void onHitPlayer(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        if (!(event.getEntity() instanceof Player victim)) return;

        ItemStack item = attacker.getInventory().getItemInMainHand();
        if (!isGodMace(item)) return;

        victim.getWorld().strikeLightningEffect(victim.getLocation());
        victim.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, victim.getLocation().add(0, 1, 0), 20, 0.4, 0.5, 0.4, 0.05);
        victim.getWorld().playSound(victim.getLocation(), Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.0f, 1.0f);

        event.setDamage(event.getDamage() + 3.0);
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        addDeath(victim.getUniqueId());
        updateTabDeaths(victim);

        // Proveri da li je zrtva imala God Mace kod sebe
        boolean hadGodMace = false;
        Iterator<ItemStack> it = event.getDrops().iterator();
        while (it.hasNext()) {
            ItemStack drop = it.next();
            if (isGodMace(drop)) {
                it.remove();
                hadGodMace = true;
            }
        }
        if (hadGodMace) {
            sealGodMaceAt(victim.getLocation());
        }

        Player killer = victim.getKiller();
        if (killer == null) return;

        ItemStack weapon = killer.getInventory().getItemInMainHand();
        if (!isGodMace(weapon)) return;

        Date expires = Date.from(Instant.now().plus(Duration.ofHours(1)));
        String reason = ChatColor.translateAlternateColorCodes('&',
                "&c&lUbijen si sa GOD MACE!\n&7Banovan si na &f1 sat&7.");

        getServer().getBanList(BanList.Type.NAME).addBan(
                victim.getName(),
                reason,
                expires,
                killer.getName()
        );

        getServer().getScheduler().runTaskLater(this, () -> {
            if (victim.isOnline()) {
                victim.kickPlayer(reason);
            }
        }, 1L);
    }
}
  
