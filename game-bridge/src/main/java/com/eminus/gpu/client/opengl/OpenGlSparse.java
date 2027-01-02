package com.eminus.gpu.client.opengl;

import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import com.eminus.Eminus;
import com.eminus.gpu.Sparse;
import com.eminus.gpu.buffer.BufferUsage;
import com.eminus.gpu.buffer.SparseBuffer;
import com.eminus.gpu.client.DeviceQueries;

import org.lwjgl.opengl.ARBSparseBuffer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GLCapabilities;

final class OpenGlSparse implements Sparse {
    private static final String PAGE_SIZE = "sparse buffer page size";
    private static final String AMD_WINDOWS_VENDOR = "ATI Technologies Inc.";

    private final OpenGlObjects objects;
    private final long pageBytes;

    private OpenGlSparse(OpenGlObjects objects, long pageBytes) {
        this.objects = objects;
        this.pageBytes = pageBytes;
    }

    static Optional<Sparse> of(OpenGlObjects objects, GLCapabilities gl) {
        if (!gl.GL_ARB_sparse_buffer || !gl.GL_ARB_buffer_storage) {
            return Optional.empty();
        }

        if (AMD_WINDOWS_VENDOR.equals(GL11C.glGetString(GL11C.GL_VENDOR))) {
            Eminus.LOGGER.info("Sparse buffers are off on the graphics driver of {}: the geometry arena is a plain buffer",
                    AMD_WINDOWS_VENDOR);
            return Optional.empty();
        }

        OptionalLong page = DeviceQueries.read(DeviceQueries.OPENGL, PAGE_SIZE,
                () -> OptionalLong.of(GL11C.glGetInteger(ARBSparseBuffer.GL_SPARSE_BUFFER_PAGE_SIZE_ARB)));
        return page.isPresent() && page.getAsLong() > 0
                ? Optional.of(new OpenGlSparse(objects, page.getAsLong()))
                : Optional.empty();
    }

    @Override
    public long getPageBytes() {
        return pageBytes;
    }

    @Override
    public SparseBuffer reserve(String label, Set<BufferUsage> usage, long bytes) {
        return OpenGlSparseBuffer.reserve(objects, label, bytes);
    }
}
