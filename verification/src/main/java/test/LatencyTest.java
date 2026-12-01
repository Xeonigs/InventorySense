package test;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;

public class LatencyTest implements ClientModInitializer {
    static Minecraft mc;
    static BlockPos a;


    public void onInitializeClient() {
        if (Boolean.getBoolean("inventorysense.fullInventory")) {
            new FullInventoryTest().onInitializeClient();
            return;
        }
        Thread.ofPlatform().daemon().name("Pickup and refill checks").start(()->{
            try {
                while ((mc=Minecraft.getInstance())==null) Thread.sleep(100);
                waitFor(()->mc.gui.screen() instanceof TitleScreen && mc.gui.overlay()==null);
                client(()->{mc.createWorldOpenFlows().createFreshLevel("LatencyTest",
                    new LevelSettings("LatencyTest",GameType.SURVIVAL,LevelSettings.DifficultySettings.DEFAULT,false,WorldDataConfiguration.DEFAULT),
                    new WorldOptions(9999L,false,false),WorldPresets::createNormalWorldDimensions,mc.gui.screen());return null;});
                waitFor(()->mc.player!=null && mc.gui.screen()==null);
                server(()->{sp().getInventory().setItem(4,new ItemStack(Items.DIAMOND_SHOVEL));sp().inventoryMenu.broadcastChanges();});
                waitFor(()->inv(4).is(Items.DIAMOND_SHOVEL));screen();
                client(()->{key(own(4));return null;});close();

                for (boolean offhand : new boolean[]{false,true}) {
                    stage("Immediate refill " + offhand);
                    if(offhand) setupTorch(23); else setup(Items.COBBLESTONE,23);
                    client(()->{
                        var hand=offhand?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
                        var result=mc.gameMode.useItemOn(mc.player,hand,new BlockHitResult(Vec3.atCenterOf(a).add(0,.5,0),Direction.UP,a,false));
                        require(result.consumesAction(),"successful use");
                        require(inv(offhand?40:0).getCount()==23 && inv(9).isEmpty(),"refill before a server reply");
                        return null;
                    });
                    waitServer(()->count(offhand?40:0)==23&&count(9)==0);
                    Thread.sleep(600);
                    client(()->{require(inv(offhand?40:0).getCount()==23&&inv(9).isEmpty(),"client remains in sync");return null;});
                }
                stage("Rejected placement reconciliation");
                setup(Items.COBBLESTONE,23);
                server(()->sp().setGameMode(GameType.ADVENTURE));
                Thread.sleep(300);
                client(()->{
                    mc.gameMode.setLocalMode(GameType.SURVIVAL);
                    mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(a).add(0,.5,0),Direction.UP,a,false));
                    return null;
                });
                waitServer(()->count(0)==23&&count(9)==1);
                waitFor(()->inv(0).getCount()==23&&inv(9).getCount()==1);
                server(()->{require(sp().level().getBlockState(a.above()).isAir(),"rejected block stays absent");sp().setGameMode(GameType.SURVIVAL);});
                Thread.sleep(300);
                stage("Extra right-click overlap");mode("Instant");setupTorch(19);useTorch();
                waitServer(()->count(40)==0&&count(9)==19);
                server(()->drop(new ItemStack(Items.DIAMOND_SHOVEL)));verifyPickup();
                client(()->{KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT));return null;});
                waitServer(()->count(40)==19&&count(9)==0);
                stage("Instant pickup overlap");mode("Extra right-click");mode("Off");setupTorch(23);
                server(()->drop(new ItemStack(Items.DIAMOND_SHOVEL)));
                useTorch();verifyPickup();
                waitServer(()->count(40)==23&&count(9)==0);
                client(()->{require(inv(40).getCount()==23&&inv(9).isEmpty()&&menu().getCarried().isEmpty(),"final client inventory");return null;});
                stage("Refill disabled");mode("Instant");mode("Extra right-click");setupTorch(13);useTorch();
                waitServer(()->count(40)==0&&count(9)==13);
                Thread.sleep(300);
                client(()->{require(inv(40).isEmpty()&&inv(9).getCount()==13,"Off keeps donor");return null;});

