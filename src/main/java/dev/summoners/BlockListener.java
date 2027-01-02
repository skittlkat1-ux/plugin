package dev.summoners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceSmeltEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;

/** Placing, breaking and protecting summoner blocks. */
public final class BlockListener implements Listener {

    private final Store store;
    private final SummonerBlocks blocks;
    /** Set once the mining gear exists. */
    MiningGear mining;

    BlockListener(Store store, SummonerBlocks blocks) {
        this.store = store;
        this.blocks = blocks;
    }

    private boolean isSummoner(Block block) {
        return store.placed.containsKey(BlockKey.of(block));
    }

    /** A block a summoner placed that is still there. */
    private boolean isGenerated(Block block) {
        PlacedSummoner record = store.generated.get(BlockKey.of(block));
        return record != null && record.material == block.getType();
    }

    /** Summoners and their placed blocks must not be moved, blown up or changed. */
    private boolean isProtected(Block block) {
        return isSummoner(block) || isGenerated(block);
    }

    private void protect(Cancellable event, Block block) {
        if (isProtected(block)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlaceCheck(BlockPlaceEvent event) {
        UUID id = blocks.typeId(event.getItemInHand());
        if (id != null && store.byId(id) == null) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text("That summoner type has been deleted.", NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        // Anything a player places replaces whatever a summoner once put there.
        if (store.generated.remove(BlockKey.of(event.getBlockPlaced())) != null) {
            store.markUnsaved();
        }
        UUID id = blocks.typeId(event.getItemInHand());
        if (id != null) {
            Block block = event.getBlockPlaced();
            PlacedSummoner placed = new PlacedSummoner(id, block.getType());
            placed.size = blocks.size(event.getItemInHand());
            SummonerType type = store.byId(id);
            if (type != null && type.growsOre()) {
                // The first ore grows straight away rather than after the wait.
                placed.elapsed = type.interval * 20;
            }
            store.placed.put(BlockKey.of(block), placed);
            store.save();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        PlacedSummoner placed = store.placed.get(BlockKey.of(block));
        if (placed == null) {
            mineGenerated(event);
            return;
        }
        SummonerType type = store.byId(placed.typeId);
        store.placed.remove(BlockKey.of(block));
        store.save();
        if (type != null) {
            event.setDropItems(false);
            event.setExpToDrop(0);
            block.getWorld().dropItemNaturally(block.getLocation(), blocks.create(type, placed.size));
        }
    }

    private void mineGenerated(BlockBreakEvent event) {
        Block block = event.getBlock();
        PlacedSummoner record = store.generated.remove(BlockKey.of(block));
        if (record == null) {
            return;
        }
        store.markUnsaved();
        SummonerType type = store.byId(record.typeId);
        if (type == null || record.material != block.getType()) {
            return;
        }
        boolean creative = event.getPlayer().getGameMode() == GameMode.CREATIVE;
        if (type.orbXp >= 0 && !creative) {
            event.setExpToDrop(type.orbXp);
        }
        if (creative) {
            if (!type.loot.isEmpty()) {
                event.setDropItems(false);
            }
            return;
        }
        Player player = event.getPlayer();
        int times = mining == null ? 1 : mining.mined(player, block, record);
        ItemStack tool = mining == null ? player.getInventory().getItemInMainHand() : mining.harvestTool(player);
        if (record.original != null) {
            // Raw gold made by the Amber set drops what the block was before. It is broken either way.
            block.setType(record.original, false);
        }
        List<ItemStack> drops;
        if (!type.loot.isEmpty()) {
            drops = type.rollDrops(1);
        } else if (block.getState() instanceof TileState) {
            // Blocks holding data, such as shulker boxes, keep their normal drops so nothing is lost.
            // They are never multiplied, which would copy their contents.
            return;
        } else {
            // Normal drops for the tool in hand, so the right tool, fortune and silk touch still count.
            drops = List.copyOf(block.getDrops(tool, player));
            // These blocks mine like stone, so any pickaxe collects them, as it would stone.
            if (drops.isEmpty() && tool.getType().name().endsWith("_PICKAXE")) {
                drops = List.copyOf(block.getDrops(tool.withType(Material.NETHERITE_PICKAXE), player));
            }
        }
        event.setDropItems(false);
        for (int i = 0; i < times; i++) {
            giveOrDrop(player, block, drops);
        }
    }

    /** Puts items straight into the inventory. Only what does not fit is dropped. */
    private static void giveOrDrop(Player player, Block block, List<ItemStack> drops) {
        for (ItemStack drop : drops) {
            if (Pouch.stash(player, drop)) {
                continue;
            }
            player.getInventory().addItem(drop.clone()).values()
                    .forEach(left -> block.getWorld().dropItemNaturally(block.getLocation(), left));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLiquidFlow(BlockFromToEvent event) {
        protect(event, event.getToBlock());
    }

    /** Stops spawn eggs, chests-style menus and other right-click actions on summoners. */
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null
                && isSummoner(event.getClickedBlock())) {
            event.setUseInteractedBlock(Event.Result.DENY);
            ItemStack held = event.getItem();
            if (held != null && held.getType().name().endsWith("_SPAWN_EGG")) {
                event.setUseItemInHand(Event.Result.DENY);
            }
        }
    }

    private void keepSummoners(List<Block> exploded) {
        exploded.removeIf(this::isProtected);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        keepSummoners(event.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        keepSummoners(event.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isProtected)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(this::isProtected)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void onFade(BlockFadeEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecay(LeavesDecayEvent event) {
        protect(event, event.getBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent event) {
        protect(event, event.getBlock());
    }

    // A summoner made of planks, iron and so on must not be used up as an ingredient or fuel.

    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        for (ItemStack stack : event.getInventory().getMatrix()) {
            if (blocks.typeId(stack) != null) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent event) {
        if (event.getBlock().getState() instanceof org.bukkit.block.Crafter crafter) {
            for (ItemStack stack : crafter.getInventory().getContents()) {
                if (blocks.typeId(stack) != null) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFuel(FurnaceBurnEvent event) {
        if (blocks.typeId(event.getFuel()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSmelt(FurnaceSmeltEvent event) {
        if (blocks.typeId(event.getSource()) != null) {
            event.setCancelled(true);
        }
    }
}
