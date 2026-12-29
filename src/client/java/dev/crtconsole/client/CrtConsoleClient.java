package dev.crtconsole.client;

import dev.crtconsole.CrtConsole;
import dev.crtconsole.block.CrtTvBlock;
import dev.crtconsole.block.PcBlock;
import dev.crtconsole.client.pc.PcGuest;
import dev.crtconsole.client.pc.PcManager;
import dev.crtconsole.client.pc.PcRifts;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import dev.crtconsole.block.CrtTvBlockEntity;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

public class CrtConsoleClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		PcGuest.connect();
		PcRifts.register();
		Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
			ResourceKey.create(ClientRegistries.BLOCK_ENTITY_RENDERER, CrtConsole.id("crt_tv")),
			(BlockEntityRendererProvider<CrtTvBlockEntity, CrtTvRenderer.State>) CrtTvRenderer::new);
		CrtTvBlock.clientUse = pos -> ConsoleManager.get().use(pos);
		PcBlock.clientUse = pos -> PcManager.get().use(pos);

		ClientTickEvents.END_CLIENT_TICK.register(_ -> {
			ConsoleManager.get().tick();
			PcManager.get().tick();
		});
		ClientChunkEvents.CHUNK_LOAD.register((_, chunk) -> ConsoleManager.get().chunkLoaded(chunk.getPos()));
		ClientPlayConnectionEvents.DISCONNECT.register((_, client) -> client.execute(CrtConsoleClient::stopAll));
		ClientLifecycleEvents.CLIENT_STOPPING.register(_ -> stopAll());
	}

	private static void stopAll() {
		ConsoleManager.get().stop();
		PcManager.get().stop();
	}
}
