package com.example.disenchant;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SimpleDisenchant extends JavaPlugin implements Listener {

    private static final String GUI_TITLE = ChatColor.DARK_PURPLE + "Pilih Enchant untuk Dilepas";
    private final Map<UUID, ItemStack> activeTargetItems = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("SimpleDisenchant v2.0 berhasil diaktifkan!");
    }

    @Override
    public void onDisable() {
        activeTargetItems.clear();
        getLogger().info("SimpleDisenchant dinonaktifkan.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("disenchant")) {
            return false;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage(msg("not-player"));
            return true;
        }

        Player player = (Player) sender;
        if (!player.hasPermission("simpledisenchant.use")) {
            player.sendMessage(msg("no-permission"));
            return true;
        }

        ItemStack itemInHand = player.getInventory().getItemInMainHand();
        if (itemInHand.getType() == Material.AIR || !isToolOrArmor(itemInHand.getType())) {
            player.sendMessage(msg("invalid-item"));
            return true;
        }

        ItemMeta meta = itemInHand.getItemMeta();
        if (meta == null || !meta.hasEnchants()) {
            player.sendMessage(msg("no-enchants"));
            return true;
        }

        openDisenchantGui(player, itemInHand, meta.getEnchants());
        return true;
    }

    private void openDisenchantGui(Player player, ItemStack targetItem, Map<Enchantment, Integer> enchants) {
        int size = ((enchants.size() - 1) / 9 + 1) * 9;
        size = Math.min(Math.max(size, 9), 54);

        Inventory gui = Bukkit.createInventory(null, size, GUI_TITLE);

        int xpCost = Math.max(0, getConfig().getInt("cost.xp-levels", 3));
        Material costMaterial = parseMaterial(getConfig().getString("cost.item-material", "BOOK"));
        int costAmount = Math.max(0, getConfig().getInt("cost.item-amount", 1));

        int slot = 0;
        for (Map.Entry<Enchantment, Integer> entry : enchants.entrySet()) {
            if (slot >= size) break;

            Enchantment enchant = entry.getKey();
            int level = entry.getValue();
            String enchantName = formatEnchantName(enchant);

            ItemStack icon = new ItemStack(Material.ENCHANTED_BOOK);
            ItemMeta iconMeta = icon.getItemMeta();
            if (iconMeta != null) {
                iconMeta.setDisplayName(ChatColor.AQUA + enchantName + " " + ChatColor.YELLOW + "Lv." + level);

                List<String> lore = new ArrayList<>();
                lore.add(ChatColor.GRAY + "Klik untuk melepas enchant ini");
                lore.add(ChatColor.GRAY + "menjadi Enchanted Book.");
                lore.add("");
                lore.add(ChatColor.GOLD + "Biaya:");
                lore.add(ChatColor.WHITE + "- XP: " + ChatColor.GREEN + xpCost + " Level");
                if (costMaterial != null && costAmount > 0) {
                    lore.add(ChatColor.WHITE + "- Item: " + ChatColor.GREEN + costAmount + "x " + formatMaterialName(costMaterial));
                }

                iconMeta.setLore(lore);
                iconMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                icon.setItemMeta(iconMeta);
            }

            icon = tagEnchantKey(icon, enchant);
            gui.setItem(slot++, icon);
        }

        activeTargetItems.put(player.getUniqueId(), targetItem);
        player.openInventory(gui);
    }

    private ItemStack tagEnchantKey(ItemStack item, Enchantment enchantment) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        List<String> lore = meta.getLore() != null ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add(ChatColor.DARK_GRAY + "ID: " + enchantment.getKey().toString());
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private Enchantment extractEnchantment(ItemStack clickedItem) {
        ItemMeta meta = clickedItem.getItemMeta();
        if (meta == null || meta.getLore() == null) return null;

        for (String line : meta.getLore()) {
            String stripped = ChatColor.stripColor(line);
            if (stripped != null && stripped.startsWith("ID: ")) {
                String keyStr = stripped.substring(4).trim();
                NamespacedKey key = NamespacedKey.fromString(keyStr);
                if (key != null) {
                    return Registry.ENCHANTMENT.get(key);
                }
            }
        }
        return null;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!event.getView().getTitle().equals(GUI_TITLE)) {
            return;
        }
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getWhoClicked();

        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) {
            return;
        }

        Enchantment chosenEnchant = extractEnchantment(clicked);
        if (chosenEnchant == null) {
            return;
        }

        ItemStack targetItem = activeTargetItems.get(player.getUniqueId());
        ItemStack currentHand = player.getInventory().getItemInMainHand();
        if (targetItem == null || !targetItem.equals(currentHand) || !targetItem.containsEnchantment(chosenEnchant)) {
            player.closeInventory();
            player.sendMessage(msg("invalid-item"));
            return;
        }

        int xpCost = Math.max(0, getConfig().getInt("cost.xp-levels", 3));
        Material costMaterial = parseMaterial(getConfig().getString("cost.item-material", "BOOK"));
        int costAmount = Math.max(0, getConfig().getInt("cost.item-amount", 1));

        if (xpCost > 0 && player.getLevel() < xpCost) {
            player.closeInventory();
            player.sendMessage(msg("not-enough-xp").replace("%xp%", String.valueOf(xpCost)));
            return;
        }

        if (costMaterial != null && costAmount > 0 && !hasEnoughItem(player.getInventory(), costMaterial, costAmount)) {
            player.closeInventory();
            player.sendMessage(msg("not-enough-item")
                    .replace("%amount%", String.valueOf(costAmount))
                    .replace("%item%", formatMaterialName(costMaterial)));
            return;
        }

        int level = targetItem.getEnchantmentLevel(chosenEnchant);

        if (xpCost > 0) {
            player.setLevel(player.getLevel() - xpCost);
        }
        if (costMaterial != null && costAmount > 0) {
            removeItems(player.getInventory(), costMaterial, costAmount);
        }

        targetItem.removeEnchantment(chosenEnchant);

        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK, 1);
        EnchantmentStorageMeta bookMeta = (EnchantmentStorageMeta) book.getItemMeta();
        if (bookMeta != null) {
            bookMeta.addStoredEnchant(chosenEnchant, level, true);
            book.setItemMeta(bookMeta);
        }

        HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(book);
        if (!leftover.isEmpty()) {
            for (ItemStack drop : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), drop);
            }
            player.sendMessage(msg("inventory-full"));
        }

        player.closeInventory();
        player.sendMessage(msg("success")
                .replace("%enchant%", formatEnchantName(chosenEnchant))
                .replace("%level%", String.valueOf(level)));
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getView().getTitle().equals(GUI_TITLE)) {
            activeTargetItems.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (activeTargetItems.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        activeTargetItems.remove(event.getPlayer().getUniqueId());
    }

    private boolean hasEnoughItem(Inventory inv, Material material, int amount) {
        int count = 0;
        for (ItemStack stack : inv.getContents()) {
            if (stack != null && stack.getType() == material) {
                count += stack.getAmount();
                if (count >= amount) return true;
            }
        }
        return false;
    }

    private void removeItems(Inventory inv, Material material, int amount) {
        int remaining = amount;
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack stack = contents[i];
            if (stack != null && stack.getType() == material) {
                int take = Math.min(remaining, stack.getAmount());
                int newAmount = stack.getAmount() - take;
                if (newAmount <= 0) {
                    inv.setItem(i, null);
                } else {
                    stack.setAmount(newAmount);
                }
                remaining -= take;
                if (remaining <= 0) break;
            }
        }
    }

    private Material parseMaterial(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("NONE")) return null;
        return Material.matchMaterial(raw.trim());
    }

    private String msg(String path) {
        String raw = getConfig().getString("messages." + path, "");
        return ChatColor.translateAlternateColorCodes('&', raw);
    }

    private boolean isToolOrArmor(Material material) {
        String name = material.name();
        return name.endsWith("_SWORD")
                || name.endsWith("_AXE")
                || name.endsWith("_PICKAXE")
                || name.endsWith("_SHOVEL")
                || name.endsWith("_HOE")
                || name.equals("BOW")
                || name.equals("CROSSBOW")
                || name.equals("TRIDENT")
                || name.equals("FISHING_ROD")
                || name.equals("SHIELD")
                || name.equals("ELYTRA")
                || name.endsWith("_HELMET")
                || name.endsWith("_CHESTPLATE")
                || name.endsWith("_LEGGINGS")
                || name.endsWith("_BOOTS");
    }

    private String formatEnchantName(Enchantment enchantment) {
        String raw = enchantment.getKey().getKey().replace('_', ' ');
        String[] words = raw.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (!w.isEmpty()) {
                sb.append(Character.toUpperCase(w.charAt(0)))
                  .append(w.substring(1).toLowerCase())
                  .append(" ");
            }
        }
        return sb.toString().trim();
    }

    private String formatMaterialName(Material material) {
        String raw = material.name().replace('_', ' ');
        String[] words = raw.split(" ");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (!w.isEmpty()) {
                sb.append(Character.toUpperCase(w.charAt(0)))
                  .append(w.substring(1).toLowerCase())
                  .append(" ");
            }
        }
        return sb.toString().trim();
    }
}
