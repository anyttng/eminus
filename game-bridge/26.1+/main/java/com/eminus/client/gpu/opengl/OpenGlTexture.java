package com.eminus.client.gpu.opengl;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.Set;

import com.eminus.gpu.Format;
import com.eminus.gpu.texture.Texture;
import com.eminus.gpu.texture.TextureUsage;

import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;

final class OpenGlTexture implements Texture {
    private static final int BASE_MIP = 0;
    private static final int NO_BORDER = 0;
    private static final int PACKED_ROWS = 0;

    private final OpenGlName name;
    private final Format format;
    private final int widthTexels;
    private final int heightTexels;
    private final @Nullable Object owner;

    private OpenGlTexture(OpenGlName name, Format format, int widthTexels, int heightTexels, @Nullable Object owner) {
        this.name = name;
        this.format = format;
        this.widthTexels = widthTexels;
        this.heightTexels = heightTexels;
        this.owner = owner;
    }

    // mc/26.3: wraps the texture its game device created.
    record DeviceTexture(GameHandles.Handle handle, Runnable close) {
    }

    static OpenGlTexture create(OpenGlGpu gpu, String label, Set<TextureUsage> usage, Format format, int widthTexels,
            int heightTexels, int mipCount) {
        Optional<DeviceTexture> onDevice = GameHandles.createDeviceTexture(label, usage, format, widthTexels,
                heightTexels, mipCount);
        return onDevice.isPresent()
                ? ofDevice(gpu, label, onDevice.get(), format, widthTexels, heightTexels)
                : allocated(gpu, label, format, widthTexels, heightTexels, mipCount);
    }

    private static OpenGlTexture ofDevice(OpenGlGpu gpu, String label, DeviceTexture onDevice, Format format,
            int widthTexels, int heightTexels) {
        GameHandles.Handle handle = onDevice.handle();
        gpu.getObjects().created(OpenGlObjects.Kind.TEXTURE, handle.id(), label);
        return new OpenGlTexture(new OpenGlName(handle.id(), owned -> {
            gpu.textureClosed(owned);
            onDevice.close().run();
            gpu.getObjects().deleted(OpenGlObjects.Kind.TEXTURE);
        }), format, widthTexels, heightTexels, handle.owner());
    }

    private static OpenGlTexture allocated(OpenGlGpu gpu, String label, Format format, int widthTexels, int heightTexels,
            int mipCount) {
        OpenGlErrors.clear();
        int id = GameHandles.genTexture();
        GameHandles.bindTexture(id);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_BASE_LEVEL, BASE_MIP);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, mipCount - 1);
        for (int mip = 0; mip < mipCount; mip++) {
            GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, mip, OpenGlTypes.internalFormat(format), widthTexels >> mip,
                    heightTexels >> mip, NO_BORDER, OpenGlTypes.externalFormat(format), OpenGlTypes.componentType(format),
                    (ByteBuffer) null);
        }
        OpenGlErrors.check("texture " + label + " " + widthTexels + "x" + heightTexels);
        gpu.getObjects().created(OpenGlObjects.Kind.TEXTURE, id, label);
        return new OpenGlTexture(new OpenGlName(id, owned -> {
            gpu.textureClosed(owned);
            GameHandles.deleteTexture(owned);
            gpu.getObjects().deleted(OpenGlObjects.Kind.TEXTURE);
        }), format, widthTexels, heightTexels, null);
    }

    static OpenGlTexture borrowed(GameHandles.Handle handle) {
        GameHandles.bindTexture(handle.id());
        int internalFormat = GL11C.glGetTexLevelParameteri(GL11C.GL_TEXTURE_2D, BASE_MIP, GL11C.GL_TEXTURE_INTERNAL_FORMAT);
        int widthTexels = GL11C.glGetTexLevelParameteri(GL11C.GL_TEXTURE_2D, BASE_MIP, GL11C.GL_TEXTURE_WIDTH);
        int heightTexels = GL11C.glGetTexLevelParameteri(GL11C.GL_TEXTURE_2D, BASE_MIP, GL11C.GL_TEXTURE_HEIGHT);
        return new OpenGlTexture(new OpenGlName(handle.id(), OpenGlTexture::notOurs),
                OpenGlTypes.format(internalFormat), widthTexels, heightTexels, handle.owner());
    }

    private static void notOurs(int id) {
    }

    int getId() {
        return name.getId();
    }

    // mc/26.3: hands Foreign the view its game device created the texture with.
    Object getGameView() {
        if (owner == null) {
            throw new IllegalStateException("Texture " + name.getId() + " was not created on the game's device");
        }
        return owner;
    }

    @SuppressWarnings("ReferenceEquality")
    boolean isBorrowedFrom(GameHandles.Handle handle) {
        return owner == handle.owner();
    }

    void write(int mip, int x, int y, int regionWidthTexels, int regionHeightTexels, ByteBuffer data) {
        GameHandles.bindTexture(name.getId());
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, regionWidthTexels);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, PACKED_ROWS);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, PACKED_ROWS);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, OpenGlTypes.pixelAlignment(format));
        GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, mip, x, y, regionWidthTexels, regionHeightTexels,
                OpenGlTypes.externalFormat(format), OpenGlTypes.componentType(format), data);
    }

    @Override
    public int getWidthTexels() {
        return widthTexels;
    }

    @Override
    public int getHeightTexels() {
        return heightTexels;
    }

    @Override
    public Format getFormat() {
        return format;
    }

    @Override
    public void close() {
        name.delete();
    }
}
