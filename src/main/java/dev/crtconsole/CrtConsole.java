package dev.crtconsole;

import dev.crtconsole.block.CanvasBlock;
import dev.crtconsole.block.CanvasPixelBlock;
import dev.crtconsole.block.CrtTvBlock;
import dev.crtconsole.block.CrtTvBlockEntity;
import dev.crtconsole.block.PcBlock;
import dev.crtconsole.block.WorldChestBlock;
import dev.crtconsole.chest.WorldChest;
import dev.crtconsole.rift.RiftBlock;
import dev.crtconsole.rift.RiftShardItem;
import dev.crtconsole.rift.RiftSpawner;
import dev.crtconsole.rift.RiftTravel;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CrtConsole implements ModInitializer {
	public static final String MOD_ID = "crtconsole";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** An old television with a game console in front of it, one block for each kind of console. */
	public static final Map<ConsoleType, Block> TELEVISIONS = registerTelevisions();

	/** The Game Boy whose picture is a huge wall of blocks. */
	public static final Block CANVAS = registerWithItem("block_canvas", CanvasBlock::new);

	/** What that wall is made of. It has no item: only the client places it, and only in its own copy of the world. */
	public static final Block CANVAS_PIXEL = registerPixel();

	/** The PC with a second Minecraft on it. */
	public static final Block PC = registerWithItem("pc", PcBlock::new);

	/** The chest with the same contents in all worlds. */
	public static final Block WORLD_CHEST = registerWithItem("world_chest", WorldChestBlock::new);

	/** A tear between this Minecraft and the one on the PC. */
	public static final Block RIFT = registerWithItem("rift", properties -> new RiftBlock(
		properties.instabreak().noCollision().noLootTable().lightLevel(_ -> 11).emissiveRendering(_ -> true)));

	/** Opens a rift where it is used. */
	public static final Item RIFT_SHARD = Registry.register(BuiltInRegistries.ITEM, id("rift_shard"),
		new RiftShardItem(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id("rift_shard")))));

	public static final BlockEntityType<CrtTvBlockEntity> CRT_TV_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
		id("crt_tv"), FabricBlockEntityTypeBuilder.create(CrtTvBlockEntity::new, TELEVISIONS.values().toArray(Block[]::new)).addBlock(PC).build());

	/** The page of the creative inventory with all televisions. */
	public static final CreativeModeTab CONSOLES_TAB = Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("consoles"),
		FabricCreativeModeTab.builder()
			.title(Component.translatable("itemGroup.crtconsole.consoles"))
			.icon(() -> new ItemStack(TELEVISIONS.get(ConsoleType.SNES)))
			.displayItems((_, output) -> {
				TELEVISIONS.values().forEach(output::accept);
				output.accept(CANVAS);
				output.accept(PC);
				output.accept(WORLD_CHEST);
				output.accept(RIFT);
				output.accept(RIFT_SHARD);
			})
			.build());

	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			WorldChest.serverStopped(server);
			RiftTravel.serverStopped();
		});
		RiftTravel.init();
		ServerTickEvents.END_SERVER_TICK.register(RiftSpawner::tick);
		ServerTickEvents.END_SERVER_TICK.register(RiftTravel::tick);
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, _) -> {
			if (entity instanceof ServerPlayer player) {
				RiftTravel.died(player);
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, _, _) -> RiftTravel.joined(handler.getPlayer()));
		// The first version had one television, the Super Nintendo's: worlds from then keep theirs.
		BuiltInRegistries.BLOCK.addAlias(id("crt_tv"), televisionId(ConsoleType.SNES));
		BuiltInRegistries.ITEM.addAlias(id("crt_tv"), televisionId(ConsoleType.SNES));
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** The id of a console's television, as block and as item. */
	public static Identifier televisionId(ConsoleType console) {
		return id("crt_tv_" + console.id());
	}

	private static Map<ConsoleType, Block> registerTelevisions() {
		Map<ConsoleType, Block> televisions = new EnumMap<>(ConsoleType.class);
		for (ConsoleType console : ConsoleType.values()) {
			televisions.put(console, registerWithItem(televisionId(console).getPath(), properties -> new CrtTvBlock(console, properties)));
		}
		return Collections.unmodifiableMap(televisions);
	}

	private static Block registerWithItem(String name, Function<BlockBehaviour.Properties, Block> factory) {
		ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id(name));
		Block block = Registry.register(BuiltInRegistries.BLOCK, blockKey, factory.apply(
			BlockBehaviour.Properties.of().strength(1.5F).sound(BlockSoundSets.METAL).noOcclusion().setId(blockKey)));
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id(name));
		Registry.register(BuiltInRegistries.ITEM, itemKey,
			new BlockItem(block, new Item.Properties().useBlockDescriptionPrefix().setId(itemKey)));
		return block;
	}

	private static Block registerPixel() {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id("canvas_pixel"));
		return Registry.register(BuiltInRegistries.BLOCK, key, new CanvasPixelBlock(BlockBehaviour.Properties.of()
			.noCollision().noOcclusion().noLootTable().emissiveRendering(_ -> true).setId(key)));
	}
}
