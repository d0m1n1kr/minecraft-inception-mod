package dev.crtconsole.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

/**
 * The picture of a console as a texture that Minecraft can draw under an identifier. Belongs to
 * the render thread.
 */
public final class ScreenTexture implements AutoCloseable {
	// TEXTURE_BINDING | COPY_DST, as Minecraft's map textures.
	private static final int USAGE = 5;

	private final Identifier id;
	private final FilterMode filter;
	private NativeImage image;
	private TextureResources resources;

	public ScreenTexture(Identifier id) {
		this(id, FilterMode.NEAREST);
	}

	/** @param filter LINEAR for a picture with small print, which is often drawn smaller than it is */
	public ScreenTexture(Identifier id, FilterMode filter) {
		this.id = id;
		this.filter = filter;
	}

	/** The identifier to draw with, valid after the first {@link #upload}. */
	public Identifier id() {
		return id;
	}

	public boolean hasPicture() {
		return resources != null;
	}

	/** Replaces the picture. Pixels are ABGR, as NativeImage stores them. */
	public void upload(int[] abgr, int width, int height) {
		if (image == null || image.getWidth() != width || image.getHeight() != height) {
			allocate(width, height);
		}
		MemoryUtil.memIntBuffer(image.getPointer(), width * height).put(abgr, 0, width * height);
		image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), resources.texture());
	}

	@Override
	public void close() {
		if (resources != null) {
			Minecraft.getInstance().getTextureManager().release(id);
			resources.close();
			resources = null;
		}
		if (image != null) {
			image.close();
			image = null;
		}
	}

	private void allocate(int width, int height) {
		close();
		image = new NativeImage(width, height, false);
		GpuDevice device = RenderSystem.getDevice();
		GpuTexture texture = device.createTexture(() -> "CRT Console screen", USAGE, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
		GpuTextureView view = device.createTextureView(texture);
		GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(filter);
		resources = new TextureResources(texture, view, sampler);
		Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(resources));
	}
}