                stage("Rapid four-item pickup");
                var tools=new Item[]{Items.DIAMOND_SHOVEL,Items.DIAMOND_AXE,Items.DIAMOND_PICKAXE,Items.DIAMOND_SWORD};
                server(()->{var inventory=sp().getInventory();inventory.clearContent();for(int i=0;i<4;i++)inventory.setItem(4+i,new ItemStack(tools[i]));sp().inventoryMenu.broadcastChanges();});
                waitFor(()->inv(7).is(Items.DIAMOND_SWORD));screen();
                client(()->{for(int i=1;i<4;i++)key(own(4+i));return null;});close();
                server(()->{sp().getInventory().clearContent();sp().inventoryMenu.broadcastChanges();});
                waitFor(()->inv(4).isEmpty()&&inv(7).isEmpty());
                server(()->{for(var tool:tools)drop(new ItemStack(tool));});
                waitFor(()->{for(int i=0;i<4;i++)if(!inv(4+i).is(tools[i]))return false;return true;});
                waitServer(()->{for(int i=0;i<4;i++)if(!sp().getInventory().getItem(4+i).is(tools[i]))return false;return true;});
                Thread.sleep(400);
                server(()->require(java.util.stream.IntStream.range(0,41).map(i->count(i)).sum()==4,"server pickup count"));
                client(()->{require(java.util.stream.IntStream.range(0,41).map(i->inv(i).getCount()).sum()==4&&menu().getCarried().isEmpty(),"client pickup count");return null;});
                Files.writeString(Path.of("pass.txt"),"PASS immediate main/offhand refill before server reply; rejected placement preserves 24 blocks and resyncs; extra-click, Off, pickup/refill overlap and four-item pickup preserve counts and cursor.");
            }catch(Throwable e){e.printStackTrace();try{Files.writeString(Path.of("fail.txt"),e.toString());}catch(Exception ignored){}}
            finally{if(mc!=null)mc.execute(mc::stop);}
        });
    }

    static void verifyPickup()throws Exception{
        Thread.sleep(1800);client(()->{Files.writeString(Path.of("state.txt"),Files.readString(Path.of("progress.txt"))+" inv="+java.util.stream.IntStream.range(0,41).filter(i->!inv(i).isEmpty()).mapToObj(i->i+"="+inv(i)).toList()+" block="+mc.level.getBlockState(a.above())+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);return null;});waitFor(()->inv(4).is(Items.DIAMOND_SHOVEL));waitServer(()->sp().getInventory().getItem(4).is(Items.DIAMOND_SHOVEL)&&sp().level().getBlockState(a.above()).is(Blocks.TORCH)&&sp().getMainHandItem().is(Items.IRON_PICKAXE));
    }
    static void setupTorch(int supply)throws Exception {
        setup(Items.IRON_PICKAXE,1);
        server(()->{var inv=sp().getInventory();inv.setItem(40,new ItemStack(Items.TORCH));inv.setItem(9,new ItemStack(Items.TORCH,supply));sp().inventoryMenu.broadcastChanges();});
        waitFor(()->inv(40).is(Items.TORCH)&&inv(9).getCount()==supply&&mc.level.getBlockState(a.above()).isAir());
    }
    static void useTorch()throws Exception {
        client(()->{mc.hitResult=new BlockHitResult(Vec3.atCenterOf(a).add(0,.5,0),Direction.UP,a,false);
            var method=Minecraft.class.getDeclaredMethod("startUseItem");method.setAccessible(true);method.invoke(mc);return null;});
    }
    static int count(int index){return sp().getInventory().getItem(index).getCount();}
    static void mode(String from)throws Exception{
        client(()->{var screen=(net.minecraft.client.gui.screens.Screen)Class.forName("dev.inventorysense.SettingsScreen").getConstructors()[0].newInstance(new Object[]{null});mc.gui.setScreen(screen);return null;});
        press("Hotbar refill: "+from);press("Done");
    }
    static void setup(Item item,int count)throws Exception{
        server(()->{a=sp().blockPosition().offset(2,0,0);sp().level().setBlockAndUpdate(a,Blocks.STONE.defaultBlockState());
            sp().level().setBlockAndUpdate(a.above(),Blocks.AIR.defaultBlockState());
            var inv=sp().getInventory();inv.clearContent();inv.setItem(0,new ItemStack(item));inv.setItem(9,new ItemStack(item,count));sp().inventoryMenu.broadcastChanges();});
        waitFor(()->inv(0).is(item)&&inv(0).getCount()==1&&inv(9).getCount()==count&&mc.level.getBlockState(a.above()).isAir());
    }
    static void stage(String s)throws Exception{Files.writeString(Path.of("progress.txt"),s);}
    static void press(String label)throws Exception{press(label,()->{});}
    static void press(String label,Runnable verify)throws Exception{
        client(()->{var screen=mc.gui.screen();
            var b=screen.children().stream().filter(e->e instanceof net.minecraft.client.gui.components.Button).map(e->(net.minecraft.client.gui.components.Button)e).filter(e->e.visible && e.active && e.getMessage().getString().equals(label)).findFirst().orElseThrow(()->new AssertionError("Missing "+label+" on "+screen.getTitle()));
            var mouse=new MouseButtonEvent(b.getX()+b.getWidth()/2.,b.getY()+b.getHeight()/2.,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
            require(screen.mouseClicked(mouse,false),"click "+label);screen.mouseReleased(mouse);verify.run();return null;});
    }
    static void screen()throws Exception {client(()->{mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));return null;});}
    static ItemStack inv(int i){return mc.player.getInventory().getItem(i);}
    static void drop(ItemStack stack){
        var sp=sp();var entity=new net.minecraft.world.entity.item.ItemEntity(sp.level(),sp.getX(),sp.getY()+0.15,sp.getZ(),stack,0,0,0);
        entity.setPickUpDelay(20);sp.level().addFreshEntity(entity);
    }
    static void close()throws Exception {client(()->{mc.gui.screen().onClose();return null;});Thread.sleep(300);}
    static AbstractContainerMenu menu(){return mc.player.containerMenu;}
    static Slot own(int i){return menu().slots.stream().filter(s->s.container==mc.player.getInventory()&&s.getContainerSlot()==i).findFirst().orElseThrow();}
    static void require(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    static <T>T client(Callable<T> work)throws Exception {
        var future=new CompletableFuture<T>();mc.execute(()->{try{future.complete(work.call());}catch(Throwable e){future.completeExceptionally(e);}});return future.get(120,TimeUnit.SECONDS);
    }
    static void waitFor(BooleanSupplier ready)throws Exception{
        long until=System.currentTimeMillis()+40000;
        while(!client(ready::getAsBoolean)){if(System.currentTimeMillis()>until)throw new AssertionError("Timeout "+client(()->String.valueOf(mc.gui.screen())));Thread.sleep(100);}
    }
    static void waitServer(BooleanSupplier ready)throws Exception {
        long limit=System.nanoTime()+10_000_000_000L;
        while(!mc.getSingleplayerServer().submit(ready::getAsBoolean).get(2,TimeUnit.SECONDS)) {
            if(System.nanoTime()>limit) throw new AssertionError("Timeout awaiting server state");
            Thread.sleep(50);
        }
    }
    static ServerPlayer sp(){return mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();}
    static void server(Runnable r)throws Exception{mc.getSingleplayerServer().submit(r).get(15,TimeUnit.SECONDS);}
    static int origin(String name)throws Exception{Field f=AbstractContainerScreen.class.getDeclaredField(name);f.setAccessible(true);return f.getInt(mc.gui.screen());}
    static void hover(Slot slot)throws Exception{
        var w=mc.getWindow();double x=origin("leftPos")+slot.x+8,y=origin("topPos")+slot.y+8;
        mc.mouseHandler.onMove(w.handle(),x*w.getScreenWidth()/w.getGuiScaledWidth(),y*w.getScreenHeight()/w.getGuiScaledHeight(),0,0);
    }
    static void key(Slot slot)throws Exception{
        hover(slot);var w=mc.getWindow();
        var key=new KeyEvent(InputConstants.KEY_R,'r',0);
        mc.keyboardHandler.keyPress(w.handle(),InputConstants.PRESS,key);
        mc.keyboardHandler.keyPress(w.handle(),InputConstants.RELEASE,key);
    }
}
