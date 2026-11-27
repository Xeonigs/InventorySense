package verify;

import dev.inventorytweaks.ClientReservations.HoverAction;
import dev.inventorytweaks.CraftingChain;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import verify.mixin.*;

public final class SurvivalCheck implements ClientModInitializer {
    private Minecraft mc;
    private String stage = "title screen";
    private BlockPos anchor;

    @Override public void onInitializeClient() {
        Thread.ofPlatform().daemon().name("InventoryTweaks survival checks").start(() -> {
            try {
                mc = Minecraft.getInstance();
                waitClient(() -> mc.screen instanceof TitleScreen && mc.getOverlay() == null);
                mark("survival world");
                client(() -> {
                    var data = WorldDataConfiguration.DEFAULT;
                    var settings = new LevelSettings("Verification", GameType.SURVIVAL, false, Difficulty.PEACEFUL, false,
                            new GameRules(data.enabledFeatures()), data);
                    mc.createWorldOpenFlows().createFreshLevel("Verification", settings, new WorldOptions(6395L, false, false),
                            WorldPresets::createFlatWorldDimensions, mc.screen);
                });
                waitClient(() -> mc.player != null && mc.screen == null);
                checkPickup();
                checkSort();
                checkRefill();
                checkCraft();
                Files.writeString(Path.of("pass.txt"), "PASS " + mc.getLaunchedVersion() +
                        " survival: shovel reserved and picked up into slot 5, 40 + 30 stone sorted to 64 + 6, last block placed and hand refilled from backup, log and iron block crafted into hopper and deposited.");
            } catch (Throwable error) {
                error.printStackTrace();
                try { Files.writeString(Path.of("fail.txt"), stage + ": " + error); } catch (Exception ignored) {}
            } finally { if (mc != null) mc.execute(mc::stop); }
        });
    }
    private void checkPickup() throws Exception {
        mark("reservation");
        server(() -> {
            var inv = player().getInventory(); inv.clearContent(); inv.setItem(4,new ItemStack(Items.DIAMOND_SHOVEL));
            player().inventoryMenu.broadcastChanges();
        });
        waitClient(() -> item(4).is(Items.DIAMOND_SHOVEL));
        client(() -> {
            mc.setScreen(new InventoryScreen(mc.player));
            var key = (HoverAction)mc.screen;
            var slot = own(4);
            require(key.inventorytweaks$press(x(slot),y(slot),false) && key.inventorytweaks$release(), "reserve occupied slot");
            mc.screen.onClose();
        });
        server(() -> { player().getInventory().removeItemNoUpdate(4); player().inventoryMenu.broadcastChanges(); });
        waitClient(() -> item(4).isEmpty());
        server(() -> {
            var p = player();
            var entity = new ItemEntity(p.level(),p.getX(),p.getY(),p.getZ(),new ItemStack(Items.DIAMOND_SHOVEL));
            entity.setNoPickUpDelay(); p.level().addFreshEntity(entity);
        });
        waitServer(() -> player().getInventory().getItem(4).is(Items.DIAMOND_SHOVEL));
    }
    private void checkSort() throws Exception {
        mark("sort");
        server(() -> {
            var i=player().getInventory();
            i.setItem(9,new ItemStack(Items.STONE,40)); i.setItem(10,new ItemStack(Items.STONE,30));
            player().inventoryMenu.broadcastChanges();
        });
        waitClient(() -> item(9).getCount()==40 && item(10).getCount()==30);
        client(() -> {
            mc.setScreen(new InventoryScreen(mc.player)); var key=(HoverAction)mc.screen; var slot=own(10);
            require(key.inventorytweaks$pressSort(x(slot),y(slot),false) && key.inventorytweaks$releaseSort(),"sort key");
        });
        waitServer(() -> {
            var i=player().getInventory();
            var counts=java.util.stream.IntStream.range(0,36).mapToObj(i::getItem).filter(s->s.is(Items.STONE))
                    .map(ItemStack::getCount).sorted().toList();
            return counts.equals(java.util.List.of(6,64)) && i.getItem(4).is(Items.DIAMOND_SHOVEL) && player().containerMenu.getCarried().isEmpty();
        });
        client(() -> mc.screen.onClose());
    }
    private void checkRefill() throws Exception {
        mark("refill");
        server(() -> {
            var p=player(); var i=p.getInventory(); i.clearContent();
            i.setItem(0,new ItemStack(Items.COBBLESTONE)); i.setItem(9,new ItemStack(Items.COBBLESTONE,11)); p.inventoryMenu.broadcastChanges();
            anchor=p.blockPosition().offset(2,0,0); p.level().setBlockAndUpdate(anchor,Blocks.STONE.defaultBlockState());
            p.level().setBlockAndUpdate(anchor.above(),Blocks.AIR.defaultBlockState());
        });
        waitClient(() -> item(0).is(Items.COBBLESTONE) && item(9).getCount()==11 && mc.level.getBlockState(anchor).is(Blocks.STONE));
        client(() -> require(mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(anchor).add(0,.5,0),Direction.UP,anchor,false)).consumesAction(),"place the final block"));
        waitServer(() -> player().level().getBlockState(anchor.above()).is(Blocks.COBBLESTONE)
                && player().getInventory().getItem(0).getCount()==11 && player().getInventory().getItem(9).isEmpty());
    }
    private void checkCraft() throws Exception {
        mark("craft");
        server(() -> {
            var p=player(); p.awardRecipes(mc.getSingleplayerServer().getRecipeManager().getRecipes());
            p.getInventory().clearContent(); p.getInventory().setItem(9,new ItemStack(Items.OAK_LOG,2));
            p.getInventory().setItem(10,new ItemStack(Items.IRON_BLOCK)); p.inventoryMenu.broadcastChanges();
            p.level().setBlockAndUpdate(anchor,Blocks.CRAFTING_TABLE.defaultBlockState());
            p.openMenu(p.level().getBlockState(anchor).getMenuProvider(p.level(),anchor));
        });
        waitClient(() -> mc.screen instanceof CraftingScreen && item(9).getCount()==2);
        client(() -> {
            var book=((RecipeScreenAccess)mc.screen).verifyBook(); if (!book.isVisible()) book.toggleVisibility();
            var ctx=SlotDisplayContext.fromLevel(mc.level);
            for(var group:mc.player.getRecipeBook().getCollections()) for(var recipe:group.getRecipes())
                if(recipe.display().result().resolveForFirstStack(ctx).is(Items.HOPPER)) {
                    require(((BookAccess)book).verifySelect(group,recipe.id()),"select layered hopper recipe");
                    require(CraftingChain.ghost(menu(),menu().getSlot(0)).is(Items.HOPPER),"hopper preview");
                    return;
                }
            throw new AssertionError("hopper recipe missing");
        });
        waitServer(() -> player().getInventory().getItem(9).getCount()==2 && player().getInventory().getItem(10).getCount()==1
                && player().containerMenu.getCarried().isEmpty());
        client(() -> { click(menu().getSlot(0)); require(menu().getCarried().is(Items.HOPPER),"craft onto cursor"); click(own(23)); });
        waitServer(this::depositedHopperAndLeftovers);
    }
    private boolean depositedHopperAndLeftovers() {
        int iron=0,items=0; for(int i=0;i<36;i++){var stack=player().getInventory().getItem(i); items+=stack.getCount(); if(stack.is(Items.IRON_INGOT))iron+=stack.getCount();}
        return iron==4 && items==5 && player().getInventory().getItem(23).is(Items.HOPPER) && player().containerMenu.getCarried().isEmpty();
    }
    private void click(Slot s){double x=x(s),y=y(s); require(mc.screen.mouseClicked(x,y,0),"mouse click "+s.index); mc.screen.mouseReleased(x,y,0);}
    private int x(Slot s){return ((ScreenAccess)mc.screen).verifyLeft()+s.x+8;}
    private int y(Slot s){return ((ScreenAccess)mc.screen).verifyTop()+s.y+8;}
    private AbstractContainerMenu menu(){return mc.player.containerMenu;}
    private Slot own(int i){return menu().getSlot(menu().findSlot(mc.player.getInventory(),i).orElseThrow());}
    private ItemStack item(int i){return mc.player.getInventory().getItem(i);}
    private ServerPlayer player(){return mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();}
    private static void require(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    private void mark(String label)throws Exception{stage=label;Files.writeString(Path.of("stage.txt"),label);}
    private void client(Runnable fn)throws Exception{mc.submit(()->{fn.run();return true;}).get(90,TimeUnit.SECONDS);}
    private void server(Runnable fn)throws Exception{mc.getSingleplayerServer().submit(()->{fn.run();return true;}).get(30,TimeUnit.SECONDS);}
    private void waitClient(BooleanSupplier fn)throws Exception{waitFor(()->mc.submit(()->fn.getAsBoolean()).get(90,TimeUnit.SECONDS));}
    private void waitServer(BooleanSupplier fn)throws Exception{waitFor(()->mc.getSingleplayerServer().submit(()->fn.getAsBoolean()).get(30,TimeUnit.SECONDS));}
    private void waitFor(Callable<Boolean> fn)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(90);while(!fn.call()){if(System.nanoTime()>end)throw new AssertionError("timed out: "+stage);Thread.sleep(75);}}
}
